package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javafx.scene.control.Button;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import ua.bookloom.api.project.NameOrigin;
import ua.bookloom.api.project.Project;
import ua.bookloom.ui.ConformanceCases.Overlay;
import ua.bookloom.ui.control.ProgressDialog;
import ua.bookloom.ui.dialog.LeaveDialog;
import ua.bookloom.ui.dialog.ModelPickDialog;
import ua.bookloom.ui.dialog.ModelPickProviders;
import ua.bookloom.ui.dialog.RenameDialog;
import ua.bookloom.ui.dialog.TargetLanguageDialog;
import ua.bookloom.ui.dialog.TranslateIntoDialog;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.Activity;
import ua.bookloom.ui.state.ActivityKind;
import ua.bookloom.ui.state.BookGroup;
import ua.bookloom.ui.state.LedgerFigures;
import ua.bookloom.ui.state.LiveCalls;
import ua.bookloom.ui.state.ProgressDialogModel;
import ua.bookloom.ui.state.ProjectNameRules;
import ua.bookloom.ui.state.ProjectRow;
import ua.bookloom.ui.state.StepLog;

/**
 * The one footer rule over every dialog the fixtures can open: at most one filled main button and it stands
 * rightmost; the button that leaves without acting is the outlined secondary one, never borderless and never red.
 * The progress dialogs, whose Cancel changes look with the work, are {@link DialogFooterProgressRuleTest}'s.
 */
class DialogFooterRuleTest extends ConformanceTestBase {

    private static final Instant AT = Instant.parse("2026-10-21T10:00:00Z");
    private static final String NAME = "Earth Gravity · EN → UK";

    // The provider test's Close is its one filled button by the owner's choice, and the results card ends on Done:
    // neither has a button that leaves without acting.
    private static final Set<Overlay> NO_LEAVE_BUTTON = Set.of(Overlay.TEST_DIALOG, Overlay.RESULTS);

    /** Opens one dialog over the shell. */
    @FunctionalInterface
    interface Opener {
        void open(DialogFooterRuleTest test) throws TimeoutException;
    }

    static Stream<Named<Opener>> dialogs() {
        return Stream.concat(conformanceDialogs(screen -> true), ownDialogs());
    }

    static Stream<Named<Opener>> dialogsWithALeaveButton() {
        return Stream.concat(conformanceDialogs(screen -> !NO_LEAVE_BUTTON.contains(screen.overlay())), ownDialogs());
    }

    private static Stream<Named<Opener>> conformanceDialogs(final Predicate<ConformanceCases.Screen> which) {
        return ConformanceCases.SCREENS.stream()
                .filter(screen -> screen.overlay() != Overlay.NONE)
                .filter(which)
                .map(screen -> Named.of(screen.name(), test -> test.show(screen)));
    }

    private static Stream<Named<Opener>> ownDialogs() {
        return Stream.concat(formDialogs(), leaveQuestions());
    }

    private static Stream<Named<Opener>> formDialogs() {
        return Stream.of(
                Named.of("rename", DialogFooterRuleTest::rename),
                Named.of("translate into", DialogFooterRuleTest::translateInto),
                Named.of(
                        "target language",
                        test -> test.onFx(() -> test.injector
                                .getInstance(TargetLanguageDialog.class)
                                .ask("en", List.of(), tag -> {}, () -> {}))),
                Named.of(
                        "model pick",
                        test -> test.onFx(() -> test.injector
                                .getInstance(ModelPickDialog.class)
                                .ask(
                                        ModelPickProviders.ollama(),
                                        List.of("gemma4:e4b", "qwen3:8b"),
                                        model -> {},
                                        () -> {}))),
                Named.of("model calls", DialogFooterRuleTest::calls));
    }

    private static Stream<Named<Opener>> leaveQuestions() {
        return Stream.of(
                Named.of(
                        "leave with work running",
                        test -> test.onFx(() -> test.leave().ask("the names pass", () -> {}, () -> {}))),
                Named.of(
                        "close the running test",
                        test -> test.onFx(() -> test.leave().askCloseTest("Test inference", () -> {}, () -> {}))),
                Named.of(
                        "leave shown model work",
                        test -> test.onFx(() -> test.leave().askModelWork("the names pass", () -> {}))),
                Named.of(
                        "leave unsaved changes",
                        test -> test.onFx(() -> test.leave().askUnsaved(() -> {}, () -> {}))));
    }

    // IF the main button stood left of Cancel, or two buttons were filled, THEN the hand would look for the confirming
    // answer in a different place on each dialog.
    @ParameterizedTest(name = "{0}")
    @MethodSource("dialogs")
    void footer_everyDialog_hasAtMostOnePrimaryAndItIsRightmost(final Opener opener) throws TimeoutException {
        opener.open(this);

        final List<Button> footer = ThemeTestSupport.onFx(() -> FooterRule.footer(scene.getRoot()));

        assertThat(footer).isNotEmpty();
        assertThat(footer.stream().filter(FooterRule::isPrimary).toList())
                .as("the filled buttons, which must be at most the rightmost one")
                .isSubsetOf(List.of(footer.getLast()));
    }

    // IF Cancel were borderless on one dialog and red on another, THEN leaving would look like nothing, or like
    // deleting something.
    @ParameterizedTest(name = "{0}")
    @MethodSource("dialogsWithALeaveButton")
    void footer_leaveWithoutActing_isSecondary(final Opener opener) throws TimeoutException {
        opener.open(this);

        final List<Button> leaving =
                ThemeTestSupport.onFx(() -> FooterRule.leaving(FooterRule.footer(scene.getRoot())));

        assertThat(leaving).isNotEmpty();
        assertThat(leaving).extracting(FooterRule::look).containsOnly(FooterRule.SECONDARY);
    }

    private LeaveDialog leave() {
        return injector.getInstance(LeaveDialog.class);
    }

    private void rename() {
        onFx(() -> injector.getInstance(RenameDialog.class)
                .ask(row(), rules(), null, null, text -> {}, () -> {}, () -> {}));
    }

    private void translateInto() {
        final ProjectRow row = row();
        final BookGroup group = new BookGroup(
                ProjectFixtures.BOOK_HASH,
                "Earth Gravity",
                ProjectFixtures.BOOK_FILE,
                row.summary().project().format(),
                ProjectFixtures.BOOK_SEGMENTS,
                List.of(row));
        onFx(() -> injector.getInstance(TranslateIntoDialog.class).ask(group, rules(), (target, name) -> {}, () -> {}));
    }

    private void calls() {
        final Activity activity = new Activity(
                1,
                ActivityKind.TRANSLATION,
                0,
                false,
                MessageKey.ACTIVITY_TRANSLATION,
                AT,
                new Activity.Progress(null, null, List.of(), null, LiveCalls.EMPTY, StepLog.EMPTY),
                false,
                false);
        final ProgressDialogModel model =
                new ProgressDialogModel(activity, new LedgerFigures(), ProgressDialogModel.Mode.SIMPLE, () -> AT);
        final ModalHost host = injector.getInstance(ModalHost.class);
        onFx(() -> host.show(ProgressDialog.calls(model, injector.getInstance(Messages.class), host::hide), false));
    }

    private static ProjectRow row() {
        return ProjectFixtures.row(
                ProjectFixtures.project(
                        "p-uk",
                        ProjectFixtures.BOOK_FILE,
                        ProjectFixtures.BOOK_HASH,
                        "en",
                        "uk",
                        NameOrigin.AUTO,
                        NAME,
                        AT),
                0,
                null);
    }

    private static ProjectNameRules rules() {
        return new ProjectNameRules(Set.of(Project.keyOf("Земне тяжіння")), NAME, true);
    }
}
