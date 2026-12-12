package ua.bookloom.ui.control;

import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.controlsfx.control.ToggleSwitch;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ProgressDialogModel;
import ua.bookloom.ui.state.StepEntry;

/**
 * The progress dialog's left side: the follow switch over the list of steps, each with a marker and one result line.
 *
 * <p>A selection counts as the person's only when it happens while their own click or navigation key on the list is
 * being handled; the selection the work moves, and the one the list restores after its rows change, never turn follow
 * off. Tab is no choice. Nothing here logs: rows change up to ten times a second.
 */
final class ProgressStepList extends VBox {

    private static final double SPACING = 8;
    // Also the row height of the live card's Prepare list, which draws the same two-line step cells.
    static final double ROW_HEIGHT = 44;
    private static final double LIST_BORDER = 2;
    private static final Set<KeyCode> CHOOSING_KEYS = Set.of(
            KeyCode.UP, KeyCode.DOWN, KeyCode.HOME, KeyCode.END, KeyCode.PAGE_UP, KeyCode.PAGE_DOWN, KeyCode.SPACE);

    private final ProgressDialogModel model;
    private final ListView<StepEntry> list = new ListView<>();
    private boolean personGesture;

    ProgressStepList(final ProgressDialogModel model, final Messages messages) {
        this(model, messages, false);
    }

    /**
     * Builds the list.
     *
     * @param model the steps, the selection and the follow switch it reads
     * @param messages the catalogue the steps' words come from
     * @param newestFirst whether the rows are shown last to first with no follow switch, as a list of finished calls
     */
    ProgressStepList(final ProgressDialogModel model, final Messages messages, final boolean newestFirst) {
        this(model, messages, newestFirst, null, true);
    }

    /**
     * Builds a list of only the rows {@code shown} keeps, as one section of a dialog that groups its steps.
     *
     * @param model the steps, the selection and the follow switch it reads
     * @param messages the catalogue the steps' words come from
     * @param shown which rows the section holds
     * @param withFollow whether this section carries the follow switch; one section of a dialog does
     */
    ProgressStepList(
            final ProgressDialogModel model,
            final Messages messages,
            final Predicate<StepEntry> shown,
            final boolean withFollow) {
        this(model, messages, false, shown, withFollow);
    }

    private ProgressStepList(
            final ProgressDialogModel model,
            final Messages messages,
            final boolean newestFirst,
            final @Nullable Predicate<StepEntry> shown,
            final boolean withFollow) {
        Objects.requireNonNull(messages, "messages");
        super(SPACING);
        this.model = Objects.requireNonNull(model, "model");
        getStyleClass().add("progress-steps-pane");
        final ToggleSwitch follow = Tips.install(
                messages, new ToggleSwitch(messages.get(MessageKey.PROGRESS_FOLLOW)), MessageKey.PROGRESS_FOLLOW_TIP);
        follow.setId("progress-follow");
        follow.setVisible(!newestFirst && withFollow);
        follow.setManaged(!newestFirst && withFollow);
        follow.selectedProperty().bindBidirectional(model.follow());
        list.setId("progress-steps");
        list.getStyleClass().add("progress-steps");
        list.setFixedCellSize(ROW_HEIGHT);
        list.setItems(newestFirst ? reversedRows() : filteredRows(shown));
        list.setCellFactory(view -> new StepCell(messages, "progress-step-"));
        VBox.setVgrow(list, Priority.ALWAYS);
        getChildren().addAll(follow, list);
        wireSelection();
    }

    // A copy that follows the model's rows, last first.
    private ObservableList<StepEntry> reversedRows() {
        final ObservableList<StepEntry> reversed =
                FXCollections.observableArrayList(model.rows().reversed());
        model.rows().addListener((ListChangeListener<StepEntry>)
                change -> reversed.setAll(model.rows().reversed()));
        return reversed;
    }

    /**
     * Makes the list as tall as its rows while another group shares the column, so every step is shown and the column
     * scrolls instead; restores the list that fills the column and scrolls itself otherwise.
     *
     * @param own {@code true} to size the list to its rows
     */
    void sizeToRows(final boolean own) {
        if (own) {
            final var rowsHeight =
                    Bindings.size(list.getItems()).multiply(ROW_HEIGHT).add(LIST_BORDER);
            list.minHeightProperty().bind(rowsHeight);
            list.prefHeightProperty().bind(rowsHeight);
        } else {
            list.minHeightProperty().unbind();
            list.prefHeightProperty().unbind();
            list.setMinHeight(Region.USE_COMPUTED_SIZE);
            list.setPrefHeight(Region.USE_COMPUTED_SIZE);
        }
    }

    private void wireSelection() {
        list.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> personChoosing());
        list.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> personChoosing());
        list.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (CHOOSING_KEYS.contains(event.getCode())) {
                personChoosing();
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((observed, was, now) -> {
            if (personGesture && now != null) {
                model.choose(now);
            }
        });
        model.selected().addListener((observed, was, now) -> show(now));
        model.rows().addListener((ListChangeListener<StepEntry>)
                change -> show(model.selected().get()));
        show(model.selected().get());
    }

    // The flag spans the dispatch of the press, or of the release: a cell selects on the release when the press was
    // synthesized (touch) or hit the row already chosen, and by then the press's flag has been cleared.
    private void personChoosing() {
        personGesture = true;
        Platform.runLater(() -> personGesture = false);
    }

    private void show(final @Nullable StepEntry selected) {
        if (selected == null) {
            list.getSelectionModel().clearSelection();
            return;
        }
        if (!selected.equals(list.getSelectionModel().getSelectedItem())) {
            list.getSelectionModel().select(selected);
            if (model.follow().get()) {
                list.scrollTo(selected);
            }
        }
    }

    private ObservableList<StepEntry> filteredRows(final @Nullable Predicate<StepEntry> shown) {
        return shown == null ? model.rows() : new FilteredList<>(model.rows(), shown);
    }
}
