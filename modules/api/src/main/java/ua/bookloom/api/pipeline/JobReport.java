package ua.bookloom.api.pipeline;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.document.BookFormat;

/**
 * The terminal outcome and counts returned by a translation job.
 *
 * @param format the source book format
 * @param end the terminal job state
 * @param segments the project's segments that are translated, as the project holds them when the run ends
 * @param accepted number of accepted segments, revised ones included
 * @param flagged number of flagged segments
 * @param flaggedSegments flagged segment identities and reasons, defensively copied
 * @param error the terminal error for a failed job, or null otherwise
 * @param renderingReport the names and speech counted when the Proofread stage ended; present only for a completed run
 */
public record JobReport(
        BookFormat format,
        JobState end,
        int segments,
        int accepted,
        int flagged,
        List<FlaggedSegment> flaggedSegments,
        @Nullable AppError error,
        @Nullable RenderingReport renderingReport) {

    /**
     * Enforces that reports describe only terminal states and pair conditional data with the matching outcome.
     */
    public JobReport {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(end, "end");
        Objects.requireNonNull(flaggedSegments, "flaggedSegments");
        flaggedSegments = List.copyOf(flaggedSegments);
        if (!isTerminal(end)) {
            throw new IllegalArgumentException("end must be terminal, but was " + end);
        }
        if ((end == JobState.FAILED) != (error != null)) {
            throw new IllegalArgumentException("error must be present exactly when end is FAILED");
        }
        if (renderingReport != null && end != JobState.COMPLETED) {
            throw new IllegalArgumentException("a rendering report belongs to a completed run only");
        }
    }

    private static boolean isTerminal(final JobState state) {
        return switch (state) {
            case COMPLETED, CANCELLED, FAILED -> true;
            case NEW, RUNNING, PAUSED -> false;
        };
    }
}
