package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import javafx.scene.Node;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.UiTestInjector;

/** The Translation policies card is the same for every target language, read with the bundled language files. */
class BookBriefPoliciesRowsScreenTest extends BookBriefScreenTestBase {

    @Override
    protected Injector createInjector(final Locale locale) {
        return UiTestInjector.builder(locale)
                .projects(projects)
                .prompt(prompt)
                .languages(LanguageRules.bundled())
                .build();
    }

    // IF a target language's file added rows, THEN the brief would differ by language and offer choices nothing reads.
    @ParameterizedTest
    @ValueSource(strings = {"uk", "de"})
    void policies_ukrainianAndGermanTargets_showTheSameRows(final String target) throws TimeoutException {
        openFrankensteinThenShowBrief();
        onFx(() -> briefModel().setTargetLanguage(target));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(rowIds())
                .containsExactlyInAnyOrder(
                        "brief-policy-names",
                        "brief-policy-foreign",
                        "brief-policy-footnotes",
                        "brief-policy-units",
                        "brief-policy-balance");
    }

    private List<String> rowIds() {
        return ThemeTestSupport.onFx(() -> required("brief-policies-card").lookupAll("*").stream()
                .map(Node::getId)
                .filter(id -> id != null && id.matches("brief-policy-[a-z]+"))
                .toList());
    }
}
