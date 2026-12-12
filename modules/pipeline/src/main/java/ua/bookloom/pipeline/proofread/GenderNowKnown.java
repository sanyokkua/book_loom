package ua.bookloom.pipeline.proofread;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.dial.DialParameters;

/**
 * The segments a gender now known may have left wrong (design D15 "Fast"): an open gender deferral whose gender has
 * arrived and whose segment's text holds a word of the other gender. The Proofread stage's code part leaves such a
 * deferral open; at Fast no window reads it, so the review desk lists the segment in Worth a second look with the
 * reason {@code gender now known: <name> — <gender>}.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GenderNowKnown {

    /**
     * The mismatching segments and why.
     *
     * @param records the non-null stored records of the project
     * @param open the non-null open deferrals of the project
     * @param glossary the non-null glossary entries as they are now
     * @param narrator the non-null narrator of the brief as it is now
     * @param targetLanguage the non-null target language tag, whose gender check reads the text
     * @return the reason by segment id, in the order of the deferrals; never null, empty when nothing disagrees
     */
    public static Map<String, String> of(
            final List<SegmentRecord> records,
            final List<Deferral> open,
            final List<GlossaryEntry> glossary,
            final Narrator narrator,
            final String targetLanguage) {
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(open, "open");
        Objects.requireNonNull(narrator, "narrator");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        final Map<String, GlossaryEntry> byTerm = MarkList.byTerm(Objects.requireNonNull(glossary, "glossary"));
        final Map<String, SegmentRecord> byId = new LinkedHashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final Map<String, String> reasons = new LinkedHashMap<>();
        for (final Deferral deferral : open) {
            final Optional<ArrivedGender> arrived = ArrivedGender.of(deferral, byTerm, narrator);
            final SegmentRecord record = byId.get(deferral.segmentId());
            if (arrived.isPresent() && record != null && disagrees(record, arrived.get(), targetLanguage)) {
                reasons.putIfAbsent(deferral.segmentId(), arrived.get().reason());
            }
        }
        log.debug("Gender now known: deferrals={} mismatching segments={}", open.size(), reasons.size());
        return reasons;
    }

    /**
     * The segments whose open gender deferral now has its gender and which a Continue would still apply it to: what the
     * Export screen's banner names. The Proofread stage settles a segment whose text agrees by code; one that disagrees
     * is a window's to read at Balanced and Max, so it waits only while no window has read it. Once a window read it,
     * or at Fast, where no window reads, the stage has done what it can and the segment waits on the person's look on
     * the review desk, not on a fact.
     *
     * @param book the non-null brief, book and glossary as they are now; the brief's dial, narrator and target language
     *     are read
     * @param records the non-null stored records of the project
     * @param open the non-null open deferrals of the project
     * @return the name of the arrived fact by segment id, in the order of the deferrals, the first fact of a segment
     *     winning, the narrator's gender named {@link ExportOpenWork#NARRATOR_FACT}; never null, empty when nothing
     *     waits or no target language is chosen
     */
    public static Map<String, String> waiting(
            final MarkList.Book book, final List<SegmentRecord> records, final List<Deferral> open) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(records, "records");
        Objects.requireNonNull(open, "open");
        final @Nullable String target = book.brief().targetLanguage();
        if (target == null) {
            log.debug("Gender facts waiting: none, no target language chosen");
            return Map.of();
        }
        final boolean windowsRead =
                DialParameters.of(book.brief().dial()).proofreadCoverage() != ProofreadCoverage.NONE;
        final Set<SegmentKind> kept = book.brief().alsoTranslate().keptKinds();
        final Map<String, GlossaryEntry> byTerm = MarkList.byTerm(book.glossary());
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final Map<String, String> names = new LinkedHashMap<>();
        for (final Deferral deferral : open) {
            ArrivedGender.of(deferral, byTerm, book.brief().narrator())
                    .filter(fact -> isApplicable(byId.get(deferral.segmentId()), fact, target, windowsRead, kept))
                    .ifPresent(fact -> names.putIfAbsent(deferral.segmentId(), factName(fact)));
        }
        log.debug(
                "Gender facts waiting: deferrals={} windowsRead={} waiting segments={}",
                open.size(),
                windowsRead,
                names.size());
        return names;
    }

    // A segment with no stored text disagrees with nothing, so the code settles it, as it settles one that agrees.
    private static boolean isApplicable(
            final @Nullable SegmentRecord record,
            final ArrivedGender fact,
            final String targetLanguage,
            final boolean windowsRead,
            final Set<SegmentKind> kept) {
        if (record == null || !disagrees(record, fact, targetLanguage)) {
            return true;
        }
        // shortcut: a segment a window read before the fact arrived counts as read, though a Continue reads it again
        // (the Proofread banner names that window); compare window fingerprints if that case is reported.
        final boolean unread = windowsRead && record.proofread() == null && MarkList.isFocusable(record, kept);
        log.debug(
                "Gender fact on a disagreeing segment segmentId={} narrator={} windowsRead={} unread={}",
                record.segmentId(),
                fact.narrator(),
                windowsRead,
                unread);
        return unread;
    }

    private static String factName(final ArrivedGender fact) {
        return fact.narrator() ? ExportOpenWork.NARRATOR_FACT : fact.name();
    }

    private static boolean disagrees(
            final SegmentRecord record, final ArrivedGender arrived, final String targetLanguage) {
        return record.effectiveTarget()
                .filter(text -> arrived.mismatches(text, targetLanguage))
                .isPresent();
    }
}
