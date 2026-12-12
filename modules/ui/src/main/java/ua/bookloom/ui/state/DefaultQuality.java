package ua.bookloom.ui.state;

import java.util.Arrays;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.QualityDial;

/**
 * The choices of "Default quality for new books": a fixed dial, or none, which leaves it to the AI model's size when
 * the book's run starts. Stored as the dial, or as no stored value at all.
 */
public enum DefaultQuality {

    /** No stored dial: the run chooses Fast on a small model and Balanced otherwise. */
    BY_MODEL(null),

    /** New books start at Fast. */
    FAST(QualityDial.FAST),

    /** New books start at Balanced. */
    BALANCED(QualityDial.BALANCED),

    /** New books start at Max quality. */
    MAX(QualityDial.MAX);

    private final @Nullable QualityDial dial;

    DefaultQuality(final @Nullable QualityDial dial) {
        this.dial = dial;
    }

    /** {@return the dial stored for this choice, or {@code null} for {@link #BY_MODEL}, which stores nothing} */
    public @Nullable QualityDial dial() {
        return dial;
    }

    /**
     * The choice a stored dial stands for.
     *
     * @param stored the stored dial, or {@code null} when none is stored
     * @return the matching choice; {@link #BY_MODEL} for {@code null}
     */
    public static DefaultQuality of(final @Nullable QualityDial stored) {
        return Arrays.stream(values())
                .filter(choice -> choice.dial == stored)
                .findFirst()
                .orElse(BY_MODEL);
    }
}
