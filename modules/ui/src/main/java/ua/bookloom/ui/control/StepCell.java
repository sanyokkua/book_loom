package ua.bookloom.ui.control;

import java.util.function.Predicate;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.StepEntry;

/** One step: its marker, its name and its one result line. Logs nothing: rows change up to ten times a second. */
final class StepCell extends ListCell<StepEntry> {

    private static final String SUB = "progress-step-sub";

    private final Messages messages;
    private final @Nullable String idPrefix;
    private final Predicate<StepEntry> under;
    private final @Nullable Tooltip tip;
    private final Label marker = new Label();
    private final Label name = new Label();
    private final Label result = new Label();
    private final HBox row;

    /**
     * Builds a cell.
     *
     * @param messages the catalogue the step's words come from
     * @param idPrefix the start of the cell's id, followed by its index, or {@code null} for a cell with none
     */
    StepCell(final Messages messages, final @Nullable String idPrefix) {
        this(messages, idPrefix, step -> false, null);
    }

    /**
     * Builds a cell of a narrow list, which sets a row listed under another one in (the theme's {@code
     * progress-step-sub}) and gives its whole words on hover, as a narrow list may cut them.
     *
     * @param messages the catalogue the step's words come from
     * @param under whether a step is listed under the step before it
     * @return the cell
     */
    static StepCell narrow(final Messages messages, final Predicate<StepEntry> under) {
        return new StepCell(messages, null, under, Tips.tooltip(""));
    }

    private StepCell(
            final Messages messages,
            final @Nullable String idPrefix,
            final Predicate<StepEntry> under,
            final @Nullable Tooltip tip) {
        this.messages = messages;
        this.idPrefix = idPrefix;
        this.under = under;
        this.tip = tip;
        name.getStyleClass().add("progress-step-name");
        result.getStyleClass().add("progress-step-result");
        marker.getStyleClass().add("progress-marker");
        row = new HBox(marker, new VBox(name, result));
        row.getStyleClass().add("progress-step");
        row.setAlignment(Pos.CENTER_LEFT);
    }

    @Override
    protected void updateItem(final @Nullable StepEntry item, final boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            setId(null);
            setGraphic(null);
            setAccessibleText(null);
            setTooltip(null);
            return;
        }
        setId(idPrefix == null ? null : idPrefix + getIndex());
        final StepWords.Look look = StepWords.Look.of(item);
        marker.setText(look.glyph());
        marker.getStyleClass().removeIf(style -> style.startsWith("progress-marker-"));
        marker.getStyleClass().add("progress-marker-" + look.token());
        name.setText(StepWords.name(messages, item));
        result.setText(StepWords.result(messages, item));
        final String words = name.getText() + ", " + result.getText();
        setAccessibleText(words);
        if (tip != null) {
            tip.setText(words);
            setTooltip(tip);
        }
        row.getStyleClass().remove(SUB);
        if (under.test(item)) {
            row.getStyleClass().add(SUB);
        }
        setGraphic(row);
    }
}
