package ua.bookloom.ui.dialog;

import static ua.bookloom.ui.theme.StyleClasses.BTN_SECONDARY;

import java.util.Objects;
import java.util.function.Function;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.i18n.GlossaryLabels;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.NamesStyleViewModel;
import ua.bookloom.ui.state.NewTerm;

/**
 * The Add term card: source, target, type, gender and State (pinned, or locked), in the shape the reference gives every dialog.
 *
 * <p>The card stays open when the term is refused and says why beside the buttons, so the person corrects the field
 * instead of typing the term again. It never decides what is refused: the view model does, so the table's edits, an
 * import and this card cannot disagree.
 */
@Slf4j
public final class AddTermDialog {

    static final String CARD_ID = "add-term-card";
    private static final double FIELD_SPACING = 4;
    private static final double ROW_SPACING = 12;
    private static final double HALF = 50;

    private final Messages messages;
    private final NamesStyleViewModel glossary;
    private final Runnable onClose;
    private final TextField source = field("add-term-source");
    private final TextField target = field("add-term-target");
    private final ComboBox<TermType> type;
    private final ComboBox<Gender> gender;
    private final ComboBox<TargetState> state;
    private final Label message = new Label();

    /**
     * Prepares the card's fields, empty; one instance backs one opening.
     *
     * @param messages the catalogue every word is drawn from
     * @param glossary what a term is added through
     * @param onClose what Cancel does, and what follows an added term
     */
    public AddTermDialog(final Messages messages, final NamesStyleViewModel glossary, final Runnable onClose) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.glossary = Objects.requireNonNull(glossary, "glossary");
        this.onClose = Objects.requireNonNull(onClose, "onClose");
        this.type = choice("add-term-type", TermType.values(), TermType.CHARACTER, this::typeLabel);
        this.gender = choice("add-term-gender", Gender.values(), Gender.UNKNOWN, this::genderLabel);
        this.state = choice(
                "add-term-state",
                new TargetState[] {TargetState.PINNED, TargetState.LOCKED},
                TargetState.PINNED,
                value -> GlossaryLabels.state(messages, value));
        message.setId("add-term-message");
        message.setWrapText(true);
        message.getStyleClass().add("dialog-sub");
        message.setVisible(false);
        message.setManaged(false);
        // A refusal speaks of what was confirmed; once a field changes it no longer holds, and Add asks again.
        source.textProperty().addListener((observed, was, now) -> clearRefusal());
        target.textProperty().addListener((observed, was, now) -> clearRefusal());
        type.valueProperty().addListener((observed, was, now) -> clearRefusal());
        gender.valueProperty().addListener((observed, was, now) -> clearRefusal());
        state.valueProperty().addListener((observed, was, now) -> clearRefusal());
    }

    /**
     * The card holding the fields.
     *
     * @return the card's root node, ready for {@code ModalHost.show}
     */
    public Node card() {
        final ModalCard card = new ModalCard(ModalCard.Size.WIDE);
        card.setId(CARD_ID);
        card.header(
                ModalCard.title(messages.get(MessageKey.DIALOG_ADD_TERM_TITLE)),
                ModalCard.subtitle(messages.get(MessageKey.DIALOG_ADD_TERM_SUBTITLE)));
        addTips();
        card.setContent(form());
        buttons(card);
        return card;
    }

    // One grid, two equal columns, so Type stands under Source and Gender under Target whatever each control asks.
    private GridPane form() {
        final GridPane grid = new GridPane();
        grid.setHgap(ROW_SPACING);
        grid.setVgap(ROW_SPACING);
        grid.getColumnConstraints().addAll(half(), half());
        grid.addRow(
                0,
                labelled(MessageKey.DIALOG_ADD_TERM_SOURCE, source),
                labelled(MessageKey.DIALOG_ADD_TERM_TARGET, target));
        grid.addRow(
                1,
                labelled(MessageKey.DIALOG_ADD_TERM_TYPE, type),
                labelled(MessageKey.DIALOG_ADD_TERM_GENDER, gender));
        grid.add(labelled(MessageKey.DIALOG_ADD_TERM_STATE, state), 0, 2);
        grid.add(message, 0, 3, 2, 1);
        return grid;
    }

    private static ColumnConstraints half() {
        final ColumnConstraints column = new ColumnConstraints();
        column.setPercentWidth(HALF);
        column.setMinWidth(0);
        return column;
    }

    private void buttons(final ModalCard card) {
        Tips.install(
                        messages,
                        card.button(
                                messages.get(MessageKey.DIALOG_ADD_TERM_CANCEL),
                                ButtonBar.ButtonData.CANCEL_CLOSE,
                                "add-term-cancel",
                                BTN_SECONDARY),
                        MessageKey.DIALOG_ADD_TERM_CANCEL_TIP)
                .setOnAction(event -> onClose.run());
        Tips.install(
                        messages,
                        card.button(
                                messages.get(MessageKey.DIALOG_ADD_TERM_CONFIRM),
                                ButtonBar.ButtonData.OK_DONE,
                                "add-term-confirm",
                                "btn-primary"),
                        MessageKey.DIALOG_ADD_TERM_CONFIRM_TIP)
                .setOnAction(event -> confirm());
    }

    private void addTips() {
        Tips.install(messages, source, MessageKey.DIALOG_ADD_TERM_SOURCE_TIP);
        Tips.install(messages, target, MessageKey.DIALOG_ADD_TERM_TARGET_TIP);
        Tips.install(messages, type, MessageKey.DIALOG_ADD_TERM_TYPE_TIP);
        Tips.install(messages, gender, MessageKey.DIALOG_ADD_TERM_GENDER_TIP);
        Tips.install(messages, state, MessageKey.DIALOG_ADD_TERM_STATE_TIP);
    }

    private void confirm() {
        final NewTerm term =
                new NewTerm(source.getText(), target.getText(), type.getValue(), gender.getValue(), state.getValue());
        glossary.rowChanges().add(term, this::added, this::refused);
    }

    private void added() {
        log.debug("the term was added: closing the card");
        onClose.run();
    }

    private void refused(final String reason) {
        log.debug("the term was refused: the card stays open");
        message.setText(reason);
        message.setVisible(true);
        message.setManaged(true);
    }

    private void clearRefusal() {
        if (message.isVisible()) {
            log.debug("a field changed after a refusal: the reason is cleared");
            message.setText("");
            message.setVisible(false);
            message.setManaged(false);
        }
    }

    private static TextField field(final String id) {
        final TextField field = new TextField();
        field.setId(id);
        return field;
    }

    private <T> ComboBox<T> choice(
            final String id, final T[] values, final T initial, final Function<T, String> label) {
        final ComboBox<T> box = new ComboBox<>(FXCollections.observableArrayList(values));
        box.setId(id);
        box.setValue(initial);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override
            public String toString(final T value) {
                return value == null ? "" : label.apply(value);
            }

            @Override
            public T fromString(final String text) {
                return initial;
            }
        });
        return box;
    }

    private String typeLabel(final TermType type) {
        return GlossaryLabels.type(messages, type);
    }

    private String genderLabel(final Gender gender) {
        return GlossaryLabels.gender(messages, gender);
    }

    private Node labelled(final MessageKey caption, final Region control) {
        final Label label = new Label(messages.get(caption));
        label.getStyleClass().add("field-label");
        control.setMaxWidth(Double.MAX_VALUE);
        return new VBox(FIELD_SPACING, label, control);
    }
}
