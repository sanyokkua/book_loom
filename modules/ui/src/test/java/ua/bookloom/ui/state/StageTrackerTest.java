package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ProofreadCoverage;
import ua.bookloom.api.pipeline.ProofreadForecast;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.pipeline.SegmentDetail;
import ua.bookloom.api.project.SegmentPath;

/** The marks the Proofread forecast counts, one per decided segment it will read. */
class StageTrackerTest {

    private static final Instant T0 = Instant.parse("2026-03-01T09:00:00Z");
    private static final String SEGMENT = "Book.md:0";
    private static final JobProgress PROGRESS = new JobProgress(JobStage.TRANSLATE, 0, 1, 0, 1, 0);

    private final RunLedger ledger = new RunLedger(new RunClock(T0));
    private final StageTracker tracker =
            new StageTracker(new LiveSection(), ledger, new LiveCallState(), new ActivityLogFeed());

    private static SegmentDecided decided(final SegmentStatus status, final SegmentPath path) {
        return new SegmentDecided(SEGMENT, status, null, PROGRESS, new SegmentDetail(null, path, List.of(), null));
    }

    // IF a last draft that stays flagged were a new mark, THEN the forecast would plan the segment's window twice.
    @Test
    void decided_lastDraftOfAFlaggedSegment_marksItOnce() {
        tracker.forecast(new ProofreadForecast(ProofreadCoverage.MARKED_AND_DOUBTFUL_THEN_EVERY_PARAGRAPH, 0));

        tracker.decided(decided(SegmentStatus.FLAGGED, SegmentPath.DRAFT));
        tracker.decided(decided(SegmentStatus.FLAGGED, SegmentPath.LAST_DRAFT));

        assertThat(ledger.proofread().steps()).isEqualTo(1);
    }

    @Test
    void decided_twoFlaggedSegments_marksBoth() {
        tracker.forecast(new ProofreadForecast(ProofreadCoverage.MARKED_AND_DOUBTFUL_THEN_EVERY_PARAGRAPH, 0));

        tracker.decided(decided(SegmentStatus.FLAGGED, SegmentPath.DRAFT));
        tracker.decided(decided(SegmentStatus.FLAGGED, SegmentPath.DRAFT));

        assertThat(ledger.proofread().steps()).isEqualTo(2);
    }
}
