package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.eval.CaseRecord.Entry;
import ua.bookloom.pipeline.eval.CaseRecord.Exchange;

/**
 * The fixed real-book panel: the same sampled paragraphs translated twice by one model, once by the app through the
 * production chain over the whole book (the {@code panel-app} run) and once by a bare ask (the {@code panel-plain}
 * run), each written as an eval-history run with one case per sampled id. The plain arm runs first because it is the
 * cheap one and its failure ends the run early; a sampled id with no output in an arm fails the run and writes
 * neither, so a comparison is never over a shorter sample than the one frozen.
 */
@Slf4j
final class PanelRunner {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * What to run.
     *
     * @param book the whole-book run of the app arm
     * @param sample the frozen sample of segment ids
     * @param panelId the panel's name, such as {@code panel-en-uk}, used as the run label
     * @param reportsDir where the report files of both runs land
     * @param history the eval-history root, or null for no history
     * @param datasetId the bundled dataset folder the run reads, recorded in the provenance, or null when the run reads
     *     none (a stand-in book)
     */
    record Options(
            BookRunner.Options book,
            PanelSample sample,
            String panelId,
            Path reportsDir,
            @Nullable Path history,
            @Nullable String datasetId) {

        /** Rejects a missing part. */
        Options {
            Objects.requireNonNull(book, "book");
            Objects.requireNonNull(sample, "sample");
            Objects.requireNonNull(panelId, "panelId");
            Objects.requireNonNull(reportsDir, "reportsDir");
        }
    }

    // One arm's results, keyed by segment id in the sample's order.
    private record Arm(String name, Map<String, String> outputs, Map<String, List<StageProbe.Call>> calls) {}

    private final Options options;
    private final DocumentPort documents =
            Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);

    PanelRunner(final Options options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    /**
     * Runs both arms and writes both runs.
     *
     * @param model the model both arms call
     * @param modelName the model's name, for the provenance
     * @throws IllegalStateException when a sampled id is not in the book or an arm has no output for one
     */
    void run(final ChatModel model, final String modelName) {
        final List<String> ids = options.sample().segmentIds();
        log.info("Panel start panel={} sample={} model={}", options.panelId(), ids.size(), modelName);
        final Document source = ExportedBooks.open(documents, options.book().book());
        final Map<String, String> masked = sampledTexts(source, ids);
        final Arm plain = plainArm(model, masked);
        requireComplete(plain, ids);
        final Arm app = appArm(model, modelName, source, ids);
        requireComplete(app, ids);
        write(plain, masked, modelName);
        write(app, masked, modelName);
        log.info("Panel end panel={} sample={}", options.panelId(), ids.size());
    }

    private Map<String, String> sampledTexts(final Document source, final List<String> ids) {
        final Map<String, String> all = new LinkedHashMap<>();
        source.units().forEach(unit -> unit.segments().forEach(segment -> all.put(segment.id(), segment.masked())));
        final List<String> missing =
                ids.stream().filter(id -> !all.containsKey(id)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("panel sample ids not in the book: " + missing);
        }
        final Map<String, String> sampled = new LinkedHashMap<>();
        ids.forEach(id -> sampled.put(id, all.get(id)));
        log.debug("panel sample resolved ids={} bookSegments={}", sampled.size(), all.size());
        return sampled;
    }

    private Arm plainArm(final ChatModel model, final Map<String, String> masked) {
        log.info("Panel arm start arm=plain cases={}", masked.size());
        final StageProbe probe = new StageProbe(model);
        final Map<String, String> outputs = new LinkedHashMap<>();
        final Map<String, List<StageProbe.Call>> calls = new LinkedHashMap<>();
        masked.forEach((id, text) -> {
            final int mark = probe.mark();
            final Result<String> reply = PlainAsk.ask(
                    probe,
                    id,
                    PlainAsk.request(
                            options.book().sourceLanguage(), options.book().targetLanguage(), text));
            calls.put(id, probe.callsSince(mark));
            if (reply.isOk()) {
                outputs.put(id, Objects.requireNonNull(reply.data(), "reply").strip());
            }
        });
        log.debug("panel arm {} cases={}", "plain", outputs.size());
        return new Arm("plain", outputs, calls);
    }

    private Arm appArm(final ChatModel model, final String modelName, final Document source, final List<String> ids) {
        log.info("Panel arm start arm=app cases={}", ids.size());
        final BookRunner runner = new BookRunner(options.book());
        runner.run(model, modelName);
        final Document exported = ExportedBooks.open(documents, runner.exportedBook());
        final Map<String, String> outputs = new LinkedHashMap<>();
        for (final SegmentRecord record : ExportedBooks.recordsOf(source, exported)) {
            final String target = record.machineTarget();
            if (ids.contains(record.segmentId()) && target != null && !target.isBlank()) {
                outputs.put(record.segmentId(), target.strip());
            }
        }
        log.debug("panel arm {} cases={}", "app", outputs.size());
        return new Arm("app", outputs, Map.of());
    }

    private static void requireComplete(final Arm arm, final List<String> ids) {
        final List<String> missing =
                ids.stream().filter(id -> !arm.outputs().containsKey(id)).toList();
        if (!missing.isEmpty()) {
            log.warn("panel arm {} has no output for {} id(s)", arm.name(), missing.size());
            throw new IllegalStateException("panel " + arm.name() + " has no output for: " + missing);
        }
    }

    private void write(final Arm arm, final Map<String, String> masked, final String modelName) {
        log.debug("panel write arm={} cases={}", arm.name(), arm.outputs().size());
        final List<Entry> entries = new ArrayList<>();
        arm.outputs().forEach((id, output) -> entries.add(entry(arm, id, DisplayText.of(masked.get(id)), output)));
        final EvalProvenance captured = EvalProvenance.capture(
                "panel-" + arm.name(),
                modelName,
                options.panelId(),
                options.book().dial());
        final String datasetId = options.datasetId();
        final EvalProvenance provenance = datasetId == null ? captured : captured.withDataset(datasetId);
        try {
            EvalOutput.write(
                    provenance,
                    "panel-" + arm.name(),
                    "panel " + options.panelId() + " arm " + arm.name() + " cases " + entries.size(),
                    json(arm, entries.size()),
                    options.reportsDir(),
                    Optional.ofNullable(options.history()),
                    entries);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Entry entry(final Arm arm, final String id, final String source, final String output) {
        final List<StageProbe.Call> calls = arm.calls().getOrDefault(id, List.of());
        final CaseRecord record = new CaseRecord(
                id, 0, 0, List.of(), CaseRecord.Time.of(calls), CaseRecord.Tokens.of(calls), source, output);
        return new Entry(record, calls.stream().map(Exchange::of).toList());
    }

    private String json(final Arm arm, final int cases) {
        try {
            return MAPPER.writeValueAsString(Map.of("panel", options.panelId(), "arm", arm.name(), "cases", cases));
        } catch (JsonProcessingException e) {
            throw new UncheckedIOException(e);
        }
    }
}
