package ua.bookloom.ui.control;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.scene.control.Labeled;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gives labelled controls stacked in one column the width of the widest of them.
 *
 * <p>A ControlsFX switch draws its words first and its thumb at its own right edge, and it is only as wide as its words
 * need, so stacked switches with words of different lengths put their thumbs at different x (S-06). The keys of a
 * key-value list have the same trouble: a key longer than the others pushes its value out of the value column. Each
 * control of the group takes the widest one's preferred width as its minimum, so the thumbs, or the values, stand at
 * one x in every display language. The width follows the words, the font and the skin, which a control has only once
 * it is shown.
 */
// Checkstyle parses source text before Lombok runs, so it cannot see the private constructor (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SameWidth {

    /**
     * Gives every control the widest one's preferred width as its minimum, for as long as the controls live.
     *
     * @param controls the controls of one column, at least two; each must sit where its width is not stretched
     */
    public static void align(final Labeled... controls) {
        Objects.requireNonNull(controls, "controls");
        align(List.of(controls));
    }

    /** As {@link #align(Labeled...)}, for a list built at run time. */
    public static void align(final List<? extends Labeled> controls) {
        Objects.requireNonNull(controls, "controls");
        log.debug("giving {} controls one width {}", controls.size(), ids(controls));
        final Observable[] inputs = controls.stream()
                .flatMap(each -> Stream.of(each.skinProperty(), each.textProperty(), each.fontProperty()))
                .toArray(Observable[]::new);
        final DoubleBinding widest = Bindings.createDoubleBinding(
                () -> controls.stream()
                        .mapToDouble(each -> each.prefWidth(-1))
                        .max()
                        .orElse(0),
                inputs);
        controls.forEach(each -> each.minWidthProperty().bind(widest));
    }

    private static List<String> ids(final List<? extends Labeled> controls) {
        return controls.stream().map(Labeled::getText).toList();
    }
}
