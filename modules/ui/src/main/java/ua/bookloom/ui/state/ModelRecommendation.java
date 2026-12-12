package ua.bookloom.ui.state;

import java.util.Optional;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.api.llm.ServerEngine;

/**
 * The model suggestion for a computer's memory: one model to name and the tag to pull for it. The advice itself is to
 * choose the largest model the computer can run; the name is only a suggestion. Pure arithmetic over a figure the
 * caller read; the pull command is only ever shown as text.
 *
 * @param gb the memory rounded to whole gigabytes
 * @param recommended the tag to pull for the suggested model
 */
public record ModelRecommendation(int gb, String recommended) {

    public static final int LARGE_FROM_GB = 24;
    static final String SMALL = "gemma4:e4b";
    static final String LARGE = "gemma4:26b-a4b";
    /** The name every text shows for the large suggestion; the pull tag {@link #LARGE} appears only in the command. */
    public static final String LARGE_NAME = "gemma4:26b";

    private static final int GB_SHIFT = 30;
    private static final long HALF_GB = 1L << (GB_SHIFT - 1);

    /** The advice for this much memory; empty when the memory is unknown (zero or less). */
    public static Optional<ModelRecommendation> of(final long bytes) {
        if (bytes <= 0) {
            return Optional.empty();
        }
        final int gb = (int) ((bytes + HALF_GB) >> GB_SHIFT);
        final String tag = gb >= LARGE_FROM_GB ? LARGE : SMALL;
        return Optional.of(new ModelRecommendation(gb, tag));
    }

    /** Whether the suggestion is the large model, which needs {@link #LARGE_FROM_GB} GB. */
    public boolean isLarge() {
        return gb >= LARGE_FROM_GB;
    }

    /** The name the texts show for the suggestion. */
    public String name() {
        return isLarge() ? LARGE_NAME : recommended;
    }

    /**
     * Whether the advice applies to a provider at all: the pull command is Ollama's, so it is wrong under any other
     * server, whichever dialect reaches it.
     *
     * @param kind the provider's wire dialect
     * @param engine the engine its requests are shaped for (the person's choice, else the detected one)
     * @return {@code true} for Ollama's own connection or a server that is Ollama, {@code false} otherwise
     */
    public static boolean isOllamaServer(final ProviderKind kind, final ServerEngine engine) {
        return kind == ProviderKind.OLLAMA || engine == ServerEngine.OLLAMA;
    }

    /** The command a person can run themselves to fetch this model; BookLoom never runs it. */
    public static String pullCommand(final String tag) {
        return "ollama pull " + tag;
    }
}
