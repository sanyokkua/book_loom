package ua.bookloom.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextInputControl;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.project.NameOrigin;
import ua.bookloom.api.project.Project;
import ua.bookloom.ui.control.ProgressDialog;
import ua.bookloom.ui.dialog.ConfirmPrompt;
import ua.bookloom.ui.dialog.ConfirmPrompt.Question;
import ua.bookloom.ui.dialog.ContinueDialog;
import ua.bookloom.ui.dialog.LeaveDialog;
import ua.bookloom.ui.dialog.ModelPickDialog;
import ua.bookloom.ui.dialog.ModelPickProviders;
import ua.bookloom.ui.dialog.RenameDialog;
import ua.bookloom.ui.dialog.TargetLanguageDialog;
import ua.bookloom.ui.dialog.TranslateIntoDialog;
import ua.bookloom.ui.i18n.Messages;
import ua.bookloom.ui.state.BookGroup;
import ua.bookloom.ui.state.ChangeKind;
import ua.bookloom.ui.state.ChangeOperation;
import ua.bookloom.ui.state.ChangeOrigin;
import ua.bookloom.ui.state.ChangeResults;
import ua.bookloom.ui.state.ChangeRow;
import ua.bookloom.ui.state.ChangeSection;
import ua.bookloom.ui.state.EditableTarget;
import ua.bookloom.ui.state.LiveCalls;
import ua.bookloom.ui.state.ProjectNameRules;
import ua.bookloom.ui.state.ProjectRow;
import ua.bookloom.ui.state.ResultsView;

/**
 * The question cards the screens raise on their own — continue, model pick, rename, About and every confirm — in
 * English and Ukrainian from the smallest window to a full-HD one: no label or button is cut, clipped or squeezed, and
 * the card stays inside the window. The confirm questions share one card, so each is checked at the smallest window
 * and only the longest Ukrainian one at every size.
 */
class DialogFitTest extends ShellTestBase {

    private static final Instant OPENED = Instant.parse("2026-10-21T10:00:00Z");
    private static final List<Question> QUESTIONS = List.of(
            Question.STOP_RUN,
            Question.DISCARD_PROJECT,
            Question.QUIT,
            Question.QUIT_UNEXPORTED,
            Question.CANCEL_EXPORT,
            Question.REPLACE_EXISTING,
            Question.REMOVE_PROJECT,
            Question.DELETE_PROVIDER);

    private static final Object[] TITLE_ARGS = {2};
    private static final Object[] TEXT_ARGS = {74, 142, 4};
    private static final Messages UKRAINIAN = new Messages(() -> Locale.forLanguageTag("uk"));

    // The confirm questions share one card layout, so only the one with the most Ukrainian words — title, text and
    // both buttons — runs at every size; the others run at the smallest window only.
    private static final Question LONGEST_UKRAINIAN = QUESTIONS.stream()
            .max(Comparator.comparingInt(DialogFitTest::ukrainianLength))
            .orElseThrow();

    private static int ukrainianLength(final Question question) {
        return UKRAINIAN.get(question.title(), TITLE_ARGS).length()
                + UKRAINIAN.get(question.text(), TEXT_ARGS).length()
                + UKRAINIAN.get(question.yes()).length()
                + UKRAINIAN.get(question.no()).length();
    }

    private static Named<Consumer<DialogFitTest>> opener(final String name, final Consumer<DialogFitTest> open) {
        return Named.of(name, open);
    }

    private static Stream<Named<Consumer<DialogFitTest>>> cardOpeners() {
        return Stream.concat(continueOpeners(), otherOpeners());
    }

    private static Stream<Named<Consumer<DialogFitTest>>> continueOpeners() {
        return Stream.of(
                opener(
                        "continue, not answering",
                        test -> test.injector
                                .getInstance(ContinueDialog.class)
                                .askNotAnswering(
                                        new ModelSelection("ollama", "gemma4:e4b"), () -> {}, () -> {}, () -> {})),
                opener(
                        "continue, different model",
                        test -> test.injector
                                .getInstance(ContinueDialog.class)
                                .askDifferent(
                                        new ModelSelection("ollama", "gemma4:e4b"),
                                        new ModelSelection("ollama", "qwen3:8b"),
                                        () -> {},
                                        () -> {},
                                        () -> {})));
    }

    private static Stream<Named<Consumer<DialogFitTest>>> otherOpeners() {
        return Stream.of(
                opener(
                        "model pick",
                        test -> test.injector
                                .getInstance(ModelPickDialog.class)
                                .ask(
                                        ModelPickProviders.ollama(),
                                        List.of("gemma4:e4b", "qwen3:8b", "llama3.1:8b"),
                                        model -> {},
                                        () -> {})),
                opener(
                        "target language",
                        test -> test.injector
                                .getInstance(TargetLanguageDialog.class)
                                .ask("en", List.of("uk"), tag -> {}, () -> {})),
                opener("rename", DialogFitTest::askRename),
                opener("results with names to give a target", DialogFitTest::showResults),
                opener("about", test -> ((javafx.scene.control.Button) test.required("shell-about")).fire()));
    }

    private static Named<Consumer<DialogFitTest>> confirmOpener(final Question question) {
        return opener(
                "confirm " + question.title() + (question.equals(LONGEST_UKRAINIAN) ? " (longest in Ukrainian)" : ""),
                test -> test.injector
                        .getInstance(ConfirmPrompt.class)
                        .ask(question, List.of(TITLE_ARGS), List.of(TEXT_ARGS), () -> {}));
    }

    // Rows with a field to type a target in, a reason and an untargeted heading: the widest row the card draws.
    private static void showResults(final DialogFitTest test) {
        final ModalHost host = test.injector.getInstance(ModalHost.class);
        final ChangeResults results = new ChangeResults(
                ChangeOperation.NAME_REVIEW,
                false,
                List.of(new ChangeResults.Item(
                        editableRow(0, ChangeKind.ADDED, "Frankenstein", "Франкенштейн", "found twice in chapter one"),
                        done -> done.accept(true))),
                LiveCalls.EMPTY,
                List.of(editableRow(1, ChangeKind.UNTARGETED, "Brightwater", "", null)));
        host.show(
                ProgressDialog.results(
                        new ResultsView(results, () -> {}, host::hide), test.injector.getInstance(Messages.class)),
                false);
    }

    private static ChangeRow editableRow(
            final long id, final ChangeKind kind, final String term, final String target, final @Nullable String why) {
        final String rest = "character · female (suggested)";
        return new ChangeRow(
                id,
                kind,
                term,
                "—",
                target + " · " + rest,
                why,
                ChangeOrigin.MODEL,
                ChangeSection.NAMES,
                new EditableTarget("e" + id, target, rest));
    }

    private static void askRename(final DialogFitTest test) {
        final Project project = ProjectFixtures.project(
                "p-uk",
                ProjectFixtures.BOOK_FILE,
                ProjectFixtures.BOOK_HASH,
                "en",
                "uk",
                NameOrigin.USER,
                "Earth Gravity · my run",
                OPENED);
        test.injector
                .getInstance(RenameDialog.class)
                .ask(
                        ProjectFixtures.row(project, 0, null),
                        new ProjectNameRules(Set.of(), "Earth Gravity · EN → UK", true),
                        null,
                        null,
                        name -> {},
                        () -> {},
                        () -> {});
    }

    static Stream<Arguments> dialogsInEachLanguageAndSize() {
        return FitMatrix.cases(cardOpeners(), FitMatrix.FAST_SIZES);
    }

    static Stream<Arguments> everyQuestionAtTheSmallestWindow() {
        return FitMatrix.cases(
                QUESTIONS.stream().map(DialogFitTest::confirmOpener), FitMatrix.FAST_SIZES.subList(0, 1));
    }

    static Stream<Arguments> longestQuestionAtTheOtherSizes() {
        return FitMatrix.cases(
                confirmOpener(LONGEST_UKRAINIAN), "uk", FitMatrix.FAST_SIZES.subList(1, FitMatrix.FAST_SIZES.size()));
    }

    static Stream<Arguments> dialogsAtTheWidthsBetween() {
        return Stream.concat(
                FitMatrix.cases(cardOpeners(), FitMatrix.SLOW_SIZES),
                FitMatrix.cases(confirmOpener(LONGEST_UKRAINIAN), "uk", FitMatrix.SLOW_SIZES));
    }

    private static final double MOST_UNDER_THE_TITLE = 20;
    private static final Map<String, Double> GAPS = new ConcurrentHashMap<>();

    private static Stream<Named<Consumer<DialogFitTest>>> gapOpeners() {
        return Stream.of(
                        cardOpeners(),
                        Stream.of(
                                confirmOpener(LONGEST_UKRAINIAN),
                                opener("translate into", DialogFitTest::askTranslateInto),
                                opener(
                                        "leave with work running",
                                        test -> test.injector
                                                .getInstance(LeaveDialog.class)
                                                .ask("the names pass", () -> {}, () -> {}))))
                .flatMap(stream -> stream);
    }

    private static void askTranslateInto(final DialogFitTest test) {
        final Project project = ProjectFixtures.project(
                "p-uk",
                ProjectFixtures.BOOK_FILE,
                ProjectFixtures.BOOK_HASH,
                "en",
                "uk",
                NameOrigin.AUTO,
                "Earth Gravity · EN → UK",
                OPENED);
        final ProjectRow row = ProjectFixtures.row(project, 0, null);
        final BookGroup group = new BookGroup(
                ProjectFixtures.BOOK_HASH,
                "Earth Gravity",
                ProjectFixtures.BOOK_FILE,
                project.format(),
                ProjectFixtures.BOOK_SEGMENTS,
                List.of(row));
        test.injector
                .getInstance(TranslateIntoDialog.class)
                .ask(
                        group,
                        new ProjectNameRules(Set.of(), "Earth Gravity · EN → UK", true),
                        (target, name) -> {},
                        () -> {});
    }

    // IF a card kept a hole under its title, or kept a different hole than the others, THEN the first line of every
    // dialog would start at its own height and the eye would hunt for it.
    @ParameterizedTest(name = "{0}")
    @MethodSource("gapOpeners")
    void dialog_everyDialog_firstBodyLineStartsAtTheSameYUnderTheTitle(
            final Consumer<DialogFitTest> open, final org.junit.jupiter.api.TestInfo info) {
        useLocale(Locale.ENGLISH);
        resizeScene(1280, 800);
        onFx(() -> open.accept(this));

        final double gap = ThemeTestSupport.onFx(this::gapUnderTheTitle);

        GAPS.put(info.getDisplayName(), gap);
        assertThat(gap).as("px under the title's bottom, all so far: %s", GAPS).isBetween(0.0, MOST_UNDER_THE_TITLE);
    }

    @AfterAll
    static void allGaps_areOneValue() {
        final double spread = GAPS.values().stream().mapToDouble(d -> d).max().orElse(0)
                - GAPS.values().stream().mapToDouble(d -> d).min().orElse(0);
        // A card with a subtitle ends its header on a smaller line than one with a title only: its text box is 2 px
        // taller.
        assertThat(spread).as("spread of the gaps %s", GAPS).isLessThan(2.5);
    }

    private double gapUnderTheTitle() {
        final Node header = scene.getRoot().lookup(".dialog-h");
        final Node last = ((Parent) header)
                .getChildrenUnmodifiable().stream()
                        .filter(Node::isVisible)
                        .reduce((a, b) -> b)
                        .orElseThrow();
        final Node line = firstLine(scene.getRoot().lookup(".dialog-body"));
        final Node lastText = textOf(last);
        return minY(line) - lastText.localToScene(lastText.getBoundsInLocal()).getMaxY();
    }

    // The topmost text line of the body, whatever order its parent keeps its children in (a tab pane lists its content
    // before its tab strip).
    private static Node firstLine(final Node root) {
        final List<Node> lines = new java.util.ArrayList<>();
        collectLines(root, lines);
        return lines.stream()
                .min(Comparator.comparingDouble(DialogFitTest::minY))
                .orElseThrow();
    }

    private static void collectLines(final Node node, final List<Node> into) {
        if (!node.isVisible()) {
            return;
        }
        if (node instanceof javafx.scene.control.TabPane) {
            into.add(node.lookup(".tab-header-area"));
        }
        if (node instanceof TextInputControl) {
            into.add(node);
        } else if (node instanceof Labeled labeled
                && labeled.getText() != null
                && !labeled.getText().isBlank()) {
            into.add(textOf(node));
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> collectLines(child, into));
        }
    }

    private static Node textOf(final Node labeled) {
        final Node text = labeled.lookup(".text");
        return text == null ? labeled : text;
    }

    private static double minY(final Node node) {
        return node.localToScene(node.getBoundsInLocal()).getMinY();
    }

    // IF a Ukrainian button or sentence were cut, or the card ran past the window, THEN the answer could not be read
    // or given.
    @ParameterizedTest(name = "{0} in {1} at {2}")
    @MethodSource({"dialogsInEachLanguageAndSize", "everyQuestionAtTheSmallestWindow", "longestQuestionAtTheOtherSizes"
    })
    void dialog_inEachLanguageAndSize_cutsNothingAndStaysInsideTheWindow(
            final Consumer<DialogFitTest> open, final String language, final double[] size) {
        assertFits(open, language, size);
    }

    // IF a card's layout switched between the widths the inner loop checks, THEN a button could be cut there.
    @Tag("slow")
    @ParameterizedTest(name = "{0} in {1} at {2}")
    @MethodSource("dialogsAtTheWidthsBetween")
    void dialog_atTheWidthsBetween_cutsNothingAndStaysInsideTheWindow(
            final Consumer<DialogFitTest> open, final String language, final double[] size) {
        assertFits(open, language, size);
    }

    private void assertFits(final Consumer<DialogFitTest> open, final String language, final double[] size) {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(size[0], size[1]);
        onFx(() -> open.accept(this));

        final List<String> halfHidden = ThemeTestSupport.onFx(() -> FitProbe.halfHidden(scene.getRoot()));

        assertThat(scene.getRoot().lookupAll(".dialog-card"))
                .as("the dialog is open")
                .isNotEmpty();
        FitMatrix.assertFits(scene, size);
        assertThat(halfHidden).as("buttons a scroll edge cuts in half").isEmpty();
    }

    // IF a heading's text node had no effect, THEN macOS drew its last bold letter clipped to the measured box (a
    // card heading once lost the edge of its last "m"; a snapshot cannot show it, only the screen does). The
    // paint-nothing effect that cures it must stay on every card heading's text node.
    @ParameterizedTest
    @MethodSource("headingLanguages")
    void heading_ofTheRenameCard_textNodeCarriesTheUnclipEffect(final String language) {
        useLocale(Locale.forLanguageTag(language));
        resizeScene(1024, 700);
        onFx(() -> askRename(this));

        final javafx.scene.effect.Effect effect = ThemeTestSupport.onFx(() -> {
            final javafx.scene.control.Label heading =
                    (javafx.scene.control.Label) scene.getRoot().lookup(".dialog-title");
            return ((javafx.scene.text.Text) heading.lookup(".text")).getEffect();
        });

        assertThat(effect).as("effect on the heading's text node").isInstanceOf(javafx.scene.effect.DropShadow.class);
    }

    static Stream<String> headingLanguages() {
        return Stream.of("en", "uk");
    }
}
