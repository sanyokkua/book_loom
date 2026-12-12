package ua.bookloom.api.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.project.TermType;

/** {@code RenderingReport}'s invariants: a row's state follows its renderings, and no count exceeds the row's. */
class RenderingReportTest {

    private static final Rendering ONE = new Rendering("Гейл", 3);
    private static final Rendering TWO = new Rendering("Хейл", 1);

    private static List<Rendering> renderings(final int count) {
        return List.of(ONE, TWO).subList(0, count);
    }

    @ParameterizedTest(name = "{0} renderings as {1}")
    @CsvSource({"0, AGREED", "0, SPLIT", "1, NONE", "1, SPLIT", "2, NONE", "2, AGREED"})
    void row_stateDisagreesWithTheRenderings_isRejected(final int count, final State state) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Row("Hale", TermType.CHARACTER, 4, renderings(count), state));
    }

    @Test
    void row_renderingInMoreParagraphsThanTheRowIsNamedIn_isRejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Row("Hale", TermType.CHARACTER, 2, List.of(ONE), State.AGREED));
    }

    @Test
    void rendering_blankTextOrNoParagraph_isRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Rendering(" ", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Rendering("Гейл", 0));
    }

    @Test
    void report_negativeCount_isRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RenderingReport(List.of(), 0, -1, 0, 0));
    }

    @Test
    void count_rowsInEachState_areCounted() {
        final RenderingReport report = new RenderingReport(
                List.of(
                        new Row("Hale", TermType.CHARACTER, 4, List.of(ONE, TWO), State.SPLIT),
                        new Row("Velk", TermType.PLACE, 3, List.of(ONE), State.AGREED),
                        new Row("Orrin", TermType.CHARACTER, 3, List.of(), State.NONE),
                        new Row("Brask", TermType.CHARACTER, 5, List.of(ONE), State.AGREED)),
                0,
                0,
                0,
                0);

        assertThat(List.of(report.count(State.AGREED), report.count(State.SPLIT), report.count(State.NONE)))
                .containsExactly(2, 1, 1);
    }
}
