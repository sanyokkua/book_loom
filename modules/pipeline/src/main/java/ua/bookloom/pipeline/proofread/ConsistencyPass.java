package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Minority;

/**
 * The consistency pass that runs when the Translate stage ends, at every dial and with no model call (design D17): it
 * only calls its parts in order — the tally, the pin of the rows the book agrees on, the one term sweep that replaces
 * their other spellings and carries out the person's renames, and the dialogue style — and honours a stop between
 * them. It builds no report: the run's report is counted when the Proofread stage ends (design D19).
 */
@Slf4j
final class ConsistencyPass {

    /**
     * What the pin step did.
     *
     * @param changed the rows it stored, as stored; never null
     * @param minorities the paragraphs holding another rendering of a pinned or locked row; never null
     */
    record Pinned(List<GlossaryEntry> changed, List<Minority> minorities) {

        /** Copies the lists. */
        Pinned {
            changed = List.copyOf(changed);
            minorities = List.copyOf(minorities);
        }
    }

    /**
     * What the sweep step did, by segment id.
     *
     * @param fixed the paragraphs that got a new machine target; never null
     * @param proposed the paragraphs the person edited or reviewed, which got a proposal instead; never null
     * @param refused the paragraphs whose swept text the document gate refused, which kept their target; never null
     */
    record Fixed(Set<String> fixed, Set<String> proposed, Set<String> refused) {

        /** Copies the sets. */
        Fixed {
            fixed = Set.copyOf(fixed);
            proposed = Set.copyOf(proposed);
            refused = Set.copyOf(refused);
        }
    }

    /**
     * What the whole pass did. The fixed and not-fixed counts are of spellings only (design D19): speech is reported by
     * the dash and quotes counts, so a paragraph whose spelling and speech both changed is one fixed paragraph.
     *
     * @param fixed what the term sweep stored, proposed and the gate refused
     * @param unified what the dialogue sweep found and rewrote
     */
    record Passed(Fixed fixed, DialogueSweep.Unified unified) {

        /** {@return the distinct paragraphs whose second spelling the term sweep replaced} */
        int fixedParagraphs() {
            return fixed.fixed().size();
        }

        /** {@return the distinct paragraphs whose spelling was refused by the gate or waits as a proposal} */
        int notFixedParagraphs() {
            final Set<String> notFixed = new HashSet<>(fixed.refused());
            notFixed.addAll(fixed.proposed());
            return notFixed.size();
        }
    }

    private final GlossaryRepository glossary;
    private final DeferralRepository deferrals;
    private final CodeSweep sweep;
    private final DialogueSweep dialogue;
    private final String projectId;

    ConsistencyPass(
            final GlossaryRepository glossary,
            final DeferralRepository deferrals,
            final CodeSweep sweep,
            final DialogueSweep dialogue,
            final String projectId) {
        this.glossary = Objects.requireNonNull(glossary, "glossary");
        this.deferrals = Objects.requireNonNull(deferrals, "deferrals");
        this.sweep = Objects.requireNonNull(sweep, "sweep");
        this.dialogue = Objects.requireNonNull(dialogue, "dialogue");
        this.projectId = Objects.requireNonNull(projectId, "projectId");
    }

    /**
     * Runs the pass: the tally, the pin, the term sweep and the dialogue style, honouring a stop between the steps.
     *
     * @param book the non-null book as stored when the Translate stage ended
     * @param records the non-null stored records
     * @param gate the non-null document gate a rewritten target is restored through
     * @param targetLanguage the non-null BCP 47 tag of the target language
     * @param stopped tells, given the step about to run, whether a stop was asked for; non-null
     * @return what the pass did, empty when a stop ended it, or the first storage or gate error
     */
    Result<Optional<Passed>> run(
            final MarkList.Book book,
            final List<SegmentRecord> records,
            final GateFunction gate,
            final String targetLanguage,
            final Predicate<String> stopped) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(gate, "gate");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        Objects.requireNonNull(stopped, "stopped");
        log.debug(
                "Consistency pass project={} language={} records={} rows={}",
                projectId,
                targetLanguage,
                records.size(),
                book.glossary().size());
        if (stopped.test("the consistency pass")) {
            return Result.ok(Optional.empty());
        }
        return pin(RenderingTally.of(book, records))
                .flatMap(pinned -> afterPin(pinned, book, gate, targetLanguage, stopped));
    }

    // The term sweep always runs once the rows are pinned: it also carries out the person's own renames.
    private Result<Optional<Passed>> afterPin(
            final Pinned pinned,
            final MarkList.Book book,
            final GateFunction gate,
            final String targetLanguage,
            final Predicate<String> stopped) {
        if (stopped.test("the term sweep")) {
            return Result.ok(Optional.empty());
        }
        return sweep(pinned.minorities(), book.document(), gate, targetLanguage)
                .flatMap(fixed -> afterSweep(fixed, book, gate, targetLanguage, stopped));
    }

    private Result<Optional<Passed>> afterSweep(
            final Fixed fixed,
            final MarkList.Book book,
            final GateFunction gate,
            final String targetLanguage,
            final Predicate<String> stopped) {
        if (stopped.test("the dialogue style")) {
            return Result.ok(Optional.empty());
        }
        return unifyDialogue(book.document(), book.brief().alsoTranslate().keptKinds(), gate, targetLanguage)
                .map(unified -> {
                    final Passed passed = new Passed(fixed, unified);
                    log.debug(
                            "Consistency pass project={} fixed={} notFixed={}",
                            projectId,
                            passed.fixedParagraphs(),
                            passed.notFixedParagraphs());
                    return Optional.of(passed);
                });
    }

    /**
     * Pins or fills each row the tally agrees on, re-checking the rule on the row as stored at that instant.
     *
     * @param tally the non-null tally of the decided paragraphs
     * @return the rows changed and the minority paragraphs, or the first storage error as it was returned
     */
    Result<Pinned> pin(final RenderingTally tally) {
        Objects.requireNonNull(tally, "tally");
        final List<Decision> decisions = RenderingAgreement.decide(tally);
        log.debug("Consistency pin project={} decisions={}", projectId, decisions.size());
        final List<GlossaryEntry> changed = new ArrayList<>();
        for (final Decision decision : decisions) {
            final AtomicBoolean applied = new AtomicBoolean();
            final Result<Optional<GlossaryEntry>> stored = store(decision, applied);
            if (stored.isErr()) {
                log.warn("Consistency pin project={}: a glossary update failed", projectId);
                return Result.err(Objects.requireNonNull(stored.error(), "error"));
            }
            Objects.requireNonNull(stored.data(), "stored")
                    .filter(entry -> applied.get())
                    .ifPresent(changed::add);
        }
        return glossary.all(projectId).map(held -> {
            final Map<String, GlossaryEntry> current = new HashMap<>();
            held.forEach(entry -> current.put(entry.term(), entry));
            final List<Minority> minorities = RenderingAgreement.minorities(tally, current);
            log.debug(
                    "Consistency pin project={} changed={} minorities={}",
                    projectId,
                    changed.size(),
                    minorities.size());
            return new Pinned(changed, minorities);
        });
    }

    /**
     * Replaces each minority rendering of a pinned row by code: registers one TERM deferral per paragraph and row,
     * then runs the term sweep once, which also carries out the deferrals the person's glossary edits left.
     *
     * @param minorities the paragraphs holding another rendering of a row, from {@link #pin}; never null
     * @param document the run's own book; never null
     * @param gate the document gate a swept target is restored through; never null
     * @param targetLanguage the BCP 47 tag whose forms a pinned target declines in; never null
     * @return what the sweep stored, proposed and the gate refused, or the first storage or gate error
     */
    Result<Fixed> sweep(
            final List<Minority> minorities,
            final Document document,
            final GateFunction gate,
            final String targetLanguage) {
        Objects.requireNonNull(minorities, "minorities");
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(gate, "gate");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        log.debug("Consistency sweep project={} minorities={}", projectId, minorities.size());
        final Result<List<GlossaryEntry>> rows = glossary.all(projectId);
        if (rows.isErr()) {
            return Result.err(Objects.requireNonNull(rows.error(), "error"));
        }
        final Result<Boolean> registered = registerAll(minorities, Objects.requireNonNull(rows.data(), "rows"));
        if (registered.isErr()) {
            return Result.err(Objects.requireNonNull(registered.error(), "error"));
        }
        return sweep.run(projectId, document, gate, targetLanguage).map(swept -> {
            log.debug(
                    "Consistency sweep project={} fixed={} proposed={} refused={}",
                    projectId,
                    swept.stored().size(),
                    swept.proposed().size(),
                    swept.refused().size());
            return new Fixed(swept.stored(), swept.proposed(), swept.refused());
        });
    }

    /**
     * Gives the book one dialogue style, after the term sweep has stored its texts.
     *
     * @param document the run's own book; never null
     * @param kept the auxiliary kinds the brief keeps in the source language; never null
     * @param gate the document gate a rewritten target is restored through; never null
     * @param targetLanguage the BCP 47 tag of the target language; never null
     * @return the style and the paragraphs rewritten and left, or the first storage or gate error
     */
    Result<DialogueSweep.Unified> unifyDialogue(
            final Document document,
            final Set<SegmentKind> kept,
            final GateFunction gate,
            final String targetLanguage) {
        log.debug("Consistency dialogue project={} language={}", projectId, targetLanguage);
        return dialogue.unify(projectId, document, kept, gate, targetLanguage);
    }

    private Result<Boolean> registerAll(final List<Minority> minorities, final List<GlossaryEntry> rows) {
        final Set<String> locked = rows.stream()
                .filter(GlossaryEntry::locked)
                .map(GlossaryEntry::term)
                .collect(Collectors.toSet());
        for (final Minority minority : minorities) {
            final Result<Optional<Deferral>> added = register(minority, locked);
            if (added.isErr()) {
                log.warn("Consistency sweep project={}: a deferral could not be stored", projectId);
                return Result.err(Objects.requireNonNull(added.error(), "error"));
            }
        }
        return Result.ok(true);
    }

    // A locked row yields no deferral: its minority stays and the report shows it split.
    private Result<Optional<Deferral>> register(final Minority minority, final Set<String> locked) {
        if (locked.contains(minority.term())) {
            // shortcut: a locked target is swapped as exact text, so its case forms would not be found; locked
            // minorities stay and the report shows them split — upgrade if locked rows return to the run
            log.trace(
                    "Consistency sweep skipped a locked row term={} segmentId={}",
                    minority.term(),
                    minority.segmentId());
            return Result.ok(Optional.empty());
        }
        final Result<Deferral> added = deferrals.add(
                DeferralRegister.termMinority(projectId, minority.segmentId(), minority.term(), minority.rendering()));
        if (added.isOk()
                && !minority.rendering()
                        .equals(Objects.requireNonNull(added.data(), "added").replacedRendering())) {
            log.debug(
                    "Consistency sweep kept an open deferral with its own rendering segmentId={}",
                    minority.segmentId());
        }
        return added.map(Optional::of);
    }

    // The change is decided on the row as stored at that instant; applied records whether it changed the row.
    private Result<Optional<GlossaryEntry>> store(final Decision decision, final AtomicBoolean applied) {
        log.trace("Consistency pin {} → {} pinned={}", decision.term(), decision.target(), decision.pinned());
        return glossary.update(projectId, decision.term(), current -> {
            if (!RenderingAgreement.isOpen(current)) {
                log.debug("Consistency pin: the row changed since it was counted, left as it is");
                return current;
            }
            final GlossaryEntry next = decision.pinned()
                    ? current.withPinnedTarget(decision.target(), Origin.BOOK)
                    : current.withSuggestedTarget(decision.target());
            applied.set(!next.equals(current));
            log.debug("Consistency pin: row changed={}", applied.get());
            return next;
        });
    }
}
