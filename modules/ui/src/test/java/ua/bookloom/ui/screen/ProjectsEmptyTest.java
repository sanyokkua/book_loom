package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import java.util.Locale;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.UiTestInjector;
import ua.bookloom.ui.state.FixedMemory;

/** The tagline and the memory-based model line of the first-launch Projects card. */
class ProjectsEmptyTest extends ProjectsScreenTestBase {

    private static final String LINE = "projects-empty-recommend";
    private final FixedMemory memory = new FixedMemory(16);

    @Override
    protected Injector createInjector(final Locale locale) {
        return UiTestInjector.builder(locale)
                .projects(projects)
                .projectActions(actions)
                .revealer(revealer)
                .engine(engine)
                .memory(memory)
                .gated()
                .build();
    }

    private String line() {
        return ((Label) node(LINE)).getText();
    }

    @Test
    void tagline_saysPrivateWithLocalModel() throws Exception {
        showEmptyListing();

        assertThat(textOf("projects-empty-card"))
                .contains("Translate a book. Private when you use a local AI model.")
                .doesNotContain("own computer")
                .doesNotContain("always");
    }

    private static final String CHOOSE = "This computer has %d GB. Choose the largest model it can run: a larger model"
            + " translates better, and which one is best depends on the languages. ";

    @Test
    void recommendation_sixteenGb_namesE4bAndSaysWhat26bNeeds() throws Exception {
        memory.gigabytes(16);
        showEmptyListing();

        assertThat(line())
                .isEqualTo(CHOOSE.formatted(16)
                        + "A suggestion that fits: gemma4:e4b (`ollama pull gemma4:e4b`)."
                        + " gemma4:26b did well for Ukrainian and needs 24 GB.");
    }

    @Test
    void recommendation_thirtyTwoGb_advisesTheLargestModelAndNamesGemma26bAsASuggestion() throws Exception {
        memory.gigabytes(32);
        showEmptyListing();

        assertThat(line())
                .isEqualTo(CHOOSE.formatted(32)
                        + "A suggestion that did well for Ukrainian: gemma4:26b (`ollama pull gemma4:26b-a4b`).")
                .doesNotContain("31b")
                .doesNotContain("is recommended");
        assertThat(isPresent("projects-empty-optin")).isFalse();
    }

    @Test
    void recommendation_fortyEightGb_offersNoSecondLine() throws Exception {
        memory.gigabytes(48);
        showEmptyListing();

        assertThat(line()).contains("gemma4:26b (`ollama pull gemma4:26b-a4b`)").doesNotContain("31b");
        assertThat(isPresent("projects-empty-optin")).isFalse();
    }

    @Test
    void projectList_hidesLine() throws Exception {
        memory.gigabytes(16);
        showListing(ukrainianRunning());

        assertThat(isPresent(LINE)).isFalse();
    }

    @Test
    void recommend_startsNoProcess() throws Exception {
        showEmptyListing();

        assertThat(node(LINE)).isInstanceOf(Label.class);
        assertThat(textOf(LINE)).contains("`ollama pull gemma4:e4b`");
        assertThat(engine.requests()).isEmpty();
    }
}
