package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Injector;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TitledPane;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import org.junit.jupiter.api.Test;
import org.testfx.util.WaitForAsyncUtils;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.ui.control.SearchableCombo;
import ua.bookloom.ui.state.CurrentProject;
import ua.bookloom.ui.state.ImportViewModel;
import ua.bookloom.ui.state.OpenedBookFixture;
import ua.bookloom.ui.state.SettingsViewModel;

/**
 * The owner's five points of task group 8, walked in the assembled window: one case for each task that delivers a
 * point, so the group is accepted where the owner saw the faults, not only in each control's own tests.
 */
class OwnerPointsAcceptanceTest extends ShellTestBase {

    private final ScriptedProjectService projects = new ScriptedProjectService();

    @Override
    protected Injector createInjector(final Locale locale) {
        return UiTestInjector.builder(locale)
                .projects(projects)
                .languages(LanguageRules.bundled())
                .build();
    }

    private CurrentProject project() {
        return injector.getInstance(CurrentProject.class);
    }

    @SuppressWarnings("unchecked")
    private SearchableCombo<String> box(final String id) {
        return (SearchableCombo<String>) required(id);
    }

    @SuppressWarnings("unchecked")
    private static ListCell<String> row(final SearchableCombo<String> box, final String name) {
        final ListView<?> list = (ListView<?>) ((ComboBoxListViewSkin<?>) box.getSkin()).getPopupContent();
        return list.lookupAll(".list-cell").stream()
                .map(node -> (ListCell<String>) node)
                .filter(cell -> !cell.isEmpty() && name.equals(cell.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row named " + name + " in the open list"));
    }

    // Point 1 (task 8.1): the owner's path — the source box shows "Find out from the text", a click, "eng" typed and
    // the row "English" clicked — leaves the brief's source language English, not the shown name with "eng" inside.
    @Test
    void sourceBox_autoThenTypedEngThenRowClicked_isEnglish() {
        onFx(() -> OpenedBookFixture.open(project(), null, "uk"));
        onFx(() -> navigator.navigate(ViewNames.BOOK_BRIEF));
        final SearchableCombo<String> source = box("brief-source");
        assertThat(source.getEditor().getText()).isEqualTo("Find out from the text");

        clickOn(source.getEditor());
        write("eng");
        clickOn(row(source, "English"));

        final BookBrief brief = Objects.requireNonNull(project().brief().get());
        assertThat(brief.sourceLanguage()).isEqualTo("en");
    }

    // Point 2 (task 8.3): a book is opened by the real import path and Import is shown; the "About this book" fold is
    // open, so the person sees at once that the right book was read.
    @Test
    void aboutFold_bookOpened_isOpen() throws TimeoutException {
        importOnImport();

        assertThat(ThemeTestSupport.onFx(() -> ((TitledPane) required("import-about")).isExpanded()))
                .isTrue();
    }

    // Point 3 (task 8.4): a book whose brief has no target language is opened on Import, with a model chosen; no
    // "Cannot start yet" stands there, because nothing on Import can be done about it — Translate automatically asks.
    @Test
    void banner_bookWithoutTargetOnImport_showsNoCannotStart() throws TimeoutException {
        onFx(() -> injector.getInstance(SettingsViewModel.class).model().set("gemma3:12b"));
        importOnImport();

        assertThat(Objects.requireNonNull(project().brief().get()).targetLanguage())
                .isNull();
        assertThat(isVisibleInScene("translating-banner")).isFalse();
    }

    // Point 4 (task 8.5): a Ukrainian target, whose language file once added an apostrophe row, gets the same "How to
    // translate" rows as every other target.
    @Test
    void brief_ukrainianTarget_hasNoApostropheRow() {
        onFx(() -> OpenedBookFixture.open(project(), null, "uk"));
        onFx(() -> navigator.navigate(ViewNames.BOOK_BRIEF));

        assertThat(scene.getRoot().lookup("#brief-policy-apostrophe-label")).isNull();
        assertThat(scene.getRoot().lookup("#brief-policy-apostrophe")).isNull();
    }

    // Point 5 (task 8.10): the Models tab edits the settings of the model chosen on Providers; it names that model in
    // its title and offers no second chooser.
    @Test
    void modelsTab_modelChosen_showsTitleAndNoChooser() throws TimeoutException {
        final SettingsViewModel settings = injector.getInstance(SettingsViewModel.class);
        onFx(() -> navigator.navigate(ViewNames.SETTINGS));
        WaitForAsyncUtils.waitFor(
                10,
                TimeUnit.SECONDS,
                () -> ThemeTestSupport.onFx(() -> !settings.providers().isEmpty()));
        onFx(() -> settings.adopt(new ModelSelection("ollama", "gemma4:26b")));

        clickOn("#settings-tab-models");
        WaitForAsyncUtils.waitFor(
                10, TimeUnit.SECONDS, () -> ThemeTestSupport.onFx(() -> isVisibleInScene("models-title")));

        assertThat(ThemeTestSupport.onFx(((Labeled) required("models-title"))::getText))
                .isEqualTo("gemma4:26b · Ollama");
        assertThat(scene.getRoot().lookup("#models-model")).isNull();
    }

    // Opens the fixture book by the real import path with Import shown, and waits until it is published.
    private void importOnImport() throws TimeoutException {
        final Path source = Path.of("Frankenstein.epub");
        projects.on(source, Result.ok(BookFixtures.frankensteinImport()));
        onFx(() -> navigator.navigate(ViewNames.IMPORT));
        final ImportViewModel viewModel = injector.getInstance(ImportViewModel.class);
        onFx(() -> viewModel.open(source));
        WaitForAsyncUtils.waitFor(
                10,
                TimeUnit.SECONDS,
                () -> ThemeTestSupport.onFx(() -> !viewModel.opening().get()));
        WaitForAsyncUtils.waitForFxEvents();
    }
}
