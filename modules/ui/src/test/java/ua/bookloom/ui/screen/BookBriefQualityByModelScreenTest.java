package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import org.controlsfx.control.SegmentedButton;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.NameOrigin;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.state.RunState;

/**
 * The Book Brief's line for a quality the AI model chooses (book-brief "Say that the quality is chosen by the model until
 * the person chooses one"): the rule until a segment is decided, the choice afterwards, and nothing once the person
 * chose. The first case, the line of a new brief, is {@code BookBriefScreenTest.quality_dialByModel_saysTheModelChooses}.
 */
class BookBriefQualityByModelScreenTest extends BriefRunScreenTestBase {

    // IF the line kept the rule after the start, THEN the person could not tell which quality the run is using.
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "FAST     | Chosen for the AI model: Fast on a small model.",
                "BALANCED | Chosen for the AI model: Balanced on a large model."
            })
    void quality_dialByModelAfterTheFirstStart_namesWhatWasChosen(final QualityDial chosen, final String line)
            throws Exception {
        openChosenByTheModel(chosen);

        publishRun(RunState.PAUSED, 74);
        showBrief();

        assertThat(isShown("brief-quality-by-model")).isTrue();
        assertThat(textOf("brief-quality-by-model")).isEqualTo(line);
    }

    // IF the line stayed after the person chose, THEN the screen would say the model may still change their choice.
    @Test
    void quality_dialByModelThenMaxChosen_lineIsGoneAndTheMarkCleared() throws Exception {
        openChosenByTheModel(QualityDial.BALANCED);
        showBrief();

        onFx(() -> ((SegmentedButton) required("brief-quality"))
                .getButtons()
                .get(2)
                .setSelected(true));

        assertThat(isShown("brief-quality-by-model")).isFalse();
        assertThat(brief().dialByModel()).isFalse();
    }

    @Test
    void quality_dialChosenByThePerson_showsNoModelLine() throws Exception {
        openAndShowBrief();

        assertThat(isShown("brief-quality-by-model")).isFalse();
    }

    @Test
    void quality_dialByModelUnderUkrainian_isWordedInUkrainian() throws Exception {
        useLocale(Locale.forLanguageTag("uk"));
        openChosenByTheModel(QualityDial.BALANCED);
        showBrief();

        assertThat(textOf("brief-quality-by-model"))
                .isEqualTo("На початку перекладу програма вибере рівень якості залежно від моделі ШІ."
                        + " Для малої моделі — «Швидко», для решти — «Збалансовано».");
    }

    private void openChosenByTheModel(final QualityDial dial) throws TimeoutException {
        projects.willList(List.of(stored("uk", NameOrigin.AUTO, AUTOMATIC_NAME)));
        projects.on(BOOK, Result.ok(chosenByTheModel(BookFixtures.frankensteinImport(), dial)));
        openImport();
        openBook(BOOK);
        chooseTarget();
    }

    private static ImportedBook chosenByTheModel(final ImportedBook book, final QualityDial dial) {
        final BookBrief brief = Objects.requireNonNull(book.brief());
        return new ImportedBook(book.projectId(), book.inspection(), book.profile(), brief.withDialByModel(dial));
    }
}
