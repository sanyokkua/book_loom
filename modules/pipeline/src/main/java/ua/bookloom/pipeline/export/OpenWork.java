package ua.bookloom.pipeline.export;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.proofread.GenderNowKnown;
import ua.bookloom.pipeline.proofread.MarkList;
import ua.bookloom.pipeline.proofread.RenderingTally;

/**
 * The open work the Export screen's banners name and the rendering report its fold shows, read from the stores before
 * anything is written.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class OpenWork {

    /**
     * Reads the open marks, the segments that wait on a fact the person has since given, and the names and speech
     * counted again from the stored texts, so an edit made since the run is in this reading (design D19).
     *
     * @param book the non-null book and map as they are now
     * @param records the non-null stored records
     * @param open the non-null open deferrals
     * @param untranslated the paragraphs export writes in the source language, from {@link EffectiveTargets}; never
     *     negative
     * @return the open work; never null
     */
    static ExportOpenWork of(
            final MarkList.Book book,
            final List<SegmentRecord> records,
            final List<Deferral> open,
            final int untranslated) {
        Objects.requireNonNull(book, "book");
        final int marks = MarkList.openMarks(book, records, open).size();
        final Map<String, String> arrived =
                GenderNowKnown.arrived(open, book.glossary(), book.brief().narrator());
        final List<String> facts = List.copyOf(new LinkedHashSet<>(arrived.values()));
        log.debug(
                "export open work openMarks={} waitingOnFact={} facts={} untranslated={}",
                marks,
                arrived.size(),
                facts.size(),
                untranslated);
        return new ExportOpenWork(marks, arrived.size(), facts, untranslated, renderings(book, records));
    }

    // A recount outside a run has no consistency-pass counts, so fixed and not fixed are 0.
    private static @Nullable RenderingReport renderings(final MarkList.Book book, final List<SegmentRecord> records) {
        final RenderingTally tally = RenderingTally.of(book, records);
        if (tally.paragraphs() == 0) {
            log.debug("export renderings: no decided body paragraph, no report");
            return null;
        }
        final RenderingReport report = tally.report(0, 0);
        log.debug(
                "export renderings paragraphs={} agreed={} split={} none={} dash={} quotes={}",
                tally.paragraphs(),
                report.count(RenderingReport.State.AGREED),
                report.count(RenderingReport.State.SPLIT),
                report.count(RenderingReport.State.NONE),
                report.dashParagraphs(),
                report.quoteParagraphs());
        return report;
    }
}
