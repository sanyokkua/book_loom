package ua.bookloom.pipeline.eval;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.CallKind;

/**
 * The paragraphs a run ended with no machine target — the segments of the export line's {@code noTarget} and
 * {@code candidates} lists — each with the last single draft request the log holds for it. The logs are read twice: the
 * export lines first, then only the single drafts of those segments, because a whole-novel log is far too large to
 * hold whole.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class LastDraftCases {

    private static final String LOG_SUFFIX = ".trace.log";
    static final String UNKNOWN_MODEL = "unknown";

    /**
     * One recorded paragraph.
     *
     * @param source the run the log belongs to: the name of the folder that holds it
     * @param segmentId the segment's id
     * @param model the model that drafted it, the {@code model} of the logged request
     * @param writtenByExport whether export already writes a stored refused reply for it (it was a candidate)
     * @param derived whether the request is a batch of one made from a batch call, the log holding no single draft
     * @param request its last single draft, or its derived batch of one; null when the log holds neither
     */
    record Case(
            String source,
            String segmentId,
            String model,
            boolean writtenByExport,
            boolean derived,
            @Nullable LoggedCall request) {}

    /** The cases of one trace log, plain or {@code .gz}, in the order the export line names them. */
    static List<Case> read(final Path file) {
        Objects.requireNonNull(file, "file");
        final Map<String, Boolean> written = new LinkedHashMap<>();
        LogReplayCorpus.load(file, 0, (kind, ids) -> false).exports().forEach(line -> {
            line.noTarget().forEach(id -> written.put(id, false));
            line.candidates().forEach(id -> written.put(id, true));
        });
        final Set<String> wanted = written.keySet();
        final List<LoggedCall> drafts = LogReplayCorpus.load(
                        file,
                        0,
                        (kind, ids) -> kind == CallKind.DRAFT && ids.stream().anyMatch(wanted::contains))
                .calls();
        final String source = String.valueOf(file.toAbsolutePath().getParent().getFileName());
        final List<Case> cases = new ArrayList<>();
        written.forEach((id, candidate) -> {
            final Optional<LoggedCall> single = lastSingleDraft(drafts, id);
            final LoggedCall request =
                    single.or(() -> derivedFromBatch(drafts, id)).orElse(null);
            cases.add(new Case(
                    source, id, modelOf(drafts, id, request), candidate, single.isEmpty() && request != null, request));
        });
        log.debug("Last-draft cases read source={} cases={}", source, cases.size());
        return cases;
    }

    // The last draft of a paragraph only ever drafted inside a batch is the logged batch cut down to that item.
    private static Optional<LoggedCall> derivedFromBatch(final List<LoggedCall> drafts, final String id) {
        final List<LoggedCall> batches = drafts.stream()
                .filter(call ->
                        call.segmentIds().size() > 1 && call.segmentIds().contains(id))
                .toList();
        final Optional<LoggedCall> unseeded = batches.stream()
                .filter(call -> call.chatRequest().seed() == null)
                .reduce((first, second) -> second);
        final Optional<LoggedCall> chosen =
                unseeded.isPresent() ? unseeded : batches.stream().reduce((first, second) -> second);
        final Optional<LoggedCall> derived = chosen.flatMap(call -> call.batchOfOne(id));
        derived.ifPresent(ignored -> log.debug(
                "Last-draft request derived segmentId={} fromBatchOf={}",
                id,
                chosen.get().segmentIds().size()));
        return derived;
    }

    // A segment with no single draft still has the model of its batch, so its case is counted under the right model.
    private static String modelOf(final List<LoggedCall> drafts, final String id, @Nullable final LoggedCall request) {
        if (request != null) {
            return request.model();
        }
        return drafts.stream()
                .filter(call -> call.segmentIds().contains(id))
                .reduce((first, second) -> second)
                .map(LoggedCall::model)
                .orElse(UNKNOWN_MODEL);
    }

    /**
     * The request a last draft would repeat: the last single draft of the segment sent with no seed, since a seeded one
     * is a retry; when every one carries a seed, the last of them.
     */
    static Optional<LoggedCall> lastSingleDraft(final List<LoggedCall> calls, final String segmentId) {
        final List<LoggedCall> single = calls.stream()
                .filter(call ->
                        call.kind() == CallKind.DRAFT && call.segmentIds().equals(List.of(segmentId)))
                .toList();
        final Optional<LoggedCall> unseeded = single.stream()
                .filter(call -> call.chatRequest().seed() == null)
                .reduce((first, second) -> second);
        return unseeded.isPresent() ? unseeded : single.stream().reduce((first, second) -> second);
    }

    /** The log files a path list names: a file as it is, a folder as every trace log under it; sorted. */
    static List<Path> logs(final String pathList) {
        Objects.requireNonNull(pathList, "pathList");
        final List<Path> found = new ArrayList<>();
        Pattern.compile(Pattern.quote(System.getProperty("path.separator")))
                .splitAsStream(pathList)
                .filter(entry -> !entry.isBlank())
                .forEach(entry -> found.addAll(expand(Path.of(entry.strip()))));
        found.sort(Comparator.naturalOrder());
        return found;
    }

    private static List<Path> expand(final Path path) {
        if (!Files.isDirectory(path)) {
            return List.of(path);
        }
        try (Stream<Path> walk = Files.walk(path)) {
            return walk.filter(LastDraftCases::isTraceLog).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean isTraceLog(final Path file) {
        final String name = file.getFileName().toString();
        return Files.isRegularFile(file) && (name.endsWith(LOG_SUFFIX) || name.endsWith(LOG_SUFFIX + ".gz"));
    }
}
