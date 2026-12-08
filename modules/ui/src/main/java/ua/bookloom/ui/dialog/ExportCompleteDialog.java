package ua.bookloom.ui.dialog;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.ui.ModalHost;
import ua.bookloom.ui.control.Banner;
import ua.bookloom.ui.control.Tips;
import ua.bookloom.ui.control.Wrapped;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ExportOutcome;
import ua.bookloom.ui.state.ExportReportLines;
import ua.bookloom.ui.state.FileRevealer;
import ua.bookloom.ui.state.FileSizes;
import ua.bookloom.ui.state.ShortPath;
import ua.bookloom.ui.state.Tone;

/**
 * The card that reports a written book: the file, its whole path, the verification result and the size, with Open folder
 * and Open book. It is the export's one success notice, so nothing else announces the same success. Shown in the
 * shell's modal host like the About card, so the stylesheet and the active theme block reach it.
 */
@Slf4j
@Singleton
public final class ExportCompleteDialog {

    private static final String EXPORT_COMPLETE_BUTTON_PRESSED = "export-complete button {} pressed";

    static final String CARD_ID = "export-complete-card";
    static final String CLOSE_ID = "export-complete-close";
    static final String FOLDER_ID = "export-complete-folder";
    private static final double PATH_MAX_WIDTH = 420;
    private static final double PROOFREAD_GAP = 10;
    private static final Path HOME = Path.of(System.getProperty("user.home", ""));

    static final String OPEN_ID = "export-complete-open";

    private final ModalHost modalHost;
    private final Messages messages;
    private final FileRevealer revealer;
    private final TextClipboard clipboard;

    /**
     * Creates the dialog.
     *
     * @param modalHost the shared overlay the card is shown in
     * @param messages the catalogue every word of the card comes from
     * @param revealer what Open folder and Open book ask of the system
     * @param clipboard where Copy path puts the file's path
     */
    @Inject
    public ExportCompleteDialog(
            final ModalHost modalHost,
            final Messages messages,
            final FileRevealer revealer,
            final TextClipboard clipboard) {
        this.modalHost = Objects.requireNonNull(modalHost, "modalHost");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.revealer = Objects.requireNonNull(revealer, "revealer");
        this.clipboard = Objects.requireNonNull(clipboard, "clipboard");
    }

    /**
     * Shows the card for a finished export. FX thread only.
     *
     * @param outcome the report and the size of the written file
     */
    public void show(final ExportOutcome outcome) {
        Objects.requireNonNull(outcome, "outcome");
        log.debug("showing the export-complete card for {}", outcome.report().destination());
        card(outcome).show();
    }

    /**
     * Shows the card when the window is free: at once when no card is open and no model work is visible, else after
     * they are gone, so a finished export never lands on a question or on the work's own dialog. FX thread only.
     *
     * @param outcome the report and the size of the written file
     */
    public void showWhenFree(final ExportOutcome outcome) {
        Objects.requireNonNull(outcome, "outcome");
        log.debug(
                "export-complete card for {} waits for a free window",
                outcome.report().destination());
        modalHost.showWhenFree(card(outcome).card());
    }

    private FormCard card(final ExportOutcome outcome) {
        final Path file = outcome.report().destination();
        final FormCard card = new FormCard(
                modalHost, messages, CARD_ID, ModalCard.Size.WIDE, messages.get(MessageKey.EXPORT_COMPLETE_TITLE));
        card.card().setContent(body(file, outcome));
        buttons(card, file);
        return card;
    }

    private Node body(final Path file, final ExportOutcome outcome) {
        final long sizeBytes = outcome.sizeBytes();
        final ExportReport report = outcome.report();
        final Label written =
                Wrapped.label(messages.get(MessageKey.EXPORT_COMPLETE_WRITTEN, file.getFileName()), "dialog-text");
        written.setMaxWidth(PATH_MAX_WIDTH);
        // Plain success-coloured words after a check mark, as the export screen's own checks read: a row value, not a
        // chip.
        final Label mark = new Label("✓");
        mark.getStyleClass().add(Tone.OK.statusClass());
        final Label verified = plain(messages.get(MessageKey.EXPORT_COMPLETE_VERIFIED));
        verified.setId("export-complete-verified");
        verified.getStyleClass().add(Tone.OK.statusClass());
        verified.setGraphic(mark);
        // The whole written path is also one hover away.
        Tips.install(written, file.toString());
        // Saved as is the written file itself, folder and name, so the person can tell which file in the folder is
        // the book. A long path wraps inside the card, only after a "/" or a "▸", never inside a name; the tooltip and
        // Copy path keep the whole path.
        final Label location = plain(ShortPath.of(file, HOME).displayText());
        location.setId("export-complete-location");
        location.setWrapText(true);
        location.setMaxWidth(PATH_MAX_WIDTH);
        Tips.install(location, file.toString());
        final VBox body = new VBox(
                written,
                row(MessageKey.EXPORT_COMPLETE_LOCATION, location, copyPath(file)),
                row(MessageKey.EXPORT_COMPLETE_VALIDATION, verified),
                row(MessageKey.EXPORT_COMPLETE_SIZE, plain(FileSizes.format(sizeBytes, messages))));
        addReport(body, report);
        return body;
    }

    private void addReport(final VBox body, final ExportReport report) {
        final List<String> names = ExportReportLines.sideFileNames(report);
        if (!names.isEmpty()) {
            final VBox files = new VBox();
            names.forEach(name -> files.getChildren().add(plain(name)));
            final Label key = new Label(messages.get(MessageKey.EXPORT_COMPLETE_SIDE_FILES));
            key.getStyleClass().add("kv-key");
            final HBox row = new HBox(key, files);
            row.getStyleClass().add("kv");
            body.getChildren().add(row);
        }
        final Label proofread = plain(ExportReportLines.proofreadLine(messages, report.proofread()));
        proofread.setId("export-complete-proofread");
        proofread.setWrapText(true);
        VBox.setMargin(proofread, new Insets(PROOFREAD_GAP, 0, 0, 0));
        body.getChildren().add(proofread);
        addPartialWarnings(body, report);
    }

    // A partial book is never a surprise: segments nobody translated yet, and those whose translation broke the
    // formatting, were written in the source language. Each is a warning strip, so its words keep the body contrast.
    private void addPartialWarnings(final VBox body, final ExportReport report) {
        final int untranslated = report.pending() - report.sourceFallbacks().size();
        if (untranslated > 0) {
            log.debug("the export wrote {} untranslated segment(s) in the source language", untranslated);
            body.getChildren()
                    .add(warning(
                            "export-complete-pending", messages.get(MessageKey.EXPORT_COMPLETE_PENDING, untranslated)));
        }
        ExportReportLines.sourceFallbacks(messages, report)
                .ifPresent(line -> body.getChildren().add(warning("export-complete-source-fallbacks", line)));
        ExportReportLines.noTargetFallbacks(messages, report)
                .ifPresent(line -> body.getChildren().add(warning("export-complete-no-target", line)));
        ExportReportLines.awaitingGender(messages, report.proofread())
                .ifPresent(line -> body.getChildren().add(warning("export-complete-awaiting-gender", line)));
        ExportReportLines.suggestedGender(messages, report.proofread())
                .ifPresent(line -> body.getChildren().add(warning("export-complete-suggested-gender", line)));
        ExportReportLines.reportFile(messages, report).ifPresent(line -> {
            final Label note = plain(line);
            note.setId("export-complete-report");
            note.setWrapText(true);
            body.getChildren().add(note);
        });
    }

    private static Banner warning(final String id, final String text) {
        return new Banner(id, Tone.WARN, "", text);
    }

    private static Label plain(final String text) {
        final Label value = new Label(text);
        value.getStyleClass().add("kv-value");
        return value;
    }

    private Button copyPath(final Path file) {
        final Button copy = Tips.install(
                messages,
                new Button(messages.get(MessageKey.EXPORT_COMPLETE_COPY)),
                MessageKey.EXPORT_COMPLETE_COPY_TIP);
        copy.setId("export-complete-copy");
        copy.getStyleClass().add("btn-secondary");
        // A long path wraps beside it; the button keeps its whole word (Ukrainian is longer).
        copy.setMinWidth(Region.USE_PREF_SIZE);
        copy.setOnAction(event -> {
            log.debug("export-complete copy path pressed");
            clipboard.copy(file.toString());
        });
        return copy;
    }

    private Node row(final MessageKey label, final Node... values) {
        final Label key = new Label(messages.get(label));
        key.getStyleClass().add("kv-key");
        final HBox row = new HBox(key);
        row.getChildren().addAll(values);
        row.getStyleClass().add("kv");
        // Copy path shares the first path line's baseline instead of hanging from the row's top.
        row.setAlignment(Pos.BASELINE_LEFT);
        return row;
    }

    private void buttons(final FormCard card, final Path file) {
        card.button(
                CLOSE_ID,
                messages.get(MessageKey.COMMON_CLOSE),
                MessageKey.COMMON_CLOSE_TIP,
                ButtonBar.ButtonData.CANCEL_CLOSE,
                "btn-secondary",
                () -> log.debug(EXPORT_COMPLETE_BUTTON_PRESSED, CLOSE_ID));
        card.button(
                FOLDER_ID,
                messages.get(MessageKey.EXPORT_REVEAL),
                MessageKey.EXPORT_REVEAL_TIP,
                ButtonBar.ButtonData.OTHER,
                "btn-secondary",
                () -> {
                    log.debug(EXPORT_COMPLETE_BUTTON_PRESSED, FOLDER_ID);
                    revealer.reveal(file);
                });
        card.button(
                OPEN_ID,
                messages.get(MessageKey.EXPORT_OPEN_BOOK),
                MessageKey.EXPORT_OPEN_BOOK_TIP,
                ButtonBar.ButtonData.OK_DONE,
                "btn-primary",
                () -> {
                    log.debug(EXPORT_COMPLETE_BUTTON_PRESSED, OPEN_ID);
                    revealer.open(file);
                });
    }
}
