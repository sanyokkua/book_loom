package ua.bookloom.app.cli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.pipeline.ExportReport;
import ua.bookloom.api.pipeline.FlaggedSegment;
import ua.bookloom.api.pipeline.JobProgress;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.SourceFallback;
import ua.bookloom.api.pipeline.SuspiciousSegment;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.pipeline.CallKindTotals;

/**
 * The command's JSON summary of one run, for a script or a person comparing runs: what was translated with what, how
 * long each phase took, how the run ended and why, every flagged segment with its reason, each outage waited through,
 * the Prepare stage's calls, what the export wrote, the accepted segments the final audit doubts and the rendering report. It
 * holds counts, ids, codes and timings only — never book text — except the rendering report's section, which names
 * each reported glossary term and its renderings, as the command's printed lines do.
 */
@Slf4j
final class RunReport {

    private static final String REASON = "reason";
    private static final String SEGMENT_ID = "segmentId";

    private static final Set<CallKind> BRIEF_KINDS =
            Set.of(CallKind.BRIEF_SUGGESTION, CallKind.BOOK_KNOWLEDGE, CallKind.BRIEF_SYNTHESIS);
    private static final Set<CallKind> NAMES_KINDS =
            Set.of(CallKind.TERM_READING, CallKind.NAME_KNOWLEDGE, CallKind.REVIEW_TERMS, CallKind.SUGGEST_TARGETS);

    private static final double MILLIS_PER_SECOND = 1000.0;

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final ObjectNode root = mapper.createObjectNode();
    private final ObjectNode timings = root.putObject("timings");

    /**
     * Starts the report of a command.
     *
     * @param arguments the parsed command; never null
     * @param destination the book the command writes; never null
     * @param startedAt when the command started; never null
     */
    RunReport(TranslateArguments arguments, Path destination, Instant startedAt) {
        root.put("book", arguments.source().toString());
        root.put("format", arguments.format().name());
        root.put("destination", destination.toString());
        root.put("targetLanguage", arguments.targetLanguage());
        root.put("startedAt", startedAt.toString());
    }

    void selection(ModelSelection selection) {
        root.put("provider", selection.providerId());
        root.put("model", selection.modelId());
    }

    void brief(BookBrief brief) {
        root.put("sourceLanguage", brief.sourceLanguage());
        root.put("quality", brief.dial().name());
        root.put("names", brief.names().name());
    }

    void phase(String name, Duration took) {
        timings.put(name + "Seconds", seconds(took));
    }

    void run(Result<JobReport> result, UnattendedRun watch) {
        final ObjectNode run = root.putObject("run");
        run.put("stoppedBecause", watch.stopReason());
        timings.put("modelCalls", watch.modelCalls());
        timings.put("modelSeconds", seconds(watch.modelTime()));
        stageTimes(watch);
        modelCallsByKind(watch);
        prepare(watch);
        recovery(watch);
        flagged(watch);
        progress(run, watch.lastProgress());
        final @Nullable JobReport report = result.data();
        if (report == null) {
            error(run, Objects.requireNonNull(result.error(), "error"));
            return;
        }
        run.put("end", report.end().name());
        run.put("segments", report.segments());
        run.put("accepted", report.accepted());
        run.put("flagged", report.flagged());
        final @Nullable AppError error = report.error();
        if (error != null) {
            error(run, error);
        }
        final ArrayNode reasons = run.putArray("flaggedSegments");
        for (final FlaggedSegment segment : report.flaggedSegments()) {
            reasons.addObject().put(SEGMENT_ID, segment.segmentId()).put(REASON, String.valueOf(segment.reason()));
        }
    }

    void export(ExportReport report, boolean partial) {
        final ObjectNode export = root.putObject("export");
        export.put("partial", partial);
        export.put("written", report.written());
        export.put("pending", report.pending());
        export.put("flaggedWritten", report.flaggedWritten());
        export.put("autoAccepted", report.autoAccepted());
        export.put("keptVerbatim", report.keptVerbatim());
        export.put("verifiedSegments", report.verifiedSegments());
        export.put("proofreadReRead", report.proofread().reRead());
        export.put("proofreadWaiting", report.proofread().waiting());
        final ArrayNode fallbacks = export.putArray("sourceFallbacks");
        for (final SourceFallback fallback : report.sourceFallbacks()) {
            fallbacks
                    .addObject()
                    .put(SEGMENT_ID, fallback.segmentId())
                    .put("locator", fallback.locator())
                    .put(REASON, fallback.reason().name());
        }
    }

    /**
     * Writes the run's rendering report into the file and words the lines the command prints: the summary, then one
     * line per split row and per row without a rendering.
     *
     * @param report the report counted when the run's Proofread stage ended, or null for a run that did not complete
     * @return the lines to print; never null, empty when there is no report
     */
    List<String> renderings(@Nullable RenderingReport report) {
        if (report == null) {
            log.debug("translate command renderings: the run has no report");
            return List.of();
        }
        final ObjectNode node = root.putObject("renderings");
        node.put("agreed", report.count(RenderingReport.State.AGREED));
        node.put("split", report.count(RenderingReport.State.SPLIT));
        node.put("none", report.count(RenderingReport.State.NONE));
        node.put("dash", report.dashParagraphs());
        node.put("quotes", report.quoteParagraphs());
        node.put("fixed", report.fixedParagraphs());
        node.put("notFixed", report.notFixedParagraphs());
        final ArrayNode rows = node.putArray("rows");
        report.rows().forEach(row -> renderingRow(rows.addObject(), row));
        final List<String> lines = new ArrayList<>();
        lines.add("renderings agreed=" + report.count(RenderingReport.State.AGREED) + " split="
                + report.count(RenderingReport.State.SPLIT) + " none=" + report.count(RenderingReport.State.NONE)
                + " dash=" + report.dashParagraphs() + " quotes=" + report.quoteParagraphs() + " fixed="
                + report.fixedParagraphs() + " notFixed=" + report.notFixedParagraphs());
        report.rows().stream().map(RunReport::rowLine).flatMap(Optional::stream).forEach(lines::add);
        log.debug(
                "translate command renderings rows={} printed={}", report.rows().size(), lines.size());
        return lines;
    }

    private static void renderingRow(ObjectNode node, RenderingReport.Row row) {
        node.put("term", row.term());
        node.put("kind", row.kind().name());
        node.put("paragraphs", row.paragraphs());
        node.put("state", row.state().name());
        final ArrayNode renderings = node.putArray("renderings");
        row.renderings()
                .forEach(rendering ->
                        renderings.addObject().put("text", rendering.text()).put("count", rendering.count()));
    }

    // An agreed row needs no decision, so only a split row and a row without a rendering get a line.
    private static Optional<String> rowLine(RenderingReport.Row row) {
        return switch (row.state()) {
            case AGREED -> Optional.empty();
            case SPLIT ->
                Optional.of("renderings split " + row.term() + ": "
                        + row.renderings().stream()
                                .map(rendering -> rendering.text() + " " + rendering.count())
                                .collect(Collectors.joining(" · ")));
            case NONE -> Optional.of("renderings none " + row.term() + ": paragraphs=" + row.paragraphs());
        };
    }

    /** Records what the final audit doubts: how many accepted segments, and for each its id, locator and checks. */
    void audit(List<SuspiciousSegment> suspicious) {
        final ObjectNode audit = root.putObject("audit");
        audit.put("suspicious", suspicious.size());
        final ArrayNode segments = audit.putArray("segments");
        for (final SuspiciousSegment segment : suspicious) {
            final ObjectNode node = segments.addObject();
            node.put(SEGMENT_ID, segment.segmentId()).put("locator", segment.locator());
            final ArrayNode checks = node.putArray("checks");
            segment.checks().forEach(checks::add);
        }
    }

    /**
     * Ends the report and writes it.
     *
     * @param file where it goes; never null
     * @param endedAt when the command ended; never null
     * @param exitCode the command's exit code
     * @return the written file, or {@code ErrorCode.internal} when it could not be written
     */
    Result<Path> write(Path file, Instant endedAt, int exitCode) {
        root.put("endedAt", endedAt.toString());
        root.put("exitCode", exitCode);
        try {
            final @Nullable Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, mapper.writeValueAsString(root) + "\n", StandardCharsets.UTF_8);
            log.info("translate command report written file={}", file);
            return Result.ok(file);
        } catch (IOException failure) {
            log.warn("translate command report not written file={}", file, failure);
            return Result.err(AppError.of(
                    ErrorCode.internal, "The run report was not written", "The report file could not be written."));
        }
    }

    // Every stage is named, so a Fast run's report shows its Proofread stage took its few code steps' time.
    private void stageTimes(UnattendedRun watch) {
        final ObjectNode stages = timings.putObject("stageSeconds");
        watch.stageTimes().forEach((stage, took) -> stages.put(stage.name(), seconds(took)));
    }

    private void modelCallsByKind(UnattendedRun watch) {
        final ObjectNode kinds = root.putObject("modelCallsByKind");
        watch.kindTotals().totals().forEach((kind, totals) -> {
            final ObjectNode node = kinds.putObject(kind.name());
            node.put("attempts", totals.attempts());
            node.put("failed", totals.failed());
            node.put("elapsedSeconds", seconds(totals.elapsed()));
            // A figure no call reported is left out, never written as 0.
            totals.promptTotal().ifPresent(tokens -> node.put("promptTokens", tokens));
            totals.completionTotal().ifPresent(tokens -> node.put("completionTokens", tokens));
            totals.cachedTotal().ifPresent(tokens -> node.put("cachedPromptTokens", tokens));
            totals.promptEvalTotal().ifPresent(time -> node.put("promptEvalSeconds", seconds(time)));
            totals.generationTotal().ifPresent(time -> node.put("generationSeconds", seconds(time)));
            totals.meanFirstToken().ifPresent(mean -> node.put("meanFirstTokenSeconds", seconds(mean)));
            totals.prefillShare().ifPresent(share -> node.put("prefillShare", share));
        });
    }

    // The Prepare stage's two steps, read off the call kinds each makes; both are always written, zeros under
    // --code-prepare.
    private void prepare(UnattendedRun watch) {
        final ObjectNode prepare = root.putObject("prepare");
        prepareStep(prepare.putObject("brief"), watch, BRIEF_KINDS);
        prepareStep(prepare.putObject("names"), watch, NAMES_KINDS);
    }

    private static void prepareStep(ObjectNode node, UnattendedRun watch, Set<CallKind> kinds) {
        int calls = 0;
        int failed = 0;
        Duration elapsed = Duration.ZERO;
        for (final Map.Entry<CallKind, CallKindTotals.Totals> entry :
                watch.kindTotals().totals().entrySet()) {
            if (kinds.contains(entry.getKey())) {
                calls += entry.getValue().attempts();
                failed += entry.getValue().failed();
                elapsed = elapsed.plus(entry.getValue().elapsed());
            }
        }
        node.put("calls", calls);
        node.put("failed", failed);
        node.put("seconds", seconds(elapsed));
    }

    private void recovery(UnattendedRun watch) {
        final ObjectNode recovery = root.putObject("recovery");
        recovery.put("waits", watch.waits());
        final ArrayNode outages = recovery.putArray("outages");
        for (final UnattendedRun.Outage outage : watch.outages()) {
            outages.addObject()
                    .put("downSince", outage.downSince().toString())
                    .put("code", outage.code().name())
                    .put("wakes", outage.wakes())
                    .put("ended", outage.ended());
        }
    }

    private void flagged(UnattendedRun watch) {
        final ArrayNode flagged = root.putArray("flagged");
        for (final UnattendedRun.FlaggedDetail detail : watch.flagged()) {
            final ObjectNode node = flagged.addObject();
            node.put(SEGMENT_ID, detail.segmentId());
            final @Nullable ErrorCode reason = detail.reason();
            node.put(REASON, reason == null ? null : reason.name());
            final ArrayNode kinds = node.putArray("findings");
            detail.findingKinds().forEach(kinds::add);
        }
    }

    private static void progress(ObjectNode run, @Nullable JobProgress progress) {
        if (progress != null) {
            run.put("autoAccepted", progress.autoAccepted());
            run.put("repairedAccepted", progress.repairedAccepted());
            run.put("keptVerbatim", progress.keptVerbatim());
            run.put("pending", progress.pending());
        }
    }

    private static void error(ObjectNode run, AppError error) {
        run.putObject("error").put("code", error.code().name()).put("title", error.title());
    }

    private static double seconds(Duration took) {
        return took.toMillis() / MILLIS_PER_SECOND;
    }
}
