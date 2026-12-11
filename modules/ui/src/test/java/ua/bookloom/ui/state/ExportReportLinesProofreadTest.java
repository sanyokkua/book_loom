package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.pipeline.ProofreadSummary;
import ua.bookloom.ui.UiTestInjector;
import ua.bookloom.ui.i18n.Messages;

/** The proofread summary line states both counts in both bundles, with Ukrainian plural forms. */
class ExportReportLinesProofreadTest {

    private final Messages english = UiTestInjector.create(Locale.ENGLISH).getInstance(Messages.class);
    private final Messages ukrainian =
            UiTestInjector.create(Locale.forLanguageTag("uk")).getInstance(Messages.class);

    // The desk shows "To review (5)" and the Finished screen "5 to review, 21 worth a second look"; the export line
    // splits its waiting count the same way, so the numbers can be compared on screen.
    @Test
    void proofreadLine_waitingSplit_namesToReviewAndWorthASecondLook() {
        assertThat(ExportReportLines.proofreadLine(english, new ProofreadSummary(38, 18, List.of(), 0, 0, 5)))
                .isEqualTo("Proofread: 38 segments re-read, 5 to review, 13 worth a second look");
    }

    @Test
    void proofreadLine_onlyOneGroupWaiting_omitsTheEmptyOne() {
        assertThat(ExportReportLines.proofreadLine(english, new ProofreadSummary(12, 3, List.of(), 0, 0, 3)))
                .isEqualTo("Proofread: 12 segments re-read, 3 to review");
        assertThat(ExportReportLines.proofreadLine(english, new ProofreadSummary(12, 3)))
                .isEqualTo("Proofread: 12 segments re-read, 3 worth a second look");
    }

    @Test
    void proofreadLine_oneReReadNothingWaiting_usesSingularAndSaysNothingWaits() {
        assertThat(ExportReportLines.proofreadLine(english, new ProofreadSummary(1, 0)))
                .isEqualTo("Proofread: 1 segment re-read, nothing waiting for you");
    }

    @ParameterizedTest(name = "{0} re-read in Ukrainian")
    @CsvSource({
        "1, перечитано 1 сегмент",
        "2, перечитано 2 сегменти",
        "5, перечитано 5 сегментів",
        "21, перечитано 21 сегмент",
    })
    void proofreadLine_ukrainianCounts_useTheirPluralForm(final int reRead, final String start) {
        assertThat(ExportReportLines.proofreadLine(ukrainian, new ProofreadSummary(reRead, 18, List.of(), 0, 0, 5)))
                .isEqualTo("Вичитка: " + start + ", на перевірку: 5, варто переглянути ще раз: 13");
    }

    @Test
    void proofreadLine_ukrainianNothingWaiting_saysSo() {
        assertThat(ExportReportLines.proofreadLine(ukrainian, new ProofreadSummary(2, 0)))
                .isEqualTo("Вичитка: перечитано 2 сегменти, нічого не чекає на вас");
    }
}
