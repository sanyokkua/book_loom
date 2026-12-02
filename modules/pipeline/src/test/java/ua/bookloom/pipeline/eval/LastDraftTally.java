package ua.bookloom.pipeline.eval;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What the last-draft replay found, as counts and segment ids only (never book text): one entry per case, and the rows
 * the entries add up to per source run and model. The gate of the replay is {@link #passed()}.
 *
 * @param verdicts one entry per recorded case, in the order they were read
 */
record LastDraftTally(List<Entry> verdicts) {

    /** What became of a case. */
    enum Fate {
        /** The reply is accepted by the production rule. */
        ACCEPTED,
        /** Not accepted, but a translation a reader can read. */
        KEPT,
        /** No translation came back. */
        NOT_RECOVERED,
        /** The log holds neither a single draft nor a batch with the segment, so nothing was sent; it counts as not recovered. */
        NO_REQUEST,
        /** The case came from another model than the one replayed, so nothing was sent. */
        OTHER_MODEL
    }

    /**
     * One case.
     *
     * @param source the run the case came from
     * @param model the model the case came from
     * @param segmentId the segment
     * @param writtenByExport whether export already writes a stored refused reply for it
     * @param derived whether its request is a batch of one made from a batch call
     * @param fate what became of it
     */
    record Entry(String source, String model, String segmentId, boolean writtenByExport, boolean derived, Fate fate) {}

    /**
     * The counts of one source run and model.
     *
     * @param source the run
     * @param model the model
     * @param cases every case
     * @param noRequest cases with no request in the log
     * @param derived replayed cases whose request is a batch of one made from a batch call
     * @param otherModel cases of another model
     * @param accepted replies the rule accepts
     * @param kept replies kept as a translation
     * @param notRecovered replies that are no translation
     * @param writtenByExport cases export already writes
     */
    record Row(
            String source,
            String model,
            int cases,
            int noRequest,
            int derived,
            int otherModel,
            int accepted,
            int kept,
            int notRecovered,
            int writtenByExport) {}

    private static final double GATE = 0.5;

    /** Copies the list. */
    LastDraftTally {
        verdicts = List.copyOf(verdicts);
    }

    /** The counts per source run and model, in first-seen order. */
    List<Row> rows() {
        final Map<List<String>, List<Entry>> grouped = verdicts.stream()
                .collect(Collectors.groupingBy(
                        entry -> List.of(entry.source(), entry.model()), LinkedHashMap::new, Collectors.toList()));
        return grouped.values().stream().map(LastDraftTally::row).toList();
    }

    private static Row row(final List<Entry> entries) {
        final Entry first = entries.getFirst();
        return new Row(
                first.source(),
                first.model(),
                entries.size(),
                count(entries, Fate.NO_REQUEST),
                (int) entries.stream()
                        .filter(entry -> isReplayed(entry) && entry.derived())
                        .count(),
                count(entries, Fate.OTHER_MODEL),
                count(entries, Fate.ACCEPTED),
                count(entries, Fate.KEPT),
                count(entries, Fate.NOT_RECOVERED),
                (int) entries.stream().filter(Entry::writtenByExport).count());
    }

    private static int count(final List<Entry> entries, final Fate fate) {
        return (int) entries.stream().filter(entry -> entry.fate() == fate).count();
    }

    /** Every case, replayed or not. */
    int total() {
        return verdicts.size();
    }

    private static boolean isReplayed(final Entry entry) {
        return entry.fate() != Fate.NO_REQUEST && entry.fate() != Fate.OTHER_MODEL;
    }

    /** How many cases were sent: those with a request, of the replayed model. */
    int replayed() {
        return (int) verdicts.stream().filter(LastDraftTally::isReplayed).count();
    }

    /** How many of the sent requests are a batch of one made from a batch call. */
    int derived() {
        return (int) verdicts.stream()
                .filter(entry -> isReplayed(entry) && entry.derived())
                .count();
    }

    /** The cases of the replayed model, sent or not: the ones the gate counts. */
    int modelCases() {
        return (int) verdicts.stream()
                .filter(entry -> entry.fate() != Fate.OTHER_MODEL)
                .count();
    }

    /** How many replies were accepted or kept as a translation. */
    int recovered() {
        return (int) verdicts.stream()
                .filter(entry -> entry.fate() == Fate.ACCEPTED || entry.fate() == Fate.KEPT)
                .count();
    }

    /** Whether at least half of the replayed model's cases are recovered, a case with no request counting as not. */
    boolean passed() {
        return modelCases() > 0 && recovered() >= modelCases() * GATE;
    }

    /** One line: the verdict and the figures. */
    String line() {
        return String.format(
                "last-draft %s: cases=%d replayed=%d derived=%d recovered=%d",
                passed() ? "PASS" : "FAIL", total(), replayed(), derived(), recovered());
    }

    /** A plain table of the rows. */
    String table() {
        final StringBuilder out = new StringBuilder(line()).append('\n');
        out.append(
                "source | model | cases | noRequest | derived | otherModel | accepted | kept | notRecovered | writtenByExport\n");
        rows().forEach(row -> out.append(String.format(
                "%s | %s | %d | %d | %d | %d | %d | %d | %d | %d%n",
                row.source(),
                row.model(),
                row.cases(),
                row.noRequest(),
                row.derived(),
                row.otherModel(),
                row.accepted(),
                row.kept(),
                row.notRecovered(),
                row.writtenByExport())));
        return out.toString();
    }

    /** The report as JSON: the totals, the rows and each case's id and fate. */
    String json() {
        final StringBuilder out = new StringBuilder("{\"suite\":\"last-draft\",\"passed\":").append(passed());
        out.append(",\"cases\":").append(total());
        out.append(",\"replayed\":").append(replayed());
        out.append(",\"derived\":").append(derived());
        out.append(",\"recovered\":").append(recovered());
        out.append(",\"rows\":[");
        out.append(rows().stream().map(LastDraftTally::rowJson).collect(Collectors.joining(",")));
        out.append("],\"verdicts\":[");
        out.append(verdicts.stream().map(LastDraftTally::entryJson).collect(Collectors.joining(",")));
        return out.append("]}").toString();
    }

    private static String rowJson(final Row row) {
        return String.format(
                "{\"source\":%s,\"model\":%s,\"cases\":%d,\"noRequest\":%d,\"derived\":%d,\"otherModel\":%d,\"accepted\":%d,"
                        + "\"kept\":%d,\"notRecovered\":%d,\"writtenByExport\":%d}",
                quoted(row.source()),
                quoted(row.model()),
                row.cases(),
                row.noRequest(),
                row.derived(),
                row.otherModel(),
                row.accepted(),
                row.kept(),
                row.notRecovered(),
                row.writtenByExport());
    }

    private static String entryJson(final Entry entry) {
        return String.format(
                "{\"source\":%s,\"model\":%s,\"id\":%s,\"derived\":%b,\"fate\":\"%s\"}",
                quoted(entry.source()),
                quoted(entry.model()),
                quoted(entry.segmentId()),
                entry.derived(),
                entry.fate());
    }

    private static String quoted(final String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
