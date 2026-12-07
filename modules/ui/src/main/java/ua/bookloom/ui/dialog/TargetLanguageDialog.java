package ua.bookloom.ui.dialog;

import static ua.bookloom.ui.theme.StyleClasses.BTN_PRIMARY;
import static ua.bookloom.ui.theme.StyleClasses.BTN_SECONDARY;
import static ua.bookloom.ui.theme.StyleClasses.DIALOG_SUB;
import static ua.bookloom.ui.theme.StyleClasses.DIALOG_TEXT;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.ModalHost;
import ua.bookloom.ui.control.SearchableCombo;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.LanguageNames;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/**
 * The {@link TargetLanguagePrompt} shown as a card in the shell's modal host. A language another project of the book
 * already uses is marked in the list and keeps Start off with a hint: the store would refuse a second project with the
 * same pair, and naming one is the Book Brief's question, not this one's (design D23).
 */
@Slf4j
@Singleton
public final class TargetLanguageDialog implements TargetLanguagePrompt {

    private static final String PREFIX = "targetlanguage-";
    private static final double ROW_GAP = 4;

    private final ModalHost modalHost;
    private final Messages messages;
    private final LanguageNames languages;

    /**
     * Creates the dialog.
     *
     * @param modalHost the shared overlay the card is shown in
     * @param messages the catalogue every word of the card comes from
     * @param languages names the languages in the list
     */
    @Inject
    public TargetLanguageDialog(final ModalHost modalHost, final Messages messages, final LanguageNames languages) {
        this.modalHost = Objects.requireNonNull(modalHost, "modalHost");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.languages = Objects.requireNonNull(languages, "languages");
    }

    @Override
    public void ask(
            final @Nullable String sourceTag,
            final List<String> usedTargets,
            final Consumer<String> onChosen,
            final Runnable cancelled) {
        Objects.requireNonNull(usedTargets, "usedTargets");
        Objects.requireNonNull(onChosen, "onChosen");
        Objects.requireNonNull(cancelled, "cancelled");
        log.debug("asking for the target language: source {}, targets already used {}", sourceTag, usedTargets);
        final Runnable cancel = () -> {
            log.debug("target language question cancelled: nothing is stored");
            cancelled.run();
        };
        final List<String> used = List.copyOf(usedTargets);
        final SearchableCombo<String> into =
                LanguageBoxes.targets(languages, messages, sourceTag, tag -> used.contains(tag) ? 1 : 0);
        new Card(into, used, onChosen, cancel).show();
    }

    /** One opening of the card and the little state its button depends on. */
    private final class Card {

        private final List<String> used;
        private final FormCard form;
        private final SearchableCombo<String> into;
        private final Label hint = Wrapped.label("", DIALOG_SUB);
        private final Button start;

        Card(
                final SearchableCombo<String> into,
                final List<String> used,
                final Consumer<String> onChosen,
                final Runnable cancelled) {
            this.used = used;
            this.into = into;
            this.form = new FormCard(
                    modalHost,
                    messages,
                    PREFIX + "card",
                    ModalCard.Size.DIALOG,
                    messages.get(MessageKey.DIALOG_TARGET_LANGUAGE_TITLE));
            this.start = addButtons(onChosen, cancelled);
            form.onEscape(cancelled);
            configureBox();
            hint.setId(PREFIX + "hint");
            hint.setText(messages.get(MessageKey.DIALOG_TARGET_LANGUAGE_USED));
            form.body(Wrapped.label(messages.get(MessageKey.DIALOG_TARGET_LANGUAGE_BODY), DIALOG_TEXT), field(), hint);
            into.committedProperty().addListener((observable, old, now) -> refresh());
            refresh();
        }

        private Button addButtons(final Consumer<String> onChosen, final Runnable cancelled) {
            form.button(
                    PREFIX + "cancel",
                    messages.get(MessageKey.COMMON_CANCEL),
                    MessageKey.COMMON_CANCEL_TIP,
                    ButtonBar.ButtonData.CANCEL_CLOSE,
                    BTN_SECONDARY,
                    cancelled);
            return form.button(
                    PREFIX + "start",
                    messages.get(MessageKey.DIALOG_TARGET_LANGUAGE_START),
                    MessageKey.DIALOG_TARGET_LANGUAGE_START_TIP,
                    ButtonBar.ButtonData.OK_DONE,
                    BTN_PRIMARY,
                    () -> {
                        final String target = Objects.requireNonNull(into.getCommitted(), "target");
                        log.debug("target language {} chosen", target);
                        onChosen.accept(target);
                    });
        }

        private void configureBox() {
            into.setId(PREFIX + "into");
            into.setPromptText(messages.get(MessageKey.DIALOG_TRANSLATE_INTO_INTO_PROMPT));
            into.setMaxWidth(Double.MAX_VALUE);
            Tips.install(messages, into, MessageKey.DIALOG_TRANSLATE_INTO_INTO_TIP);
        }

        // The visible caption names the box for a screen reader too, as the other language card's does.
        private Node field() {
            final Label caption = new Label(messages.get(MessageKey.DIALOG_TRANSLATE_INTO_INTO));
            caption.getStyleClass().add("field-label");
            caption.setLabelFor(into);
            return new VBox(ROW_GAP, caption, into);
        }

        // The box is the card's one question, so typing a language name works at once.
        void show() {
            form.show();
            FormCard.focusWhenShown(into.getEditor(), false);
        }

        // The hint takes room only while it says something, so the card stays short until a used language is chosen.
        private void refresh() {
            final @Nullable String target = into.getCommitted();
            final boolean taken = target != null && used.contains(target);
            log.debug("target language box holds {}, already used {}", target, taken);
            hint.setVisible(taken);
            hint.setManaged(taken);
            start.setDisable(target == null || taken);
        }
    }
}
