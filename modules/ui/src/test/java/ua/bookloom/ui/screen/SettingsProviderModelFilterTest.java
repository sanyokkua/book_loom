package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * The model-name filter above the provider form's model entry: it narrows the entry's list by the typed name, leaves
 * the chosen model alone, and belongs to the provider it was typed for (design D23, D25).
 */
class SettingsProviderModelFilterTest extends SettingsModelsScreenTestBase {

    private static final String E4B = "gemma4:e4b";
    private static final String BIG = "gemma4:26b";
    private static final String QWEN = "qwen3.5:9b";
    private static final String PLACEHOLDER = "Filter models by name";

    @BeforeEach
    void listThreeModels() {
        catalog.respondFor("ollama", E4B, BIG, QWEN);
        catalog.respondFor("lmstudio");
    }

    @Test
    void providersList_threeModels_hasAFilterFieldWithThePlaceholder() throws TimeoutException {
        openSettingsSettled();
        openFold();

        assertThat(filterFields())
                .as("a text field with the placeholder '%s' on the Providers tab", PLACEHOLDER)
                .isNotEmpty();
    }

    @Test
    void providersList_filterTyped_onlyMatchingModelsRemain() throws TimeoutException {
        openSettingsSettled();
        openFold();
        awaitFx(() -> modelCombo().getItems().size() == 3);
        final Optional<TextField> filter = filterFields().stream()
                .filter(field -> "settings-model-filter".equals(field.getId()))
                .findFirst();
        assertThat(filter)
                .as("a text field with the placeholder '%s' on the Providers tab", PLACEHOLDER)
                .isPresent();

        onFx(() -> filter.orElseThrow().setText("e4b"));

        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(modelCombo().getItems())))
                .containsExactly(E4B);
    }

    @Test
    void providersFilter_typed_leavesTheDraftModelAlone() throws TimeoutException {
        openSettingsSettled();
        openFold();
        awaitFx(() -> modelCombo().getItems().size() == 3);
        final String before =
                ThemeTestSupport.onFx(() -> viewModel().draftModel().get());

        onFx(() -> modelsField("settings-model-filter").setText("qwen"));

        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo(before);
        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(modelCombo().getItems())))
                .containsExactly(QWEN);
    }

    // A filter typed for one server's names means nothing for another's list: it would hide every model there.
    @Test
    void providersFilter_otherProviderEdited_filterClearedAndItsListWhole() throws TimeoutException {
        catalog.respondFor("lmstudio", QWEN);
        openSettingsSettled();
        openFold();
        awaitFx(() -> modelCombo().getItems().size() == 3);
        onFx(() -> modelsField("settings-model-filter").setText("e4b"));

        onFx(() -> viewModel().editProvider("lmstudio"));

        awaitFx(() -> modelCombo().getItems().size() == 1);
        assertThat(ThemeTestSupport.onFx(
                        () -> modelsField("settings-model-filter").getText()))
                .isEmpty();
        assertThat(visible("settings-model-filter-none")).isFalse();
        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(modelCombo().getItems())))
                .containsExactly(QWEN);
    }

    // The sentence answers the list shown, so a list read after the typing that holds a match takes it away.
    @Test
    void providersFilter_matchingListArrivesAfterTyping_noneSentenceHidden() throws TimeoutException {
        openSettingsSettled();
        openFold();
        awaitFx(() -> modelCombo().getItems().size() == 3);
        onFx(() -> modelsField("settings-model-filter").setText("llama"));
        assertThat(visible("settings-model-filter-none")).isTrue();
        catalog.respondFor("ollama", E4B, "llama3:8b");

        onFx(() -> viewModel().refreshModels());

        awaitFx(() -> modelCombo().getItems().size() == 1);
        assertThat(visible("settings-model-filter-none")).isFalse();
    }

    private List<TextField> filterFields() {
        return ThemeTestSupport.onFx(() -> scene.getRoot().lookupAll(".text-field").stream()
                .filter(TextField.class::isInstance)
                .map(TextField.class::cast)
                .filter(field -> PLACEHOLDER.equals(field.getPromptText()))
                .toList());
    }
}
