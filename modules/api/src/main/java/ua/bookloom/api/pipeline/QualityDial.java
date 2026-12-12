package ua.bookloom.api.pipeline;

import java.util.Objects;
import ua.bookloom.api.llm.ModelProfile;

/**
 * The Book Brief's speed/quality trade-off, controlling how much repair and judging effort a run spends per
 * segment ({@code specs/book-brief/spec.md} "Choose the quality dial and show what it turns on").
 */
public enum QualityDial {

    /** No fixing call beyond lost marks and no proofread call; fastest wall-clock time. */
    FAST,

    /** The default balance of speed and fixing effort. */
    BALANCED,

    /** One repair and a proofread that also re-reads the whole book. */
    MAX;

    /**
     * The dial a run starts at when the person left the choice to the AI model: on a small model the proofread costs
     * about a quarter of the run for about 1 % of changed text, so it starts at Fast ({@code specs/translation-pipeline}
     * "Choose the quality by the model's size when the person chose none").
     *
     * @param tier the model's size class; non-null
     * @return {@link #FAST} for a small model, {@link #BALANCED} for a large one
     */
    public static QualityDial forTier(final ModelProfile.Tier tier) {
        return switch (Objects.requireNonNull(tier, "tier")) {
            case SMALL -> FAST;
            case LARGE -> BALANCED;
        };
    }
}
