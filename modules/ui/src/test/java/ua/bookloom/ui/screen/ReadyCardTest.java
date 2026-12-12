package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.project.NameOrigin;

/** The Translating ready card before Start holds only the rows the run reads. */
class ReadyCardTest extends BriefRunScreenTestBase {

    // IF the ready card kept a row for a setting the run no longer has, THEN Start would show a choice that does
    // nothing.
    @Test
    void readyCard_shown_hasNoSummariesRow() throws Exception {
        projects.willList(List.of(stored("uk", NameOrigin.AUTO, AUTOMATIC_NAME)));
        readyToStart();
        showTranslating();

        assertThat(isShown("translating-ready-card")).isTrue();
        assertThat(optional("translating-ready-row-summaries")).isNull();
    }
}
