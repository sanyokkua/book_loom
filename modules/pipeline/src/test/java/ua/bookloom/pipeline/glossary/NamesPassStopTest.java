package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.glossary.GlossaryServiceFixtures.PROJECT;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.pipeline.NamesEstimate;
import ua.bookloom.api.pipeline.NamesPass;
import ua.bookloom.api.pipeline.NamesPassReport;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;

/**
 * What the names pass does when it cannot finish (15i.N8): a failed call, a cancelled reply, a Stop, a refused project,
 * and what it says before its first call. Whatever stops it, the stored glossary does not change.
 */
class NamesPassStopTest extends NamesPassTestBase {
    private static final AppError UNREACHABLE =
            AppError.of(ErrorCode.unreachable, "Provider unreachable", "The provider did not answer.");
    private static final AppError CANCELLED = AppError.of(ErrorCode.cancelled, "Stopped", "The call was stopped.");

    // A call that fails, in any step, ends the pass with that call's error and changes nothing.
    @ParameterizedTest
    @ValueSource(strings = {"review-terms", "term-reading", "suggest-targets"})
    void run_callFailsInAStep_answersItsErrorAndChangesNothing(final String format) {
        seeded("uk", NamePolicy.TRANSLITERATE);
        final List<GlossaryEntry> glossaryBefore = fixture.glossaryNow();

        final Result<NamesPassReport> result = run(model().failingFirst(format, UNREACHABLE));

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.unreachable);
        assertThat(fixture.glossaryNow()).isEqualTo(glossaryBefore);
    }

    // The person presses Stop: the call in flight answers "cancelled", and nothing the earlier steps found is kept.
    @Test
    void run_modelAnswersCancelledAfterTheNamesWereDecided_changesNothing() {
        seeded("uk", NamePolicy.TRANSLITERATE);
        final List<GlossaryEntry> glossaryBefore = fixture.glossaryNow();

        final Result<NamesPassReport> result = run(model().failingFirst("suggest-targets", CANCELLED));

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.cancelled);
        assertThat(fixture.glossaryNow()).isEqualTo(glossaryBefore);
    }

    // Stop interrupts the calling thread during the fourth call: that call completes, no fifth goes out, and nothing
    // is written, though every call that was made answered.
    @Test
    void run_callingThreadInterruptedMidPass_answersCancelledAndChangesNothing() {
        seeded("uk", NamePolicy.TRANSLITERATE);
        final List<GlossaryEntry> glossaryBefore = fixture.glossaryNow();
        final AtomicInteger started = new AtomicInteger();
        final NamesPassModel model = model();

        final Result<NamesPassReport> result = fixture.pass().run(PROJECT, model, null, event -> {
            if (event instanceof ModelCallStarted && started.incrementAndGet() == 4) {
                Thread.currentThread().interrupt();
            }
        });

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.cancelled);
        assertThat(model.requests()).isEqualTo(4);
        assertThat(fixture.glossaryNow()).isEqualTo(glossaryBefore);
    }

    // The same refusals the buttons give, before any call.
    @Test
    void run_projectWithNoTargetLanguage_answersValidationAndCallsNothing() {
        fixture.open(BookBrief.defaults("en"));
        final NamesPassModel model = model();

        final Result<NamesPassReport> result = run(model);

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isZero();
    }

    @Test
    void run_unknownProject_answersValidationAndCallsNothing() {
        final NamesPassModel model = model();

        final Result<NamesPassReport> result = fixture.pass().run("ghost", model, null, events::add);

        assertThat(Objects.requireNonNull(result.error()).code()).isEqualTo(ErrorCode.validation);
        assertThat(model.requests()).isZero();
    }

    // Before the first call the pass says what it will send (15i review: every call, not the names reading alone):
    // five names read in one call each and one review batch for the sixth open name, one name-knowledge call and two
    // rendering batches with their re-asks — nine calls, about one minute at Balanced's 3.5-5.7 s a call (15i.M1).
    @Test
    void estimate_seededBookAtBalanced_isNineCallsAndOneMinute() {
        seeded("uk", NamePolicy.TRANSLITERATE);

        final Result<NamesEstimate> estimate = fixture.pass().estimate(PROJECT, Map.of());

        assertThat(estimate.data())
                .isEqualTo(new NamesEstimate(
                        9,
                        Map.of(
                                CallKind.TERM_READING,
                                5,
                                CallKind.REVIEW_TERMS,
                                1,
                                CallKind.NAME_KNOWLEDGE,
                                1,
                                CallKind.SUGGEST_TARGETS,
                                2),
                        1,
                        1,
                        false));
    }

    @Test
    void estimate_unknownProject_answersValidation() {
        assertThat(Objects.requireNonNull(
                                fixture.pass().estimate("ghost", Map.of()).error())
                        .code())
                .isEqualTo(ErrorCode.validation);
    }

    @Test
    void pass_injector_buildsTheNamesPassFromThePipelineModule() {
        assertThat(fixture.injector.getInstance(NamesPass.class)).isInstanceOf(NamesPassImpl.class);
    }
}
