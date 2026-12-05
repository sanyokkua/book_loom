package ua.bookloom.api.pipeline;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelSelection;

/**
 * A request to start or resume a project's run under a chosen review mode.
 *
 * @param projectId the project to run
 * @param mode the review mode governing the run's pause points and acceptance threshold
 * @param detectedContext the context length in tokens the provider reported for the run's model, or null when it said
 *     nothing or was not asked; the run sizes its prompts against the smaller of this and its default window
 * @param modelName the id of the model the run is started with, recorded with the run so the export report can name
 *     it, or null when the caller names none
 * @param model the provider and model the run is started with, stored on the run record, or null when the caller
 *     names none
 * @param modelPrepare whether the run's Prepare stage asks the model for the brief suggestion and the names pass when
 *     the project has not finished them; {@code false} prepares with the code's scans only, as every shorter
 *     constructor does
 */
public record RunRequest(
        String projectId,
        ReviewMode mode,
        @Nullable Integer detectedContext,
        @Nullable String modelName,
        @Nullable ModelSelection model,
        boolean modelPrepare) {

    /** Rejects a request without a project id or review mode. */
    public RunRequest {
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(mode, "mode");
        if (detectedContext != null && detectedContext <= 0) {
            throw new IllegalArgumentException("detectedContext must be positive: " + detectedContext);
        }
    }

    /**
     * A request whose Prepare stage uses the code's scans only.
     *
     * @param projectId the project to run
     * @param mode the review mode
     * @param detectedContext the context length the provider reported, or null
     * @param modelName the id of the model, or null
     * @param model the provider and model, or null
     */
    public RunRequest(
            final String projectId,
            final ReviewMode mode,
            @Nullable final Integer detectedContext,
            @Nullable final String modelName,
            @Nullable final ModelSelection model) {
        this(projectId, mode, detectedContext, modelName, model, false);
    }

    /**
     * A request that names a model by id only, with no provider selection.
     *
     * @param projectId the project to run
     * @param mode the review mode
     * @param detectedContext the context length the provider reported, or null
     * @param modelName the id of the model, or null
     */
    public RunRequest(
            final String projectId,
            final ReviewMode mode,
            @Nullable final Integer detectedContext,
            @Nullable final String modelName) {
        this(projectId, mode, detectedContext, modelName, null);
    }

    /**
     * A request that names no model.
     *
     * @param projectId the project to run
     * @param mode the review mode
     * @param detectedContext the context length the provider reported, or null
     */
    public RunRequest(final String projectId, final ReviewMode mode, @Nullable final Integer detectedContext) {
        this(projectId, mode, detectedContext, null);
    }

    /**
     * A request with no detected context length, so the run sizes against its default window.
     *
     * @param projectId the project to run
     * @param mode the review mode
     */
    public RunRequest(final String projectId, final ReviewMode mode) {
        this(projectId, mode, null);
    }
}
