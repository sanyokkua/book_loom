package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.SegmentView;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.Severity;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/** What the editor shows for the selected segment, when it is dirty, and what Accept is offered on. */
class ReviewViewModelEditorTest extends ReviewViewModelTestBase {

    private static final String DISPLAY_MACHINE = "Він відчинив ⟦0⟧старі⟦1⟧ двері.";

    private String editor() {
        return onFx(() -> review.editorText().get());
    }

    // IF the editor hid the tokens, THEN a person could not see where the bold and links sit.
    @Test
    void select_segmentWithMachineTarget_showsItWithItsTokens() {
        buildReview();

        select("ch05.xhtml:11");

        assertThat(editor()).isEqualTo(DISPLAY_MACHINE);
        assertThat(desk.calls()).contains("segment(" + projectId + ", ch05.xhtml:11)");
    }

    // IF a flagged segment with no target opened an empty editor, THEN saving would write nothing over the source.
    @Test
    void select_flaggedWithoutAnyTarget_showsTheMaskedSource() {
        buildReview();
        desk.willAnswerSegment(withEditor(lowScore(), null, null));

        select("ch05.xhtml:11");

        assertThat(editor()).isEqualTo("He opened the ⟦0⟧old⟦1⟧ door.");
    }

    // IF a segment that kept no translation could be accepted, THEN its source would be counted as reviewed by the
    // person; Accept is not offered, says why, and never reaches the desk.
    @Test
    void accept_noTranslationKept_isNotOfferedAndSaysWhy() {
        buildReview();
        desk.willAnswerSegment(withEditor(lowScore(), null, null));
        select("ch05.xhtml:11");

        press(review::accept);

        assertThat(onFx(() -> review.acceptAvailable().get())).isFalse();
        assertThat(onFx(() -> review.acceptNote().get())).isEqualTo(MessageKey.REVIEW_ACCEPT_NEEDS_TARGET);
        assertThat(desk.calls()).noneMatch(call -> call.startsWith("accept("));
        assertThat(onFx(() -> review.selected().get().status())).isEqualTo(SegmentStatus.FLAGGED);
    }

    // IF the source itself could be saved as the person's edit, THEN an untranslated segment would read as reviewed;
    // typing it back to the source leaves nothing to save.
    @Test
    void saveEdit_noTranslationKeptAndTextIsTheSource_isNotOffered() {
        buildReview();
        desk.willAnswerSegment(withEditor(lowScore(), null, null));
        select("ch05.xhtml:11");

        onFx(() -> {
            review.editorText().set("Моє");
            review.editorText().set("He opened the ⟦0⟧old⟦1⟧ door.");
            return null;
        });

        assertThat(onFx(() -> review.editor().savable().get())).isFalse();
    }

    // IF an edited (REVISED) segment could be accepted, THEN the edit would be marked accepted unseen.
    @Test
    void select_revisedWithUserTarget_showsTheEditAndOffersNoAccept() {
        buildReview();
        final SegmentView revised = new SegmentView(
                "ch05.xhtml:11",
                "ch5 · p12",
                lowScore().kind(),
                SegmentStatus.REVISED,
                MASKED_SOURCE,
                "He opened the old door.",
                MASKED_MACHINE,
                "Він рвучко відчинив старі двері.",
                "Він рвучко відчинив ⟦g0⟧старі⟦g1⟧ двері.",
                List.of(),
                null,
                lowScore().path(),
                true,
                null,
                null);
        desk.willAnswerSegment(revised);

        select("ch05.xhtml:11");

        assertThat(editor()).isEqualTo("Він рвучко відчинив ⟦0⟧старі⟦1⟧ двері.");
        assertThat(onFx(() -> review.acceptAvailable().get())).isFalse();
    }

    @Test
    void select_flaggedSegmentAtRest_offersAccept() {
        buildReview();

        select("ch05.xhtml:11");

        assertThat(onFx(() -> review.acceptAvailable().get())).isTrue();
        assertThat(onFx(() -> review.editor().dirty().get())).isFalse();
    }

    // IF typing left Accept on, THEN the unsaved edit would be silently dropped by accepting the machine text.
    @Test
    void editorText_typed_setsDirtyAndDisablesAccept() {
        buildReview();
        select("ch05.xhtml:11");

        onFx(() -> {
            review.editorText().set("Він відчинив ⟦0⟧старі⟦1⟧ двері!");
            return null;
        });

        assertThat(onFx(() -> review.editor().dirty().get())).isTrue();
        assertThat(onFx(() -> review.acceptAvailable().get())).isFalse();
    }

    @Test
    void editorText_typedThenRestored_isNotDirty() {
        buildReview();
        select("ch05.xhtml:11");
        onFx(() -> {
            review.editorText().set("x");
            review.editorText().set(DISPLAY_MACHINE);
            return null;
        });

        assertThat(onFx(() -> review.editor().dirty().get())).isFalse();
    }

    @Test
    void saveEdit_dirtyEditor_callsTheDeskWithTheSegmentIdAndTheText() {
        buildReview();
        select("ch05.xhtml:11");
        onFx(() -> {
            review.editorText().set("Чудовисько стріло ⟦0⟧мене⟦1⟧ опівночі.");
            return null;
        });

        press(review::saveEdit);

        assertThat(desk.calls())
                .contains("saveEdit(" + projectId + ", ch05.xhtml:11, Чудовисько стріло ⟦g0⟧мене⟦g1⟧ опівночі.)");
    }

    // IF the desk's English reason were shown as it is, THEN a Ukrainian desk would refuse a save in English.
    @Test
    void saveEdit_deskRefusesInUkrainian_showsTheReasonInUkrainian() {
        messages = new Messages(() -> Locale.forLanguageTag("uk"));
        buildReview();
        select("ch05.xhtml:11");
        desk.willAnswer(Result.err(AppError.of(ErrorCode.validation, "Edit refused", "The marks are out of order.")));
        onFx(() -> {
            review.editorText().set("Він відчинив ⟦1⟧старі⟦0⟧ двері.");
            return null;
        });

        press(review::saveEdit);

        assertThat(onFx(() -> review.problem().get()))
                .isEqualTo("Щось у введених даних або в книжці не так. Подробиці пояснюють, що саме.");
    }

    // IF the reason for a refused save were dropped, THEN the person would not know why nothing was stored (here the
    // marks are all present, so the desk's own check is what refuses).
    @Test
    void saveEdit_deskRefusesACompleteEdit_showsTheReasonInPlaceAndKeepsTheSegmentFlagged() {
        buildReview();
        select("ch05.xhtml:11");
        onFx(() -> {
            review.editorText().set("Він відчинив ⟦1⟧старі⟦0⟧ двері.");
            return null;
        });
        desk.willAnswer(Result.err(
                AppError.of(ErrorCode.validation, "Edit refused", "The placeholders ⟦g0⟧ and ⟦g1⟧ are out of order.")));

        press(review::saveEdit);

        assertThat(onFx(() -> review.problem().get())).isEqualTo("The placeholders ⟦g0⟧ and ⟦g1⟧ are out of order.");
        assertThat(onFx(() -> review.selected().get().status())).isEqualTo(SegmentStatus.FLAGGED);
        assertThat(onFx(() -> review.editor().dirty().get())).isTrue();
    }

    @Test
    void revert_editedSegment_callsTheDeskAndShowsTheMachineTarget() {
        buildReview();
        final SegmentView edited = withEditor(lowScore(), "Чудовисько зустріло мене опівночі.", "Мій текст");
        desk.willAnswerSegment(edited);
        select("ch05.xhtml:11");
        desk.willAnswerSegment(withEditor(lowScore(), "Чудовисько зустріло мене опівночі.", null));

        press(review::revert);

        assertThat(desk.calls()).contains("revert(" + projectId + ", ch05.xhtml:11)");
        assertThat(editor()).isEqualTo("Чудовисько зустріло мене опівночі.");
        assertThat(onFx(() -> review.editor().dirty().get())).isFalse();
    }

    // IF a segment were named by its locator, THEN two segments printed alike would be confused.
    @Test
    void accept_flaggedSegment_passesTheSegmentIdAndNeverTheLocator() {
        buildReview();
        select("ch05.xhtml:11");

        press(review::accept);

        assertThat(desk.calls())
                .contains("accept(" + projectId + ", ch05.xhtml:11)")
                .noneMatch(call -> call.contains("ch5 · p12"));
    }

    @ParameterizedTest
    @EnumSource(
            value = RunState.class,
            names = {"RUNNING", "PAUSING", "STOPPING"})
    void actionsAvailable_runTranslating_areUnavailable(final RunState state) {
        buildReview();
        select("ch05.xhtml:11");

        setRunState(state);

        assertThat(onFx(() -> review.actionsAvailable().get())).isFalse();
        assertThat(onFx(() -> review.acceptAvailable().get())).isFalse();
    }

    @ParameterizedTest
    @EnumSource(
            value = RunState.class,
            names = {"PAUSED", "STOPPED", "COMPLETED", "FAILED", "IDLE"})
    void actionsAvailable_runNotTranslating_areAvailable(final RunState state) {
        buildReview();
        select("ch05.xhtml:11");

        setRunState(state);

        assertThat(onFx(() -> review.actionsAvailable().get())).isTrue();
        assertThat(onFx(() -> review.acceptAvailable().get())).isTrue();
    }

    // IF a busy answer opened a dialog, THEN a run starting under the panel would interrupt the person.
    @Test
    void accept_deskAnswersBusy_raisesOneWarningToastAndNoDialog() {
        buildReview();
        select("ch05.xhtml:11");
        desk.willAnswer(Result.err(AppError.of(ErrorCode.busy, "Busy", "A run is going.")));

        press(review::accept);

        assertThat(toasts.raised())
                .extracting(raised -> raised.severity() + ":" + raised.key())
                .containsExactly("warning:" + MessageKey.REVIEW_BUSY);
        assertThat(errors.presented()).isEmpty();
    }

    // The count is what is left after this accept, read from the desk.
    @Test
    void accept_twoLeft_saysTheFooterLineNamingTheLocatorAndTheRemainder() {
        buildReview();
        select("ch05.xhtml:11");
        desk.willAnswerCounts(flaggedCount(2));

        press(review::accept);

        assertThat(toasts.feedback())
                .extracting(raised -> raised.severity() + ":" + raised.key() + ":" + raised.args())
                .containsExactly("success:" + MessageKey.REVIEW_ACCEPTED + ":[ch5 · p12, 2]");
        assertThat(toasts.raised()).isEmpty();
        assertThat(onFx(() -> review.flaggedCount().get())).isEqualTo(2);
    }

    // A segment that kept no translation shows the model's refused reply, labelled, and can be saved as it is.
    @Test
    void select_flaggedWithOnlyARejectedReply_showsItLabelledAndSavable() {
        buildReview();
        desk.willAnswerSegment(withRejected(lowScore(), "Він відчинив ⟦g0⟧старі⟦g1⟧ двері."));

        select("ch05.xhtml:11");

        assertThat(editor()).isEqualTo(DISPLAY_MACHINE);
        assertThat(onFx(() -> review.editor().targetNote().get())).isEqualTo(MessageKey.REVIEW_TARGET_REJECTED_CHECKS);
        assertThat(onFx(() -> review.editor().savable().get())).isTrue();
    }

    // A refused reply that kept the source as it is (a reference list, a web address) can be saved: keeping it is the
    // person's decision, and they make it with the button.
    @Test
    void select_rejectedReplyEqualToTheSource_isSavable() {
        buildReview();
        desk.willAnswerSegment(withRejected(lowScore(), lowScore().maskedSource()));

        select("ch05.xhtml:11");

        assertThat(onFx(() -> review.editor().savable().get())).isTrue();
    }

    // IF the note over a refused reply always said it broke the formatting, THEN a reply refused for its alphabet or
    // language would be explained by a fault it does not have: the note follows what the checks found.
    @ParameterizedTest
    @CsvSource({
        "markup, placeholder, REVIEW_TARGET_REJECTED",
        "markup, reply-format, REVIEW_TARGET_REJECTED",
        "language, alphabet, REVIEW_TARGET_REJECTED_SCRIPT",
        "language, audit:latin-run, REVIEW_TARGET_REJECTED_SCRIPT",
        "language, language-identity, REVIEW_TARGET_REJECTED_LANGUAGE",
        "omission, sentence-count, REVIEW_TARGET_REJECTED_CHECKS"
    })
    void select_rejectedReplyWithFinding_noteFollowsTheFindingKind(
            final String kind, final String raisedBy, final MessageKey expected) {
        buildReview();
        final SegmentView refused = view(
                "ch05.xhtml:11",
                "ch5 · p12",
                SegmentStatus.FLAGGED,
                List.of(new QaFinding(kind, Severity.HIGH, "invented note", raisedBy)),
                null);
        desk.willAnswerSegment(withRejected(refused, "Він відчинив ⟦g0⟧старі⟦g1⟧ двері."));

        select("ch05.xhtml:11");

        assertThat(onFx(() -> review.editor().targetNote().get())).isEqualTo(expected);
    }

    // With no reply kept either, the source is shown and labelled as the source, and Save waits for a change.
    @Test
    void select_flaggedWithNothingKept_labelsTheSourceAndWaitsForAnEdit() {
        buildReview();
        desk.willAnswerSegment(withEditor(lowScore(), null, null));

        select("ch05.xhtml:11");

        assertThat(onFx(() -> review.editor().targetNote().get())).isEqualTo(MessageKey.REVIEW_TARGET_SOURCE);
        assertThat(onFx(() -> review.editor().savable().get())).isFalse();
    }

    // While a run translates, the selected segment says why it can only be read.
    @ParameterizedTest
    @EnumSource(
            value = RunState.class,
            names = {"RUNNING", "PAUSING", "STOPPING"})
    void lockReason_runTranslating_isTheRunningNote(final RunState state) {
        buildReview();
        select("ch05.xhtml:11");

        setRunState(state);

        assertThat(onFx(() -> review.lockReason().get())).isEqualTo(MessageKey.REVIEW_LOCKED_RUNNING);
    }

    @Test
    void lockReason_runPaused_isNone() {
        buildReview();
        select("ch05.xhtml:11");

        setRunState(RunState.PAUSED);

        assertThat(onFx(() -> review.lockReason().get())).isNull();
    }
}
