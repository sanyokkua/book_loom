package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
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
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Minority;

/**
 * The consistency pass that runs when the Translate stage ends (design D17): it only calls its parts in order. This
 * step pins or fills the rows the book agrees on and lists the paragraphs that hold another rendering of a held row.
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
     * What the sweep step did, in paragraphs.
     *
     * @param fixed the paragraphs that got a new machine target
     * @param proposed the paragraphs the person edited, which got a proposal instead
     * @param refused the paragraphs whose swept text the document gate refused, which kept their target
     */
    record Fixed(int fixed, int proposed, int refused) {}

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
                    swept.paragraphs(),
                    swept.proposals(),
                    swept.refused());
            return new Fixed(swept.paragraphs(), swept.proposals(), swept.refused());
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
