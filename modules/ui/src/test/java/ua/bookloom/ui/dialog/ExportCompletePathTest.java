package ua.bookloom.ui.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.ProofreadSummary;
import ua.bookloom.ui.ModalHost;
import ua.bookloom.ui.RecordingFileRevealer;
import ua.bookloom.ui.ShellTestBase;
import ua.bookloom.ui.ShortPathProbe;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.ExportOutcome;
import ua.bookloom.ui.state.FileRevealer;
import ua.bookloom.ui.state.ShortPath;

/** How the export-complete card writes the written file's path, and its Copy path button. */
class ExportCompletePathTest extends ShellTestBase {

    private static final int SIZE = 958_464;
    private static final double MAX_CARD_WIDTH = 720;
    private static final Path LONG_BOOK = Path.of("/Users/someone/Documents/Translations/Glass Harbour — the second"
            + " attempt/with a very long folder name that goes on and on/Glass Harbour.uk.epub");

    private void showPathCopyingTo(final Path book, final List<String> copied) {
        final ExportReport report = new ExportReport(book, 10, 0, 0, 0, 8, 2, List.of(), 10, ProofreadSummary.NONE, 0);
        final ExportCompleteDialog dialog = new ExportCompleteDialog(
                injector.getInstance(ModalHost.class),
                injector.getInstance(Messages.class),
                (RecordingFileRevealer) injector.getInstance(FileRevealer.class),
                copied::add);
        onFx(() -> dialog.showWhenFree(new ExportOutcome(report, SIZE)));
    }

    private Label location() {
        return (Label) required("export-complete-location");
    }

    private void assertBreaksOnlyBetweenNames(final Path book) {
        final String raw = location().getText();
        final ShortPath shortPath = ShortPath.of(book, Path.of(System.getProperty("user.home", "")));
        assertThat(ShortPathProbe.plain(raw)).isEqualTo(shortPath.text());
        assertThat(raw).doesNotContain("Glass Harbour — the second");
        assertThat(raw.split(" "))
                .as("a break point after each separator only")
                .hasSize(shortPath.folders().size() + 1);
        assertThat(TooltipProbe.tipText(location())).isEqualTo(book.toString());
        assertThat(location().isWrapText()).isTrue();
    }

    // IF a folder name could break at its spaces, THEN one folder would read as several.
    @Test
    void path_longFolder_isShortenedAndNeverBrokenInsideAName() {
        showPathCopyingTo(LONG_BOOK, new ArrayList<>());

        assertBreaksOnlyBetweenNames(LONG_BOOK);
        assertThat(ThemeTestSupport.onFx(() ->
                        required(ExportCompleteDialog.CARD_ID).getLayoutBounds().getWidth()))
                .isLessThanOrEqualTo(MAX_CARD_WIDTH);
    }

    @Test
    void path_insideHome_isShortenedAndNeverBrokenInsideAName() {
        final Path book = Path.of(System.getProperty("user.home"), "My Books", "Glass Harbour.uk.epub");
        showPathCopyingTo(book, new ArrayList<>());

        assertBreaksOnlyBetweenNames(book);
    }

    // IF the path could only be read, THEN a person could not paste it into a file manager or a message.
    @Test
    void copyPath_pressed_putsTheWholeFilePathOnTheClipboard() {
        final List<String> copied = new ArrayList<>();
        showPathCopyingTo(LONG_BOOK, copied);

        onFx(((Button) required("export-complete-copy"))::fire);

        assertThat(copied).containsExactly(LONG_BOOK.toString());
        assertThat(TooltipProbe.tipText(required("export-complete-copy"))).contains("clipboard");
    }

    // IF Copy path were a faint ghost button 6 pt below the first path line, THEN it would look unrelated to the path.
    @Test
    void copyPath_shown_isSecondaryAndSharesTheFirstLinesBaseline() {
        showPathCopyingTo(LONG_BOOK, new ArrayList<>());

        final Node copy = required("export-complete-copy");
        assertThat(copy.getStyleClass()).contains("btn-secondary").doesNotContain("btn-ghost");
        final double[] baselines = ThemeTestSupport.onFx(() -> new double[] {baseline(copy), baseline(location())});
        assertThat(baselines[0]).isCloseTo(baselines[1], org.assertj.core.data.Offset.offset(0.6));
    }

    private static double baseline(final Node node) {
        return node.localToScene(0, node.getBaselineOffset()).getY();
    }
}
