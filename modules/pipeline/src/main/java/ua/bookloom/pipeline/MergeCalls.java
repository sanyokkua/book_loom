package ua.bookloom.pipeline;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SentenceSplitter;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatResponse;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.pipeline.batch.BatchDrafter;
import ua.bookloom.pipeline.batch.BatchPromptBuilder;
import ua.bookloom.pipeline.batch.BatchReplyParser;
import ua.bookloom.pipeline.chunk.Chunk;
import ua.bookloom.pipeline.context.AcceptedTargets;
import ua.bookloom.pipeline.context.Focus;
import ua.bookloom.pipeline.context.KindExtra;
import ua.bookloom.pipeline.context.PromptPlan;
import ua.bookloom.pipeline.context.TranslateContext;
import ua.bookloom.pipeline.context.TranslatePlanner;
import ua.bookloom.pipeline.context.Window;
import ua.bookloom.pipeline.heal.DraftOutcome;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.memory.ProtectedMask;
import ua.bookloom.pipeline.memory.TmLookup;
import ua.bookloom.pipeline.prompt.CallDescriptor;
import ua.bookloom.pipeline.prompt.ChatRequests;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ParsedReply;
import ua.bookloom.pipeline.prompt.DraftReplyParser.ReplyKind;
import ua.bookloom.pipeline.prompt.ModelCalls;
import ua.bookloom.pipeline.prompt.OutputLimit;
import ua.bookloom.pipeline.prompt.PromptName;
import ua.bookloom.pipeline.prompt.Reseed;
import ua.bookloom.pipeline.run.PromptRequests;
import ua.bookloom.pipeline.run.RunSettings;

/**
 * The calls of the merge at Max (design D22): a marked paragraph's extra drafts, each the app's own draft request sent
 * alone with its own seed and temperature, and the one merge call that writes one translation from three drafts. The
 * draft step and its prompts are this object's own, so the run translator's held plan is never touched.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
public final class MergeCalls {

    private static final TmLookup NO_MEMORY = new TmLookup(null, List.of(), List.of());

    private final ModelCalls calls;
    private final TranslatePlanner planner;
    private final GateFunction documentGate;
    private final SentenceSplitter splitter;
    private final GlossaryRepository glossary;
    private final RunSettings settings;
    private final PromptRequests.Steps steps;
    private final TranslateDraftPrompts prompts;

    /**
     * Creates the merge calls of one run.
     *
     * @param calls the non-null seam every call goes through
     * @param planner the non-null planner of the run's translate-family calls
     * @param mapper the non-null tolerant JSON mapper a reply is read with
     * @param documentGate the non-null gate that checks the document's own markup
     * @param format the non-null format of the book
     * @param splitter the non-null sentence splitter of the source language
     * @param glossary the non-null glossary store the drafts' masks are read from
     * @param settings the non-null settings of the run
     */
    public MergeCalls(
            final ModelCalls calls,
            final TranslatePlanner planner,
            final ObjectMapper mapper,
            final GateFunction documentGate,
            final BookFormat format,
            final SentenceSplitter splitter,
            final GlossaryRepository glossary,
            final RunSettings settings) {
        this.calls = Objects.requireNonNull(calls, "calls");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.documentGate = Objects.requireNonNull(documentGate, "documentGate");
        this.splitter = Objects.requireNonNull(splitter, "splitter");
        this.glossary = Objects.requireNonNull(glossary, "glossary");
        this.settings = Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(mapper, "mapper");
        final BatchDrafter drafter = new BatchDrafter(
                new BatchPromptBuilder(planner),
                new BatchReplyParser(mapper),
                calls,
                settings.frame().sourceLanguage(),
                settings.frame().targetLanguage(),
                BatchDrafter.NO_BATCHING);
        this.steps = new PromptRequests.Steps(
                new SegmentTranslator(documentGate, calls, Objects.requireNonNull(format, "format"), planner, mapper),
                drafter,
                planner);
        this.prompts = new TranslateDraftPrompts(planner, mapper);
    }

    /**
     * One extra draft of a marked paragraph: the run's draft of it, over its window and the book map as they stand,
     * sent again with the seed and temperature of {@code reseed}.
     *
     * @param segment the non-null paragraph
     * @param unitId the non-null id of the unit it belongs to
     * @param accepted the non-null reader of the earlier segments' kept targets, which its window shows
     * @param reseed the non-null seed and temperature, one of {@link Reseed#MERGE_DRAFTS}
     * @return the draft, or the error the glossary, the planner or the call ended with
     */
    public Result<DraftOutcome> extraDraft(
            final Segment segment, final String unitId, final AcceptedTargets accepted, final Reseed reseed) {
        Objects.requireNonNull(segment, "segment");
        Objects.requireNonNull(unitId, "unitId");
        Objects.requireNonNull(accepted, "accepted");
        Objects.requireNonNull(reseed, "reseed");
        log.debug(
                "Merge extra draft segmentId={} temperature={} seed={}",
                segment.id(),
                reseed.temperature(),
                reseed.seed());
        return PromptRequests.read(glossary, settings, new Chunk(unitId, List.of(segment), false), documentGate, steps)
                .flatMap(requests -> {
                    final ProtectedMask mask = requests.mask(segment);
                    return requests.translateContext(
                                    List.of(new PromptRequests.BatchSlot(segment, mask, NO_MEMORY)), accepted)
                            .flatMap(context -> requests.translator()
                                    .translateReseeded(
                                            segment, context, mask, splitter, requests.currentPart(), reseed));
                });
    }

    /**
     * The merge call of a marked paragraph: the run's system part, its name rows, its source and its drafts numbered
     * in the order given, answered as a single draft is.
     *
     * @param segment the non-null paragraph
     * @param entries the non-null glossary entries the book map is read from
     * @param drafts the non-null masked drafts, the current target first
     * @return the merged masked text, or empty when the reply could not be read; the error the planner or the call
     *     ended with
     */
    public Result<Optional<String>> merge(
            final Segment segment, final List<GlossaryEntry> entries, final List<String> drafts) {
        Objects.requireNonNull(segment, "segment");
        Objects.requireNonNull(entries, "entries");
        Objects.requireNonNull(drafts, "drafts");
        final Focus focus = TranslatePlanner.focusOf(segment.id(), segment.masked());
        final TranslateContext context = new TranslateContext(
                Window.of(focus),
                planner.map(entries),
                List.of(),
                Map.of(segment.id(), ProtectedMask.none(segment.masked())));
        return planner.plan(CallKind.MERGE, context, focus, KindExtra.merge(drafts))
                .flatMap(fitted -> sent(segment, fitted.plan(), drafts.size()));
    }

    private Result<Optional<String>> sent(final Segment segment, final PromptPlan plan, final int drafts) {
        final ChatRequest request = mergeRequest(segment, plan);
        log.debug(
                "Merge request segmentId={} drafts={} promptTokens={} cap={}",
                segment.id(),
                drafts,
                plan.promptTokens(),
                request.maxOutputTokens());
        if (log.isTraceEnabled()) {
            log.trace("Merge prompt segmentId={} user={}", segment.id(), plan.userText());
        }
        return calls.callAbout(
                        CallKind.MERGE,
                        List.of(segment.id()),
                        request,
                        CallDescriptor.of(PromptName.MERGE, DisplayText.of(segment.masked()), plan::sections))
                .map(reply -> read(segment, reply));
    }

    // The cap is a single draft's: the merge writes one translation of the one paragraph.
    private ChatRequest mergeRequest(final Segment segment, final PromptPlan plan) {
        final @Nullable String source = settings.frame().sourceLanguage();
        final OutputLimit limit = OutputLimit.forBatch(
                List.of(segment.masked()), source, settings.frame().targetLanguage());
        return ChatRequests.build(PromptName.MERGE, plan, limit, false);
    }

    private Optional<String> read(final Segment segment, final ChatResponse reply) {
        final ParsedReply parsed = prompts.parse(
                reply.content(), DraftAttempt.of(segment, null, ProtectedMask.none(segment.masked()), "", false));
        final boolean readable = parsed.kind() == ReplyKind.STRUCTURED;
        log.debug("Merge reply segmentId={} readable={} diagnostic={}", segment.id(), readable, parsed.diagnostic());
        log.trace("Merge reply segmentId={} text={}", segment.id(), reply.content());
        return readable ? Optional.of(parsed.translation()) : Optional.empty();
    }
}
