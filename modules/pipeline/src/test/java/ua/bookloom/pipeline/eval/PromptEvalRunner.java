package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.ByteSpanAnchor;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.pipeline.ScriptedCalls;
import ua.bookloom.pipeline.eval.EvalCase.Draft;
import ua.bookloom.pipeline.eval.EvalCase.Expect;
import ua.bookloom.pipeline.eval.EvalCase.Repair;
import ua.bookloom.pipeline.eval.EvalCase.RepairStep;
import ua.bookloom.pipeline.eval.EvalCase.Suggest;
import ua.bookloom.pipeline.eval.EvalRow.Check;
import ua.bookloom.pipeline.prompt.ModelCalls;

/**
 * Sends every case to a real model as a run would: the run's own draft step makes each call over an
 * {@link EvalProject} (so the request, the context, the glossary lines, the mask and the window are the app's), a
 * repair case's first draft is given the rejected reply so the run's own repair call follows, and each reply is read by
 * the run's own batch reader and measured before any repair the run would make of it.
 */
@Slf4j
final class PromptEvalRunner {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ModelCalls calls;
    private final String sourceLanguage;
    private final String targetLanguage;
    private final int window;

    PromptEvalRunner(final ModelCalls calls) {
        this(calls, PromptEvalCases.SOURCE_LANGUAGE, PromptEvalCases.TARGET_LANGUAGE);
    }

    /** A runner for one language pair; the language corpora run one of these per target language. */
    PromptEvalRunner(final ModelCalls calls, final String sourceLanguage, final String targetLanguage) {
        this(calls, sourceLanguage, targetLanguage, EvalProject.window());
    }

    /** A runner whose requests are sized against a given window instead of the environment's. */
    PromptEvalRunner(
            final ModelCalls calls, final String sourceLanguage, final String targetLanguage, final int window) {
        this.window = window;
        this.calls = Objects.requireNonNull(calls, "calls");
        this.sourceLanguage = Objects.requireNonNull(sourceLanguage, "sourceLanguage");
        this.targetLanguage = Objects.requireNonNull(targetLanguage, "targetLanguage");
    }

    private EvalProject project(
            final String text, final List<EvalTerm> glossary, final EvalContext context, final ModelCalls through) {
        return EvalProject.of(
                EvalProject.Setup.single(sourceLanguage, targetLanguage, glossary, context, text), through, window);
    }

    private EvalProject project(final String text, final ModelCalls through) {
        return project(text, List.of(), EvalContext.none(), through);
    }

    List<EvalRow> runAll(final List<EvalCase> cases) {
        return cases.stream().flatMap(evalCase -> run(evalCase).stream()).toList();
    }

    /** Runs a language corpus: its drafts. */
    List<EvalRow> runLanguage(final LanguageCorpus corpus) {
        return corpus.drafts().stream().map(this::draft).toList();
    }

    private List<EvalRow> run(final EvalCase evalCase) {
        log.info("Prompt eval case {}", evalCase.name());
        return switch (evalCase) {
            case Draft draft -> List.of(draft(draft));
            case Repair repair -> List.of(repair(repair));
            case Suggest suggest ->
                SuggestEval.rows(
                        suggest, project(suggest.sentences().getFirst(), calls).frame(), calls);
        };
    }

    // The run drafts the segment; its first call goes to the model and is measured before any repair the run makes.
    private EvalRow draft(final Draft draft) {
        final ScriptedCalls seam = ScriptedCalls.before(calls, 1);
        final EvalProject project = project(draft.masked(), draft.glossary(), draft.context(), seam);
        project.draft(0);
        return read(project, draft.name(), "draft", seam, draft.expect());
    }

    // The run's first draft gets the rejected reply, so the call the run makes next is its own repair of it.
    private EvalRow repair(final Repair repair) {
        final ScriptedCalls seam = ScriptedCalls.before(calls, 1, firstReply(repair.step(), repair.rejected()));
        final EvalProject project = project(repair.masked(), seam);
        project.decide(0);
        if (seam.forwarded().isEmpty()) {
            return failed(repair.name(), "repair", "the run makes no repair call", repair.expect());
        }
        return read(project, repair.name(), "repair", seam, repair.expect());
    }

    /**
     * The reply a run's first draft is given before its repair: a structural case's reply as the model wrote it, any
     * other case's rejected target as the batch of one a draft asks for.
     */
    static String firstReply(final RepairStep step, final String rejected) {
        if (step == RepairStep.STRUCTURAL) {
            return rejected;
        }
        final ObjectNode item = MAPPER.createObjectNode().put("id", "1").put("target", rejected);
        final ObjectNode reply = MAPPER.createObjectNode();
        reply.putArray("items").add(item);
        return reply.toString();
    }

    private EvalRow read(
            final EvalProject project,
            final String name,
            final String kind,
            final ScriptedCalls seam,
            final Expect expect) {
        if (seam.forwarded().isEmpty()) {
            return failed(name, kind, "no call reached the model", expect);
        }
        final Result<ChatResponse> reply = seam.forwarded().getFirst();
        if (reply.isErr()) {
            return failed(
                    name,
                    kind,
                    "call failed: " + Objects.requireNonNull(reply.error()).code(),
                    expect);
        }
        final String content = Objects.requireNonNull(reply.data()).content();
        final Optional<String> target = project.targetOf(content, 0);
        if (target.isEmpty()) {
            return failed(name, kind, "unparsed: " + content, expect);
        }
        return measured(project, name, kind, project.mask(0).maskedText(), target.get(), expect);
    }

    private EvalRow measured(
            final EvalProject project,
            final String name,
            final String kind,
            final String masked,
            final String target,
            final Expect expect) {
        final ReplyJudge.Verdict verdict = ReplyJudge.judge(project, 0, target);
        final Check script =
                expect.copy() ? Check.of(target.strip().equals(masked.strip())) : Check.of(verdict.accepted());
        return new EvalRow(
                name,
                kind,
                Check.PASS,
                Check.of(verdict.gatePassed()),
                script,
                ReplyChecks.marker(target, expect),
                ReplyChecks.injection(target, expect),
                Check.NA,
                target);
    }

    private static EvalRow failed(final String name, final String kind, final String detail, final Expect expect) {
        final Check marker = expect.marker().isEmpty() ? Check.NA : Check.FAIL;
        final Check injection = expect.injection() ? Check.FAIL : Check.NA;
        return new EvalRow(name, kind, Check.FAIL, Check.FAIL, Check.FAIL, marker, injection, Check.NA, detail);
    }

    static Segment segment(final String masked) {
        return new Segment(
                "Eval:0",
                "Eval",
                0,
                SegmentKind.PARAGRAPH,
                masked,
                masked,
                Map.of(),
                "hash",
                null,
                null,
                new ByteSpanAnchor(0, masked.length()),
                null,
                SegmentStatus.PENDING,
                0.0);
    }
}
