package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Guice;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.DocumentPort;
import ua.bookloom.api.document.UnitRole;
import ua.bookloom.api.llm.ChatMessage;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.llm.ChatRequest;
import ua.bookloom.api.llm.ChatRole;
import ua.bookloom.api.pipeline.Finished;
import ua.bookloom.api.pipeline.JobListener;
import ua.bookloom.api.pipeline.JobStage;
import ua.bookloom.api.pipeline.ProofreadRoundStarted;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.StageStarted;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.SequenceJobs.Prepared;
import ua.bookloom.pipeline.eval.CaseRecord.Entry;
import ua.bookloom.pipeline.proofread.Mark;

/**
 * One book of the merge eval, run as one of the two arms of a replayed fork (design D22). Arm A runs the whole book and
 * records every model call; arm B runs the same book on a fresh import, replays arm A's replies up to the Proofread
 * stage and answers live from there. Both write, beside the export, the marks the Proofread stage starts with
 * ({@code marked.txt}, {@code marks.json}) and where the time went ({@code times.json}).
 */
@Slf4j
final class MergeRunner {

    /** The two arms of the fork. */
    enum Arm {
        /** Records every call. */
        A,
        /** Replays arm A's calls before Proofread, then goes live. */
        B
    }

    static final String MARKED = "marked.txt";
    static final String MARKS = "marks.json";
    static final String TIMES = "times.json";
    static final String CALLS = "calls.jsonl";

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final double HUNDREDTHS = 100.0;
    private static final String WARM_UP = "Reply with the single word OK.";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * What to run.
     *
     * @param book the book file
     * @param outDir the dataset's folder under the output folder; exists
     * @param pair the language pair such as {@code en-uk}, which prefixes every case id
     * @param dial the quality dial
     * @param window the context window the provider is taken to report, or null for the run's default
     * @param arm the arm to run
     * @param recording arm B: the folder of arm A's dataset, holding its calls and marks; null for arm A
     */
    record Options(
            Path book,
            Path outDir,
            String pair,
            QualityDial dial,
            @Nullable Integer window,
            Arm arm,
            @Nullable Path recording) {

        /** Rejects a missing part, and an arm B with no recording. */
        Options {
            Objects.requireNonNull(book, "book");
            Objects.requireNonNull(outDir, "outDir");
            Objects.requireNonNull(pair, "pair");
            Objects.requireNonNull(dial, "dial");
            Objects.requireNonNull(arm, "arm");
            if (arm == Arm.B && recording == null) {
                throw new IllegalArgumentException("arm B needs the recording of arm A");
            }
        }
    }

    /**
     * What one book's run came to.
     *
     * @param marked the ids of the marks at the Proofread stage's first round, in reading order, each {@code pair:id}
     * @param sources every segment's source text, by id without the pair
     * @param targets the exported machine target of each segment, by id without the pair
     * @param sameMarksAsRecording arm B: whether its marks equal arm A's; always true for arm A
     * @param replayed arm B: the calls answered from the recording
     * @param wentLive arm B: whether a call reached the live model; true for arm A
     * @param mismatches arm B: each replayed request that differed from the recorded one
     */
    record Outcome(
            List<String> marked,
            Map<String, String> sources,
            Map<String, String> targets,
            boolean sameMarksAsRecording,
            int replayed,
            boolean wentLive,
            List<String> mismatches) {}

    private final Options options;
    private final long[] stamps = new long[3];
    private final AtomicReference<@Nullable List<Mark>> marks = new AtomicReference<>();
    private final AtomicReference<@Nullable Integer> storyParagraphs = new AtomicReference<>();

    MergeRunner(final Options options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    /**
     * Runs the book and writes the three files into the dataset folder.
     *
     * @param live the model; arm B gets one warm-up call to it before the clock starts
     * @param modelName the model's name, for the report
     * @return what the run came to
     */
    Outcome run(final ChatModel live, final String modelName) {
        log.info(
                "Merge run start arm={} pair={} book={} dial={} model={}",
                options.arm(),
                options.pair(),
                options.book().getFileName(),
                options.dial(),
                modelName);
        final RecordingModel recording = options.arm() == Arm.A
                ? new RecordingModel(live, options.outDir().resolve(CALLS))
                : null;
        final ReplayModel replay = options.arm() == Arm.B ? replayOver(live) : null;
        final ChatModel model = recording != null ? recording : Objects.requireNonNull(replay);
        final BookRunner runner = bookRunner();
        runner.run(model, modelName, prepared -> listener(prepared, recording));
        writeTimes();
        final Outcome outcome = outcome(runner, replay);
        log.info(
                "Merge run end arm={} pair={} marked={} replayed={} wentLive={} mismatches={}",
                options.arm(),
                options.pair(),
                outcome.marked().size(),
                outcome.replayed(),
                outcome.wentLive(),
                outcome.mismatches().size());
        return outcome;
    }

    private BookRunner bookRunner() {
        final String pair = options.pair();
        return new BookRunner(new BookRunner.Options(
                options.book(),
                options.outDir(),
                pair.substring(0, pair.indexOf('-')),
                pair.substring(pair.indexOf('-') + 1),
                options.dial(),
                options.window()));
    }

    private ReplayModel replayOver(final ChatModel live) {
        final Path recording = Objects.requireNonNull(options.recording());
        log.debug("Merge warm-up call before the clock, recording={}", recording);
        live.chat(new ChatRequest(List.of(new ChatMessage(ChatRole.USER, WARM_UP))));
        return ReplayModel.over(live, recording);
    }

    // stamps: 0 the job's start, 1 the Proofread stage's start (0 when it never starts), 2 the job's end.
    private JobListener listener(final Prepared prepared, @Nullable final RecordingModel recording) {
        stamps[0] = System.nanoTime();
        final JobListener recorded = recording == null ? event -> {} : recording.proofreadListener();
        return event -> {
            recorded.onEvent(event);
            switch (event) {
                case StageStarted started when started.stage() == JobStage.PROOFREAD -> stamps[1] = System.nanoTime();
                case ProofreadRoundStarted round when round.round() == 1 -> noteMarks(prepared);
                case Finished finished -> stamps[2] = System.nanoTime();
                default -> {}
            }
        };
    }

    private void noteMarks(final Prepared prepared) {
        final List<Mark> list = BookRunMeasures.marks(prepared);
        marks.compareAndSet(null, list);
        storyParagraphs.compareAndSet(
                null,
                prepared.document().units().stream()
                        .filter(unit -> !unit.isAuxiliary() && unit.role() == UnitRole.BODY)
                        .mapToInt(unit -> unit.segments().size())
                        .sum());
        log.info("Merge marks at Proofread round 1: {} of {} story paragraphs", list.size(), storyParagraphs.get());
    }

    private void writeTimes() {
        final long start = stamps[0];
        final long end = stamps[2] == 0 ? System.nanoTime() : stamps[2];
        final boolean proofread = stamps[1] != 0;
        final Map<String, Object> times = new LinkedHashMap<>();
        times.put("translateSeconds", seconds(start, proofread ? stamps[1] : end));
        times.put("proofreadSeconds", proofread ? seconds(stamps[1], end) : 0.0);
        times.put("wholeSeconds", seconds(start, end));
        writeJson(options.outDir().resolve(TIMES), times);
    }

    private static double seconds(final long from, final long to) {
        return Math.round((to - from) / NANOS_PER_SECOND * HUNDREDTHS) / HUNDREDTHS;
    }

    private Outcome outcome(final BookRunner runner, @Nullable final ReplayModel replay) {
        final List<Mark> list = Objects.requireNonNull(
                marks.get(), "the Proofread stage never started its first round: no mark list was taken");
        final List<String> ids = list.stream()
                .map(mark -> options.pair() + ":" + mark.segmentId())
                .toList();
        writeMarks(list, ids);
        final DocumentPort documents =
                Guice.createInjector(new DocumentModule()).getInstance(DocumentPort.class);
        final Document source = ExportedBooks.open(documents, options.book());
        final Map<String, String> sources = sourceTexts(source);
        final Map<String, String> targets = targetTexts(source, ExportedBooks.open(documents, runner.exportedBook()));
        final boolean same = replay == null || ids.equals(recordedIds());
        log.info("Merge marks equal arm A's: {}", same);
        return new Outcome(
                ids,
                sources,
                targets,
                same,
                replay == null ? 0 : replay.replayed(),
                replay == null || replay.wentLive(),
                replay == null ? List.of() : replay.mismatches());
    }

    private static Map<String, String> sourceTexts(final Document source) {
        final Map<String, String> sources = new LinkedHashMap<>();
        source.units()
                .forEach(unit -> unit.segments()
                        .forEach(segment -> sources.put(segment.id(), DisplayText.of(segment.masked()))));
        return sources;
    }

    private static Map<String, String> targetTexts(final Document source, final Document exported) {
        final Map<String, String> targets = new LinkedHashMap<>();
        for (final SegmentRecord record : ExportedBooks.recordsOf(source, exported)) {
            targets.put(
                    record.segmentId(),
                    record.machineTarget() == null ? "" : record.machineTarget().strip());
        }
        return targets;
    }

    /** The ids arm A marked, as it wrote them. */
    List<String> recordedIds() {
        return readIds(Objects.requireNonNull(options.recording()));
    }

    /**
     * Reads {@code marked.txt} of a dataset folder.
     *
     * @param datasetDir the folder arm A wrote the dataset into
     * @return the ids in file order, each {@code pair:id}; never null
     */
    static List<String> readIds(final Path datasetDir) {
        try {
            return Files.readAllLines(datasetDir.resolve(MARKED)).stream()
                    .filter(line -> !line.isBlank())
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void writeMarks(final List<Mark> list, final List<String> ids) {
        try {
            Files.write(options.outDir().resolve(MARKED), ids);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        final Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("pair", options.pair());
        counts.put("marks", list.size());
        counts.put(
                "marked",
                list.stream().filter(m -> m.tier() == Mark.Tier.MARKED).count());
        counts.put(
                "doubtful",
                list.stream().filter(m -> m.tier() == Mark.Tier.DOUBTFUL).count());
        counts.put("storyParagraphs", storyParagraphs.get());
        writeJson(options.outDir().resolve(MARKS), counts);
    }

    private static void writeJson(final Path file, final Object value) {
        try {
            MAPPER.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * The cases of one arm's history run: one per id arm A marked, over all the datasets, its source and the exported
     * machine target.
     *
     * @param pair the dataset's language pair
     * @param ids the ids to take, each {@code pair:id}
     * @param outcome the arm's run of that dataset
     * @return one entry per id; a segment the export holds no target for gets an empty output
     */
    static List<Entry> cases(final String pair, final List<String> ids, final Outcome outcome) {
        final List<Entry> entries = new ArrayList<>();
        for (final String id : ids) {
            final String plain = id.substring(pair.length() + 1);
            final CaseRecord record = new CaseRecord(
                    id,
                    0,
                    0,
                    List.of(),
                    CaseRecord.Time.of(List.of()),
                    CaseRecord.Tokens.of(List.of()),
                    outcome.sources().get(plain),
                    outcome.targets().getOrDefault(plain, ""));
            entries.add(new Entry(record, List.of()));
        }
        return entries;
    }

    /**
     * Writes one eval-history run for an arm, over every dataset's cases.
     *
     * @param arm the arm; names the run {@code merge-a} or {@code merge-b}
     * @param modelName the model's name, for the provenance
     * @param dial the dial the books ran at
     * @param reportsDir where the report file lands
     * @param history the eval-history root, if any
     * @param entries the cases of every dataset
     */
    static void writeHistory(
            final Arm arm,
            final String modelName,
            final QualityDial dial,
            final Path reportsDir,
            final Optional<Path> history,
            final List<Entry> entries) {
        final String suite = "merge-" + arm.name().toLowerCase(java.util.Locale.ROOT);
        final EvalProvenance provenance = EvalProvenance.capture(suite, modelName, "merge", dial);
        try {
            EvalOutput.write(
                    provenance,
                    suite,
                    suite + " cases " + entries.size(),
                    MAPPER.writeValueAsString(Map.of("arm", suite, "cases", entries.size())),
                    reportsDir,
                    history,
                    entries);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
