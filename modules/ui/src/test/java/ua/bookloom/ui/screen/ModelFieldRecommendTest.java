package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ProviderKind;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.UiTestInjector;
import ua.bookloom.ui.state.FixedMemory;

/** The memory-based model line under the Model entry on Settings. */
class ModelFieldRecommendTest extends SettingsScreenTestBase {

    private final FixedMemory memory = new FixedMemory(36);

    @Override
    void customize(final UiTestInjector.Builder builder) {
        builder.memory(memory);
    }

    @Test
    void modelField_36gb_advisesTheLargestAndSuggestsGemma26b() {
        openSettings();

        assertThat(((Label) required("settings-model-recommend")).getText())
                .isEqualTo("This computer has 36 GB. Choose the largest model it can run: a larger model translates"
                        + " better, and which one is best depends on the languages."
                        + " A suggestion that did well for Ukrainian: gemma4:26b (`ollama pull gemma4:26b-a4b`).");
        assertThat(scene.getRoot().lookup("#settings-model-optin")).isNull();
    }

    @Test
    void modelField_line_sitsAfterTheEntryHint() {
        openSettings();

        final var box = required("settings-model-recommend").getParent();
        final var children = box.getChildrenUnmodifiable();
        assertThat(children.indexOf(required("settings-model-recommend")))
                .isGreaterThan(children.indexOf(required("settings-model")));
    }

    @SuppressWarnings("unchecked")
    private ComboBox<ProviderKind> kindCombo() {
        return (ComboBox<ProviderKind>) required("settings-form-kind");
    }

    private boolean recommendShown() {
        return ThemeTestSupport.onFx(() -> {
            final var line = required("settings-model-recommend");
            return line.isVisible() && line.isManaged();
        });
    }

    // IF an LM Studio form showed the line, THEN the person would be told to run a command that is Ollama's.
    @Test
    void modelField_ollamaProvider_showsTheLine() {
        openSettings();

        assertThat(recommendShown()).isTrue();
    }

    @Test
    void modelField_lmStudioProvider_hidesTheLines() {
        openSettings();

        onFx(() -> kindCombo().setValue(ProviderKind.OPENAI_COMPATIBLE));

        assertThat(recommendShown()).isFalse();
    }

    @Test
    void modelField_kindSwitchedBack_showsTheLineAgain() {
        openSettings();
        onFx(() -> kindCombo().setValue(ProviderKind.OPENAI_COMPATIBLE));
        onFx(() -> kindCombo().setValue(ProviderKind.OLLAMA));

        assertThat(recommendShown()).isTrue();
    }
}
