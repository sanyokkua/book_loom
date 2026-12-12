package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.document.UnitRole;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.Severity;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.audit.AuditFindings;
import ua.bookloom.pipeline.qa.CheckLevel;
import ua.bookloom.pipeline.qa.CheckLevels;
import ua.bookloom.pipeline.qa.CheckName;

/**
 * The proofread mark list, built by code over every decided story segment (design D15 "Order"): tier 1 holds the
 * FLAGGED segments, those with a repair-level finding the one repair left, and those with an open deferral whose fact
 * has arrived; tier 2 holds the note-level findings and audit doubts, and the doubts of {@link MarkDetectors}. A model
 * asked to "improve" a paragraph with no named defect changes little or the wrong thing, so every entry names its
 * reasons. A machine text the person reviewed is never listed. Nothing is stored: the list is read from the stored records,
 * the open deferrals and the map.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MarkList {

    /**
     * The book as the list reads it.
     *
     * @param brief the non-null Book Brief, whose target language, narrator and kept kinds the list reads
     * @param document the non-null opened book, whose body units are the story
     * @param glossary the non-null glossary entries as they are now
     */
    public record Book(BookBrief brief, Document document, List<GlossaryEntry> glossary) {

        /** Rejects a missing part and copies the lists. */
        public Book {
            Objects.requireNonNull(brief, "brief");
            Objects.requireNonNull(document, "document");
            glossary = List.copyOf(Objects.requireNonNull(glossary, "glossary"));
        }
    }

    /**
     * Lists the decided story segments worth a second look.
     *
     * @param book the non-null book and map
     * @param records the non-null stored records
     * @param open the non-null open deferrals
     * @return one mark per listed segment, in reading order; never null, empty when nothing is listed
     */
    public static List<Mark> of(final Book book, final List<SegmentRecord> records, final List<Deferral> open) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(open, "open");
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final Map<String, List<ArrivedGender>> arrived = arrivedFacts(book, open);
        final Set<SegmentKind> kept = book.brief().alsoTranslate().keptKinds();
        final String language = Objects.requireNonNull(book.brief().targetLanguage(), "target language");
        final List<Mark> marks = new ArrayList<>();
        for (final Segment segment : storySegments(book.document())) {
            final SegmentRecord record = byId.get(segment.id());
            if (record != null && isFocusable(record, kept)) {
                final List<ArrivedGender> facts = arrived.getOrDefault(segment.id(), List.of());
                final List<String> marked = marked(record, facts);
                final List<String> doubtful = doubtful(record, segment, book, language);
                facts.forEach(fact -> doubtful.remove(MarkDetectors.genderEndingReason(fact.name(), fact.gender())));
                markOf(segment.id(), marked, doubtful).ifPresent(marks::add);
            }
        }
        log.debug("Mark list built segments={} marks={}", records.size(), marks.size());
        return List.copyOf(marks);
    }

    /**
     * The segments that hold a mark no window and no person has dealt with: never read, or read with the rewrite
     * refused, and not reviewed by the person. This is
     * what the export counts as waiting on the person and what the review desk lists, so both read it here. A book
     * whose target language is not chosen yet has no decided segment, so it has no open mark.
     *
     * @param book the non-null book and map as they are now
     * @param records the non-null stored records
     * @param open the non-null open deferrals
     * @return the ids in reading order; never null, empty when no mark is open
     */
    public static Set<String> openMarks(final Book book, final List<SegmentRecord> records, final List<Deferral> open) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(open, "open");
        if (book.brief().targetLanguage() == null) {
            log.debug("Open marks: none, no target language chosen records={}", records.size());
            return Set.of();
        }
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.putIfAbsent(record.segmentId(), record));
        final Set<String> unread = of(book, records, open).stream()
                .map(Mark::segmentId)
                .filter(id -> isOpen(byId.get(id)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        log.debug("Open marks={} of records={}", unread.size(), records.size());
        return unread;
    }

    // Every mark is of a stored record, so a missing one never reaches here; it would count as unread. The person's
    // own edit is still read by a window, but it is their decision, so it waits on no one and is not open.
    private static boolean isOpen(final @Nullable SegmentRecord record) {
        if (record != null && record.reviewed()) {
            log.debug("Open marks: a reviewed segment is not open segmentId={}", record.segmentId());
            return false;
        }
        final ProofreadVerdict verdict = record == null ? null : record.proofread();
        return verdict == null || verdict.outcome() == ProofreadOutcome.REJECTED;
    }

    private static Optional<Mark> markOf(
            final String segmentId, final List<String> marked, final List<String> doubtful) {
        if (marked.isEmpty() && doubtful.isEmpty()) {
            return Optional.empty();
        }
        final Set<String> reasons = new LinkedHashSet<>(marked);
        reasons.addAll(doubtful);
        final Mark.Tier tier = marked.isEmpty() ? Mark.Tier.DOUBTFUL : Mark.Tier.MARKED;
        final Mark mark = new Mark(segmentId, tier, List.copyOf(reasons));
        log.debug(
                "Marked segmentId={} tier={} reasons={}",
                segmentId,
                mark.tier(),
                mark.reasons().size());
        log.trace("Marked segmentId={} reasons={}", segmentId, mark.reasons());
        return Optional.of(mark);
    }

    /**
     * The reasons of each marked segment, by id: what rides along in Max's whole-book round.
     *
     * @param marks the non-null marks
     * @return never null; empty when there is no mark
     */
    static Map<String, List<String>> reasonsById(final List<Mark> marks) {
        return marks.stream().collect(Collectors.toMap(Mark::segmentId, Mark::reasons, (one, other) -> one));
    }

    private static Map<String, List<ArrivedGender>> arrivedFacts(final Book book, final List<Deferral> open) {
        final Map<String, GlossaryEntry> byTerm = byTerm(book.glossary());
        final Map<String, List<ArrivedGender>> facts = new HashMap<>();
        open.forEach(deferral -> ArrivedGender.of(deferral, byTerm, book.brief().narrator())
                .ifPresent(fact -> facts.computeIfAbsent(deferral.segmentId(), id -> new ArrayList<>())
                        .add(fact)));
        return facts;
    }

    /**
     * The glossary by term, the first entry winning a repeated term.
     *
     * @param glossary the non-null entries
     * @return never null
     */
    static Map<String, GlossaryEntry> byTerm(final List<GlossaryEntry> glossary) {
        return glossary.stream()
                .collect(Collectors.toMap(GlossaryEntry::term, Function.identity(), (first, second) -> first));
    }

    private static List<String> marked(final SegmentRecord record, final List<ArrivedGender> arrived) {
        final List<String> reasons = new ArrayList<>();
        if (record.status() == SegmentStatus.FLAGGED) {
            final List<String> blockers = checksOf(record.findings(), CheckLevel.BLOCK);
            reasons.add(blockers.isEmpty() ? "flagged" : "flagged: " + String.join(", ", blockers));
        }
        checksOf(record.findings(), CheckLevel.REPAIR).forEach(check -> reasons.add("proofread mark: " + check));
        arrived.forEach(fact -> reasons.add(fact.reason()));
        return reasons;
    }

    private static List<String> doubtful(
            final SegmentRecord record, final Segment segment, final Book book, final String language) {
        final List<String> reasons = new ArrayList<>();
        record.findings().stream()
                .filter(finding -> CheckLevels.of(finding) == CheckLevel.NOTE)
                .filter(finding -> !isCodeRepairNote(finding))
                .forEach(finding -> reasons.add(noteReason(finding)));
        final String target = DisplayText.of(Objects.requireNonNull(maskedTarget(record), "masked target"));
        reasons.addAll(MarkDetectors.find(
                book.glossary(),
                DisplayText.of(segment.masked()),
                target,
                language,
                book.brief().sourceLanguage()));
        return reasons;
    }

    // The code already repaired a normalised quote or a restored placeholder, so a note about it names no defect.
    private static boolean isCodeRepairNote(final QaFinding finding) {
        final boolean repair = finding.severity() == Severity.LOW
                && (finding.raisedBy().equals(CheckName.TYPOGRAPHY.raisedBy())
                        || finding.raisedBy().equals(CheckName.PLACEHOLDER.raisedBy()));
        if (repair) {
            log.debug("Mark list: a code-repair note is no reason raisedBy={}", finding.raisedBy());
        }
        return repair;
    }

    private static String noteReason(final QaFinding finding) {
        final String check = AuditFindings.isAudit(finding)
                ? "audit " + finding.raisedBy().substring(AuditFindings.PREFIX.length())
                : finding.raisedBy();
        return check + ": " + finding.note();
    }

    private static List<String> checksOf(final List<QaFinding> findings, final CheckLevel level) {
        return findings.stream()
                .filter(finding -> CheckLevels.of(finding) == level)
                .map(QaFinding::raisedBy)
                .distinct()
                .toList();
    }

    /**
     * Whether a stored segment holds a decided text the stage reads: not pending, not kept verbatim or in the source
     * language.
     *
     * @param record the non-null stored record
     * @param kept the auxiliary kinds the brief keeps in the source language
     * @return {@code true} if the stage may list or read it, {@code false} otherwise
     */
    static boolean isListed(final SegmentRecord record, final Set<SegmentKind> kept) {
        return record.status() != SegmentStatus.PENDING
                && maskedTarget(record) != null
                && record.path() != SegmentPath.VERBATIM
                && record.path() != SegmentPath.SOURCE_KEPT
                && !record.isKeptAsSource(kept);
    }

    /**
     * Whether the stage may read a stored segment as a window's focus: it is listed, and the person has not reviewed
     * its machine text — accepted it, reverted to it or undone a proofread rewrite of it — which a kept rewrite would
     * change silently (the owner's rule). A segment holding the person's own edit stays readable: a rewrite of it is
     * only ever a proposal the person applies or not.
     *
     * @param record the non-null stored record
     * @param kept the auxiliary kinds the brief keeps in the source language
     * @return {@code true} if it may be marked and be a window's focus, {@code false} otherwise
     */
    static boolean isFocusable(final SegmentRecord record, final Set<SegmentKind> kept) {
        return isListed(record, kept) && (!record.reviewed() || record.maskedUserTarget() != null);
    }

    /**
     * The segments a window may show, read from the records as they stand when asked.
     *
     * @param byId the non-null stored records by segment id, which may change as windows commit
     * @param kept the auxiliary kinds the brief keeps in the source language
     * @return never null
     */
    static Predicate<String> readable(final Map<String, SegmentRecord> byId, final Set<SegmentKind> kept) {
        return id -> {
            final @Nullable SegmentRecord record = byId.get(id);
            return record != null && isListed(record, kept);
        };
    }

    /**
     * The segments a window may rewrite, read from the records as they stand when asked.
     *
     * @param byId the non-null stored records by segment id, which may change as windows commit
     * @param kept the auxiliary kinds the brief keeps in the source language
     * @return never null
     */
    static Predicate<String> focusable(final Map<String, SegmentRecord> byId, final Set<SegmentKind> kept) {
        return id -> {
            final @Nullable SegmentRecord record = byId.get(id);
            return record != null && isFocusable(record, kept);
        };
    }

    /** The decided text a window shows: the person's edit, else the machine's; null when there is none. */
    static @Nullable String maskedTarget(final SegmentRecord record) {
        return record.maskedUserTarget() != null ? record.maskedUserTarget() : record.maskedMachineTarget();
    }

    /** The segments of the book's body units, in reading order: the story the stage reads. */
    static List<Segment> storySegments(final Document document) {
        return document.units().stream()
                .filter(unit -> !unit.isAuxiliary() && unit.role() == UnitRole.BODY)
                .flatMap(unit -> unit.segments().stream())
                .toList();
    }
}
