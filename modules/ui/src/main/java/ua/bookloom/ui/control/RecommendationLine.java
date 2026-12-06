package ua.bookloom.ui.control;

import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Label;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.ui.MemorySource;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ModelRecommendation;

/**
 * The model advice line every place that chooses a model shows. They are plain wrapping text: the pull command is
 * for the person to run, so there is no button and nothing here starts a process.
 */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs, so it
// cannot see the private constructor @NoArgsConstructor generates (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RecommendationLine {

    /**
     * The line for this computer's memory.
     *
     * @param idPrefix the screen's id stem; the line gets {@code <stem>-recommend}
     * @return the label, or nothing when the memory is unknown; never null
     */
    public static List<Node> nodes(final Messages messages, final MemorySource memory, final String idPrefix) {
        return ModelRecommendation.of(memory.totalBytes())
                .<Node>map(rec -> line(
                        idPrefix + "-recommend",
                        messages.get(
                                MessageKey.MODEL_RECOMMEND_LINE,
                                Integer.toString(rec.gb()),
                                rec.isLarge() ? "large" : "small",
                                rec.name(),
                                ModelRecommendation.pullCommand(rec.recommended()),
                                ModelRecommendation.LARGE_NAME,
                                Integer.toString(ModelRecommendation.LARGE_FROM_GB))))
                .stream()
                .toList();
    }

    private static Label line(final String id, final String text) {
        final Label label = Wrapped.label(text, "hint");
        label.setId(id);
        return label;
    }
}
