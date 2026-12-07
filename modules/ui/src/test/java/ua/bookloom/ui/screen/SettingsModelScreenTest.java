package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.ui.ThemeTestSupport;

/**
 * The settings screen's model control: the editable combo, the listing notes and the refusal line, read from the real
 * scene.
 */
class SettingsModelScreenTest extends SettingsScreenTestBase {

    // IF the model control were missing, read-only, or disabled, THEN a person could not type a model the server does
    // not list, and the check could never be enabled.
    @Test
    void modelControl_settingsScreen_isAnEditableComboThatIsNeverDisabled() {
        openSettings();

        assertThat(required("settings-model")).isInstanceOf(ComboBox.class);
        assertThat(modelCombo().isEditable()).isTrue();
        assertThat(modelCombo().isDisable()).isFalse();
    }

    // IF the screen did not ask for the list when shown, THEN the combo would stay empty until something else
    // refreshed it; and IF it asked about another provider, THEN it would list another server's models.
    @Test
    void modelControl_screenShown_asksTheCatalogueOnceForTheSelectedProvider() {
        openSettings();
        catalog.awaitEntered();
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(catalog.providerIds()).containsExactly("ollama");
    }

    // IF the offered models did not reach the control, THEN a listed model could not be picked.
    @Test
    void modelControl_catalogueListsModels_offersThemInOrder() throws TimeoutException {
        catalog.respondWith("gemma3:12b", "qwen3:8b");

        openSettings();
        awaitFx(() -> modelCombo().getItems().size() == 2);

        assertThat(modelCombo().getItems()).containsExactly("gemma3:12b", "qwen3:8b");
    }

    // IF choosing a listed model in the control did not reach the view model, THEN the pick would change nothing.
    @Test
    void modelControl_listedModelPicked_becomesTheChosenModelAndEnablesTheCheck() throws TimeoutException {
        catalog.respondWith("gemma3:12b", "qwen3:8b");
        openSettings();
        awaitFx(() -> modelCombo().getItems().size() == 2);

        onFx(() -> modelCombo().getSelectionModel().select("qwen3:8b"));

        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("qwen3:8b");
        assertThat(((Button) required("settings-test-inference")).isDisable()).isFalse();
    }

    // IF picking a name in the open list changed the list's items while the list was still selecting it, THEN the
    // list would fail on its own stale selection change (an IndexOutOfBoundsException on the FX thread) on a click.
    @Test
    void modelControl_nameClickedInOpenList_choosesItWithNoFailureOnTheFxThread() throws TimeoutException {
        catalog.respondWith("gemma3:12b", "qwen3:8b", "qwen3:14b");
        openSettings();
        awaitFx(() -> modelCombo().getItems().size() == 3);
        openFold();
        final List<Throwable> failures = new CopyOnWriteArrayList<>();
        onFx(() -> {
            Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> failures.add(error));
            modelCombo().show();
        });

        onFx(() -> popupList().getSelectionModel().clearAndSelect(1));
        onFx(() -> Thread.currentThread().setUncaughtExceptionHandler(null));

        assertThat(failures).isEmpty();
        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("qwen3:8b");
    }

    // IF typing did not narrow the list, THEN a catalogue of hundreds of models could not be searched: "free" must
    // leave only the names that contain it, anywhere in the name, and clearing the text must bring them all back.
    @Test
    void modelControl_textTyped_narrowsTheOfferedListToNamesContainingIt() throws TimeoutException {
        catalog.respondWith("vendor/alpha:free", "vendor/beta", "free-tier/gamma", "vendor/delta");
        openSettings();
        awaitFx(() -> modelCombo().getItems().size() == 4);

        typeIntoModelEntry("free");

        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(modelCombo().getItems())))
                .containsExactly("vendor/alpha:free", "free-tier/gamma");
        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("free");

        onFx(() -> modelCombo().getEditor().clear());

        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(modelCombo().getItems())))
                .hasSize(4);
    }

    // IF typing did not set the model as it happens, THEN the check would stay disabled: a disabled button never
    // takes the click that would move focus and commit the entry.
    @Test
    void modelControl_textTyped_setsTheModelAndEnablesTheCheck() throws TimeoutException {
        openSettingsSettled();
        assertThat(((Button) required("settings-test-inference")).isDisable()).isTrue();

        typeIntoModelEntry("mistral-small:24b");

        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("mistral-small:24b");
        assertThat(((Button) required("settings-test-inference")).isDisable()).isFalse();
    }

    // IF the control did not follow the view model, THEN a model chosen elsewhere would not show in the entry.
    @Test
    void modelControl_modelChosenInViewModel_showsInTheEntry() throws TimeoutException {
        openSettingsSettled();

        onFx(() -> viewModel().setModelText("gemma3:12b"));

        assertThat(modelCombo().getEditor().getText()).isEqualTo("gemma3:12b");
    }

    // IF a provider change left the typed text in the entry, THEN the screen would show a model the view model has
    // discarded, and the check would be aimed at nothing.
    @Test
    void modelControl_providerChanged_emptiesTheEntry() throws TimeoutException {
        openSettingsSettled();
        typeIntoModelEntry("gemma3:12b");

        onFx(() -> viewModel().editProvider("lmstudio"));

        assertThat(modelCombo().getEditor().getText()).isEmpty();
        assertThat(((Button) required("settings-test-inference")).isDisable()).isTrue();
    }

    // IF the listing note showed or took room when nothing was being listed, THEN it would claim work that is not
    // happening; and IF it stayed after the answer, it would never go away.
    @Test
    void listingLabel_whileListing_visibleAndManaged_thenHidden() throws TimeoutException {
        openSettings();
        awaitFx(() -> !listingLabel().isVisible());
        assertThat(listingLabel().isManaged()).isFalse();
        catalog.hold();

        onFx(() -> viewModel().refreshModels());
        catalog.awaitCalls(2);
        awaitFx(() -> listingLabel().isVisible());

        assertThat(listingLabel().isManaged()).isTrue();
        assertThat(listingLabel().getText()).isNotBlank();

        catalog.release();
        awaitFx(() -> !listingLabel().isVisible());

        assertThat(listingLabel().isManaged()).isFalse();
    }

    // IF an unreadable listing were not said in place, THEN an empty combo would read as the whole truth; and IF the
    // note took room while hidden, it would leave a gap.
    @Test
    void noListLabel_listingFailed_visibleAndManagedAndEntryStaysUsable() throws TimeoutException {
        catalog.respondWith(AppError.of(ErrorCode.discoveryFailed, "Discovery failed", "The list is unreadable."));

        openSettings();
        awaitFx(() -> noListLabel().isVisible());

        assertThat(noListLabel().isManaged()).isTrue();
        assertThat(noListLabel().getText()).isNotBlank();
        assertThat(modelCombo().isDisable()).isFalse();
    }

    // IF a server that lists nothing gave no note, THEN an empty choice would be presented as the whole truth.
    @Test
    void noListLabel_emptyListing_visible() throws TimeoutException {
        openSettings();

        awaitFx(() -> noListLabel().isVisible());

        assertThat(noListLabel().isManaged()).isTrue();
    }

    // IF the note stayed when models arrived, THEN the screen would say no list was obtained beside a populated one.
    @Test
    void noListLabel_modelsListed_hiddenAndNotManaged() throws TimeoutException {
        catalog.respondWith("gemma3:12b");

        openSettings();
        awaitFx(() -> modelCombo().getItems().size() == 1);

        assertThat(noListLabel().isVisible()).isFalse();
        assertThat(noListLabel().isManaged()).isFalse();
    }

    // IF a list arriving replaced or blanked what a person had typed but not yet committed, THEN their entry would be
    // lost the moment the server answered.
    @Test
    void modelControl_typedNotCommitted_thenListArrives_keepsTextAndModel() throws TimeoutException {
        catalog.respondWith("gemma3:12b", "qwen3:8b");
        catalog.hold();
        openSettings();
        catalog.awaitEntered();
        typeIntoModelEntry("mistral-small:24b");

        catalog.release();
        awaitFx(() -> viewModel().modelListing().offered().size() == 2);

        assertThat(modelCombo().getEditor().getText()).isEqualTo("mistral-small:24b");
        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("mistral-small:24b");
        assertThat(((Button) required("settings-test-inference")).isDisable()).isFalse();
    }

    // IF a list that does not contain a committed identifier replaced it in the entry, THEN a person who named a model
    // the server does not list would lose it as soon as the listing answered.
    @Test
    void modelControl_committedThenListWithoutThatIdArrives_keepsTheText() throws TimeoutException {
        catalog.respondWith("gemma3:12b", "qwen3:8b");
        catalog.hold();
        openSettings();
        catalog.awaitEntered();
        typeIntoModelEntry("mistral-small:24b");
        commitModelEntry();

        catalog.release();
        awaitFx(() -> viewModel().modelListing().offered().size() == 2);

        assertThat(modelCombo().getEditor().getText()).isEqualTo("mistral-small:24b");
        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("mistral-small:24b");
    }

    private static final List<String> SEVEN =
            List.of("gemma4:e4b", "gemma4:12b", "gemma4:26b", "qwen3:8b", "qwen3.5:9b", "gpt-oss:20b", "llama3.1:8b");

    /** Lists the seven models, chooses {@code model} as a saved choice would show it, and opens the fold. */
    private void chosen(final String model) throws TimeoutException {
        catalog.respondWith(SEVEN.toArray(String[]::new));
        openSettings();
        awaitFx(() -> viewModel().modelListing().offered().size() == SEVEN.size());
        onFx(() -> viewModel().setModelText(model));
        openFold();
        WaitForAsyncUtils.waitForFxEvents();
    }

    // IF the open list kept only the names containing the chosen model's id, THEN the card would say seven models while
    // the list offered one, and no other model could be picked without first clearing the entry (audit S-09).
    @Test
    void modelControl_sevenListedAndOneChosen_openListHoldsAllSeven() throws TimeoutException {
        chosen("gemma4:26b");
        interact(() -> modelCombo().getEditor().requestFocus());

        type(KeyCode.DOWN);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> modelCombo().isShowing())).isTrue();
        assertThat(ThemeTestSupport.onFx(() -> List.copyOf(popupList().getItems())))
                .containsExactlyElementsOf(SEVEN);
    }

    // IF a row clicked in the list narrowed by typing did not become the model, THEN the search would find a model the
    // person could not choose.
    @Test
    void modelControl_typedE4bThenRowClicked_choosesThatModel() throws TimeoutException {
        chosen("");
        typeIntoModelEntry("e4b");
        awaitFx(() -> modelCombo().isShowing());

        clickOn(row("gemma4:e4b"));
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("gemma4:e4b");
        assertThat(modelCombo().getEditor().getText()).isEqualTo("gemma4:e4b");
    }

    // IF the list opened with nothing marked, THEN a person could not see which of the seven is the model in use.
    @Test
    void modelControl_downOnClosedBox_marksTheChosenModel() throws TimeoutException {
        chosen("gemma4:26b");
        interact(() -> modelCombo().getEditor().requestFocus());

        type(KeyCode.DOWN);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> modelCombo().isShowing())).isTrue();
        assertThat(ThemeTestSupport.onFx(() -> popupList().getSelectionModel().getSelectedItem()))
                .isEqualTo("gemma4:26b");
    }

    // IF a name the server does not list were dropped when focus left the entry, THEN a model pulled later, or one the
    // server hides, could never be named.
    @Test
    void modelControl_unlistedIdTypedAndFocusLeft_isTheDraftModel() throws TimeoutException {
        chosen("");
        typeIntoModelEntry("mistral-small:24b");

        type(KeyCode.TAB);
        WaitForAsyncUtils.waitForFxEvents();

        assertThat(ThemeTestSupport.onFx(() -> modelCombo().getEditor().isFocused()))
                .isFalse();

        assertThat(ThemeTestSupport.onFx(() -> viewModel().draftModel().get())).isEqualTo("mistral-small:24b");
        assertThat(modelCombo().getEditor().getText()).isEqualTo("mistral-small:24b");
    }

    /** The shown row of the open list that holds {@code model}. */
    private ListCell<?> row(final String model) {
        return ThemeTestSupport.onFx(() -> popupList().lookupAll(".list-cell").stream()
                .map(ListCell.class::cast)
                .filter(cell -> !cell.isEmpty() && model.equals(cell.getItem()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row holding " + model + " in the open list")));
    }

    @SuppressWarnings("unchecked")
    private ListView<String> popupList() {
        return (ListView<String>) ((ComboBoxListViewSkin<String>) modelCombo().getSkin()).getPopupContent();
    }

    // IF a refusal a person can fix were not said beside the control, THEN they would get no reason for an empty list;
    // and IF it showed when there was none, THEN it would be an empty line.
    @Test
    void refusalLabel_validationRefusal_showsTheMessageInPlace() throws TimeoutException {
        openSettingsSettled();
        assertThat(refusalLabel().isVisible()).isFalse();
        assertThat(refusalLabel().isManaged()).isFalse();
        catalog.respondWith(AppError.of(ErrorCode.validation, "Unknown provider", "No such provider is registered."));

        onFx(() -> viewModel().refreshModels());
        awaitFx(() -> refusalLabel().isVisible());

        assertThat(refusalLabel().isManaged()).isTrue();
        assertThat(refusalLabel().getText()).isEqualTo("No such provider is registered.");
    }
}
