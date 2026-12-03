package ua.bookloom.pipeline.run;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.RenderingReport;

/**
 * How a run's translation ended: completed, cancelled, or failed with the error the report carries.
 *
 * @param state the terminal state
 * @param error the error of a failed run, or null
 * @param renderings the rendering report counted when the Proofread stage ended, or null unless completed
 */
public record RunEnd(
        JobState state, @Nullable AppError error, @Nullable RenderingReport renderings) {

    /** Rejects a missing state. */
    public RunEnd {
        Objects.requireNonNull(state, "state");
    }
}
