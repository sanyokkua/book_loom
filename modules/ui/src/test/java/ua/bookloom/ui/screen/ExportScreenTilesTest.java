package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.text.Text;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.pipeline.ProofreadSummary;
import ua.bookloom.api.project.ExportRecord;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.TooltipProbe;

/**
 * The four tiles are never blank: before any export they come from the project's counts, and after an export from the
 * stored record of it, also after a restart. Nothing else on the screen hints at a file that does not exist yet.
 */
class ExportScreenTilesTest extends ExportScreenTestBase {

    private static final String SEGMENT_TIP =
            "A segment is a paragraph, heading or caption — one piece of the book's text.";
    private static final Path EPUB = Path.of("Frankenstein.epub");

    // IF the tiles stayed blank until an export, THEN the screen would look empty and say nothing of the book.
    @Test
    void tiles_beforeAnyExport_read74Of142FromTheProject() throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);

        awaitFx(() -> "74 of 142".equals(labelText("export-written-value")));

        assertThat(textOf("export-written")).contains("segments done");
        assertThat(labelText("export-auto-value")).isEqualTo("50");
        assertThat(labelText("export-reviewed-value")).isEqualTo("6");
        assertThat(labelText("export-valid-value")).isEqualTo("—");
        assertThat(textOf("export-valid")).contains("checked when written");
    }

    // IF a segment count carried no explanation, THEN "segments done" would leave a person guessing what is counted.
    @ParameterizedTest
    @ValueSource(strings = {"export-written", "export-auto", "export-reviewed"})
    void tiles_eachSegmentCount_explainsWhatASegmentIs(final String tileId) throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);
        awaitFx(() -> "74 of 142".equals(labelText("export-written-value")));

        assertThat(TooltipProbe.tipText(required(tileId))).isEqualTo(SEGMENT_TIP);
    }

    // IF checks and result actions showed before an export, THEN they would vouch for a file that does not exist.
    @Test
    void tiles_beforeAnyExport_showNoChecksAndNoOpenActions() throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);
        awaitFx(() -> "74 of 142".equals(labelText("export-written-value")));

        assertThat(optional("export-check-reopened")).isNull();
        assertThat(isShown("export-checks")).isFalse();
        assertThat(isShown("export-open-book")).isFalse();
    }

    // IF the stored record were ignored, THEN a restart would make the screen forget what was written.
    @Test
    void tiles_withAStoredExportRecord_comeFromItEvenWhenTheLiveCountsAreOtherwise() throws TimeoutException {
        repository()
                .recordExport(
                        "p1",
                        new ExportRecord(
                                Instant.parse("2026-10-20T09:00:00Z"),
                                Path.of("Frankenstein.uk.epub"),
                                70,
                                72,
                                0,
                                0,
                                50,
                                6,
                                new ua.bookloom.api.pipeline.ProofreadSummary(12, 3),
                                List.of()));
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);

        awaitFx(() -> "70 of 142".equals(labelText("export-written-value")));

        assertThat(textOf("export-written")).contains("segments written");
        assertThat(labelText("export-valid-value")).isEqualTo("✓");
        assertThat(textOf("export-valid")).contains("checked: opens, nothing missing");
    }

    // The auto and reviewed tiles are the project's live figures, not part of what the record froze.
    @Test
    void tiles_withAStoredExportRecord_keepTheAutoAndReviewedTilesLive() throws TimeoutException {
        repository()
                .recordExport(
                        "p1",
                        new ExportRecord(
                                Instant.parse("2026-10-20T09:00:00Z"),
                                Path.of("Frankenstein.uk.epub"),
                                70,
                                72,
                                0,
                                0,
                                1,
                                1,
                                new ua.bookloom.api.pipeline.ProofreadSummary(12, 3),
                                List.of()));
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);

        awaitFx(() -> "70 of 142".equals(labelText("export-written-value")));

        assertThat(labelText("export-auto-value")).isEqualTo("50");
        assertThat(labelText("export-reviewed-value")).isEqualTo("6");
    }

    // IF the summary were kept in the stored record only, THEN a restart would erase what the export was written with;
    // it is the list's own line, not a loose one under the tiles.
    @Test
    void proofreadLine_storedExport_isTheListsCheckAfterARestart() throws TimeoutException {
        repository().recordExport("p1", storedExport());
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);

        awaitFx(() -> "70 of 142".equals(labelText("export-written-value")));

        assertThat(optional("export-proofread-line")).isNull();
        assertThat(labelText("export-check-proofread"))
                .isEqualTo("Proofread: 12 segments re-read, 3 worth a second look");
        assertThat(optional("export-check-reopened")).isNull();
    }

    @Test
    void proofreadLine_noExport_isAbsent() throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);

        awaitFx(() -> "74 of 142".equals(labelText("export-written-value")));

        assertThat(optional("export-proofread-line")).isNull();
        assertThat(optional("export-check-proofread")).isNull();
    }

    // IF the sentence stood loose under the tiles as well, THEN the screen would say it twice in two indents.
    @Test
    void result_afterExport_saysTheProofreadLineOnce() throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);
        exportService().reportWith(report(Path.of("Frankenstein.uk.epub"), List.of(), new ProofreadSummary(12, 3)));
        onFx(() -> button("export-run").fire());
        awaitFx(() -> exports().outcome().get() != null);

        final List<String> lines = ThemeTestSupport.onFx(() -> scene.getRoot().lookupAll(".label").stream()
                .filter(node -> !insideCard(node))
                .map(node -> ((Label) node).getText())
                .filter(text -> text != null && text.contains("Proofread:"))
                .toList());

        assertThat(optional("export-proofread-line")).isNull();
        assertThat(lines).containsExactly("Proofread: 12 segments re-read, 3 worth a second look");
    }

    // IF a warning's words started at the left edge, THEN they would sit 14 pt left of the ticked lines above.
    @Test
    void check_warningAndTick_startTheirWordsAtOneX() throws TimeoutException {
        desk.willAnswerCounts(counts(68));
        openAndShowExport(EPUB);
        exportService().reportWith(report(Path.of("Frankenstein.uk.epub"), List.of(), new ProofreadSummary(12, 3)));
        onFx(() -> button("export-run").fire());
        awaitFx(() -> exports().outcome().get() != null);

        final double tick = wordsX("export-check-reopened");
        final double warning = wordsX("export-check-proofread");

        assertThat(warning).isCloseTo(tick, org.assertj.core.data.Offset.offset(0.6));
    }

    private double wordsX(final String id) {
        return ThemeTestSupport.onFx(() -> {
            final Text words = required(id).lookupAll(".text").stream()
                    .map(Text.class::cast)
                    .filter(text -> !"✓".equals(text.getText()))
                    .findFirst()
                    .orElseThrow();
            // The old line carried its tick in its own text: its words began after "✓ ".
            final Text lead = new Text(words.getText().startsWith("✓ ") ? "✓ " : "");
            lead.setFont(words.getFont());
            return words.localToScene(words.getBoundsInLocal()).getMinX()
                    + lead.getLayoutBounds().getWidth();
        });
    }

    private static boolean insideCard(final Node node) {
        for (Node up = node; up != null; up = up.getParent()) {
            if ("export-complete-card".equals(up.getId())) {
                return true;
            }
        }
        return false;
    }

    private static ExportRecord storedExport() {
        return new ExportRecord(
                Instant.parse("2026-10-20T09:00:00Z"),
                Path.of("Frankenstein.uk.epub"),
                70,
                72,
                0,
                0,
                50,
                6,
                new ProofreadSummary(12, 3),
                List.of());
    }
}
