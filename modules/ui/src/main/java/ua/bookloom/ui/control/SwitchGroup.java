package ua.bookloom.ui.control;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.controlsfx.control.ToggleSwitch;

/**
 * Lines up the thumbs of switches that are stacked in one column.
 *
 * <p>A ControlsFX switch draws its words first and its thumb at its own right edge, and it is only as wide as its words
 * need, so stacked switches with words of different lengths put their thumbs at different x (S-06). Each switch of the
 * group takes the widest one's preferred width as its minimum, so they end, and their thumbs stand, at one x in every
 * display language. The width follows the words, the font and the skin, which the switch has only once it is shown.
 */
// Checkstyle parses source text before Lombok runs, so it cannot see the private constructor (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SwitchGroup {

    /**
     * Gives every switch the widest one's preferred width as its minimum, for as long as the switches live.
     *
     * @param switches the switches of one column, at least two; each must sit where its width is not stretched
     */
    public static void align(final ToggleSwitch... switches) {
        Objects.requireNonNull(switches, "switches");
        final List<ToggleSwitch> group = List.of(switches);
        log.debug("lining up the thumbs of {} switches {}", group.size(), ids(group));
        final Observable[] inputs = group.stream()
                .flatMap(each -> Stream.of(each.skinProperty(), each.textProperty(), each.fontProperty()))
                .toArray(Observable[]::new);
        final DoubleBinding widest = Bindings.createDoubleBinding(
                () -> group.stream()
                        .mapToDouble(each -> each.prefWidth(-1))
                        .max()
                        .orElse(0),
                inputs);
        group.forEach(each -> each.minWidthProperty().bind(widest));
    }

    private static List<String> ids(final List<ToggleSwitch> group) {
        return group.stream().map(ToggleSwitch::getId).toList();
    }
}
