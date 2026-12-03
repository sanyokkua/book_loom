package ua.bookloom.pipeline.eval;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.CallKind;

/**
 * The model calls and segment decisions of a trace log ({@code bookloom-trace.log}, plain or {@code .gz}), read for a
 * replay: a {@code Model call going out} line, the next {@code HTTP request body} and {@code HTTP response body} lines
 * of the same thread make one {@link LoggedCall}, and the {@code Decided segmentId=} lines say how each segment ended.
 * The calls hold book text, so they stay in memory (or under {@code build/}); nothing here writes them out.
 *
 * @param calls the calls in log order
 * @param decisions how each segment ended, by segment id; the last decision of a segment wins
 * @param exports the export lines, in log order
 */
@Slf4j
record LogReplayCorpus(List<LoggedCall> calls, Map<String, Decision> decisions, List<ExportLine> exports) {

    /** How a segment ended in the run that wrote the log. */
    enum Outcome {
        /** Kept as drafted. */
        ACCEPTED,
        /** Accepted after a repair. */
        REPAIRED,
        /** Left flagged for the person. */
        FLAGGED,
        /** The log holds no decision for it. */
        UNKNOWN
    }

    /**
     * A segment's final decision.
     *
     * @param status the status word of the log, {@code ACCEPTED} or {@code FLAGGED}
     * @param path how it was reached, {@code DRAFT}, {@code REPAIRED}, {@code TM_REUSE} …
     */
    record Decision(String status, String path) {

        Outcome outcome() {
            if ("FLAGGED".equals(status)) {
                return Outcome.FLAGGED;
            }
            return "REPAIRED".equals(path) ? Outcome.REPAIRED : Outcome.ACCEPTED;
        }
    }

    /**
     * The segments an export line says were left without a machine target.
     *
     * @param document the document the export wrote
     * @param noTarget segments with no stored text at all
     * @param candidates segments export writes from a stored refused reply
     */
    record ExportLine(String document, List<String> noTarget, List<String> candidates) {

        /** Copies the lists. */
        ExportLine {
            noTarget = List.copyOf(noTarget);
            candidates = List.copyOf(candidates);
        }
    }

    // Two line orders exist: the diagnostic log's "LEVEL [job=… segment=…] [thread]" and logback-test.xml's
    // "LEVEL [thread] [job=… segment=…]"; the level is padded, and a thread name may hold spaces.
    private static final String MDC = "\\[job=\\S* segment=\\S*\\]";
    private static final Pattern LINE = Pattern.compile("^\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3} \\w+\\s+"
            + "(?:" + MDC + " \\[(?<first>[^\\]]+)\\]|\\[(?<second>[^\\]]+)\\] " + MDC + ") \\S+ - (?<message>.*)$");
    private static final Pattern EXPORT = Pattern.compile(
            "^Effective targets applied document=([^=]+) writtenWithTarget=\\d+ sourceFallbacks=\\d+ noTarget=\\[([^\\]]*)\\] "
                    + "candidates=\\[([^\\]]*)\\]$");
    private static final Pattern GOING_OUT =
            Pattern.compile("^Model call going out kind=(\\w+) segmentIds=\\[(.*)\\]$");
    private static final Pattern DECIDED =
            Pattern.compile("^Decided segmentId=(\\S+) status=(\\w+) reason=\\S+ path=(\\w+)(?: rounds=\\d+)?$");
    private static final String REQUEST = "HTTP request body host=";
    private static final String RESPONSE = "HTTP response body host=";
    private static final String BODY = " body=";
    private static final String NEWLINE_MARK = " ⏎ ";

    /** Copies the lists. */
    LogReplayCorpus {
        calls = List.copyOf(calls);
        decisions = Map.copyOf(decisions);
        exports = List.copyOf(exports);
    }

    /** How the segments of a call ended: the worst outcome among them, or unknown when none has a decision. */
    Outcome outcomeOf(final LoggedCall call) {
        Outcome worst = Outcome.UNKNOWN;
        for (final String id : call.segmentIds()) {
            final Decision decision = decisions.get(id);
            if (decision != null) {
                worst = worse(worst, decision.outcome());
            }
        }
        return worst;
    }

    private static Outcome worse(final Outcome known, final Outcome other) {
        final List<Outcome> order = List.of(Outcome.UNKNOWN, Outcome.ACCEPTED, Outcome.REPAIRED, Outcome.FLAGGED);
        return order.indexOf(other) > order.indexOf(known) ? other : known;
    }

    /**
     * Reads a trace log.
     *
     * @param file the log file; a name ending in {@code .gz} is read as gzip
     * @param maxBytes the most bytes of text to read (the first ones), or zero for the whole log
     * @return the calls and decisions found; empty when the file holds none
     */
    static LogReplayCorpus load(final Path file, final long maxBytes) {
        return load(file, maxBytes, (kind, ids) -> true);
    }

    /**
     * Reads a trace log, holding only the calls {@code keep} asks for; a call it rejects opens nothing, though it still
     * ends the call its thread had open. A whole-novel log is read this way in two passes instead of held whole.
     *
     * @param keep what to hold, by the announced call's kind and segment ids
     */
    static LogReplayCorpus load(final Path file, final long maxBytes, final BiPredicate<CallKind, List<String>> keep) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(keep, "keep");
        try (InputStream raw = Files.newInputStream(file);
                InputStream in = file.getFileName().toString().endsWith(".gz") ? new GZIPInputStream(raw) : raw;
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            final LogReplayCorpus corpus = read(reader, maxBytes, keep);
            log.info(
                    "Replay log read calls={} decisions={}",
                    corpus.calls().size(),
                    corpus.decisions().size());
            return corpus;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static LogReplayCorpus read(
            final BufferedReader reader, final long maxBytes, final BiPredicate<CallKind, List<String>> keep)
            throws IOException {
        final Reading reading = new Reading(keep);
        long read = 0;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            reading.accept(line);
            read += line.getBytes(StandardCharsets.UTF_8).length + 1L;
            if (maxBytes > 0 && read >= maxBytes) {
                break;
            }
        }
        return reading.finish();
    }

    private static final String OLD_REVISION = "REVISION";
    private static final String OLD_REVIEW = "REVIEW";

    /** The state of one read: the call each thread is in the middle of, the calls done and the decisions so far. */
    private static final class Reading {

        private final Map<String, Pending> open = new HashMap<>();
        private final List<LoggedCall> done = new ArrayList<>();
        private final Map<String, Decision> decisions = new HashMap<>();
        private final List<ExportLine> exports = new ArrayList<>();
        private final BiPredicate<CallKind, List<String>> keep;

        Reading(final BiPredicate<CallKind, List<String>> keep) {
            this.keep = keep;
        }

        void accept(final String line) {
            final Matcher matcher = LINE.matcher(line);
            if (!matcher.matches()) {
                return;
            }
            final String first = matcher.group("first");
            final String thread = first != null ? first : matcher.group("second");
            final String message = matcher.group("message");
            final Matcher out = GOING_OUT.matcher(message);
            final Matcher decided = DECIDED.matcher(message);
            final Matcher export = EXPORT.matcher(message);
            if (out.matches()) {
                announced(thread, kindOf(out.group(1)), ids(out.group(2)));
            } else if (export.matches()) {
                exports.add(new ExportLine(export.group(1), ids(export.group(2)), ids(export.group(3))));
            } else if (decided.matches()) {
                decisions.put(decided.group(1), new Decision(decided.group(2), decided.group(3)));
            } else {
                body(thread, message);
            }
        }

        // A call of a kind this build no longer has is skipped: its body has nothing to replay against.
        private void announced(final String thread, final @Nullable CallKind kind, final List<String> ids) {
            close(thread);
            if (kind != null && keep.test(kind, ids)) {
                open.put(thread, new Pending(kind, ids));
            }
        }

        private void body(final String thread, final String message) {
            final Pending pending = open.get(thread);
            if (pending == null) {
                return;
            }
            if (message.startsWith(REQUEST) && pending.request == null) {
                pending.request = bodyOf(message);
            } else if (message.startsWith(RESPONSE) && pending.request != null) {
                pending.response = bodyOf(message).replace(NEWLINE_MARK, "\n");
                close(thread);
            }
        }

        // A log written before task 13.2 names the backward revision's call REVISION; it reads as PROOFREAD.
        // One written before task 14.7a names the per-chunk reviewer's call REVIEW; it reads as PROOFREAD.
        // A kind no longer in this build is null.
        private static @Nullable CallKind kindOf(final String name) {
            return switch (name) {
                case OLD_REVISION, OLD_REVIEW -> CallKind.PROOFREAD;
                default -> known(name);
            };
        }

        private static @Nullable CallKind known(final String name) {
            try {
                return CallKind.valueOf(name);
            } catch (IllegalArgumentException gone) {
                log.debug("log replay: a call of a kind this build no longer has is skipped");
                return null;
            }
        }

        LogReplayCorpus finish() {
            new ArrayList<>(open.keySet()).forEach(this::close);
            done.sort((a, b) -> Integer.compare(a.order(), b.order()));
            return new LogReplayCorpus(done, decisions, exports);
        }

        private void close(final String thread) {
            final Pending pending = open.remove(thread);
            if (pending != null && pending.request != null) {
                done.add(new LoggedCall(pending.number, pending.kind, pending.ids, pending.request, pending.response));
            }
        }

        private static String bodyOf(final String message) {
            return message.substring(message.indexOf(BODY) + BODY.length());
        }

        private static List<String> ids(final String list) {
            return list.isBlank()
                    ? List.of()
                    : Arrays.stream(list.split(",\\s*")).toList();
        }

        private int counter;

        private final class Pending {
            final int number = counter++;
            final CallKind kind;
            final List<String> ids;

            @Nullable
            String request;

            @Nullable
            String response;

            Pending(final CallKind kind, final List<String> ids) {
                this.kind = kind;
                this.ids = ids;
            }
        }
    }

    /** The calls of the kinds given, in log order. */
    List<LoggedCall> calls(final CallKind... kinds) {
        final List<CallKind> wanted = List.of(kinds);
        return calls.stream().filter(call -> wanted.contains(call.kind())).toList();
    }
}
