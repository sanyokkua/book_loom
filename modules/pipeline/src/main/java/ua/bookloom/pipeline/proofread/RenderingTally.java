package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.checks.NameSpelling;
import ua.bookloom.pipeline.glossary.NameForms;
import ua.bookloom.pipeline.lexicon.CooccurrenceLearner;
import ua.bookloom.pipeline.lexicon.TermMatch;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.pipeline.typography.DialogueStyle;
import ua.bookloom.pipeline.typography.DialogueStyle.Style;

/**
 * The one counting rule of the consistency pass (design D17, step 1): for each glossary row, the decided body
 * paragraphs whose source names it and, for each rendering found in their targets, the paragraphs that hold a form of
 * it. Paragraphs are counted, not words, so a paragraph that writes a name three times counts once. The pinning rule,
 * the minority list, the sweep and the report all read these groups, so they never disagree on what the book holds.
 */
@Slf4j
public final class RenderingTally {

    /**
     * One rendering of a row: a base spelling and the paragraphs holding it or one of its inflected forms.
     *
     * @param base the base spelling: as the book writes it, or the nominative of a case form it writes
     * @param segmentIds the paragraphs holding it, in reading order; never null
     * @param pinnable {@code true} if a paragraph holds the base itself as a word and the language's table reads it as
     *     a dictionary form; {@code false} for a base the paragraphs hold only in other forms (a cut-off stem,
     *     {@code Темз} for {@code Темза}) or that reads only as an oblique case ({@code Вельмі}), which is never pinned
     *     or filled
     */
    public record Group(String base, List<String> segmentIds, boolean pinnable) {

        /** Rejects a missing part and copies the list. */
        public Group {
            Objects.requireNonNull(base, "base");
            segmentIds = List.copyOf(Objects.requireNonNull(segmentIds, "segmentIds"));
        }

        /** {@return how many paragraphs hold this rendering} */
        public int paragraphs() {
            return segmentIds.size();
        }
    }

    /**
     * One row's count.
     *
     * @param entry the glossary row as it was when counted
     * @param named how many decided paragraphs name the row in their source
     * @param rendered how many of those hold any of the row's renderings
     * @param groups the renderings, the one in most paragraphs first and a tie in the order the book first used them;
     *     never null, empty when no rendering was found
     */
    public record Row(GlossaryEntry entry, int named, int rendered, List<Group> groups) {

        /** Rejects a missing part and copies the list. */
        public Row {
            Objects.requireNonNull(entry, "entry");
            groups = List.copyOf(Objects.requireNonNull(groups, "groups"));
        }
    }

    /** A decided paragraph as the tally reads it: display text, tokens removed, and its speech style. */
    record Paragraph(String id, String source, String target, Style style) {}

    /** Rows named in fewer paragraphs are left out of the report: a name used twice is no evidence of a split. */
    static final int REPORTED_MIN = 3;

    private final List<Row> rows;
    private final int paragraphs;
    private final int dash;
    private final int quotes;

    RenderingTally(final List<Row> rows, final int paragraphs, final int dash, final int quotes) {
        this.rows = List.copyOf(rows);
        this.paragraphs = paragraphs;
        this.dash = dash;
        this.quotes = quotes;
    }

    /**
     * Counts every row of the book's glossary over its decided body paragraphs, the person's edits included.
     *
     * @param book the non-null book, whose brief, body units and glossary are read
     * @param records the non-null stored records
     * @return the tally, one row per glossary row in glossary order; empty when the target language is not chosen
     */
    public static RenderingTally of(final MarkList.Book book, final List<SegmentRecord> records) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(records, "records");
        final String language = book.brief().targetLanguage();
        if (language == null) {
            log.debug("Rendering tally skipped: no target language");
            return new RenderingTally(List.of(), 0, 0, 0);
        }
        final List<Paragraph> paragraphs = paragraphs(book, records, language);
        final RenderingBases bases = new RenderingBases(
                language,
                learner(book, language, paragraphs),
                book.glossary(),
                NameSpelling.lowerCaseWords(
                        paragraphs.stream().map(Paragraph::target).toList()));
        final List<Row> rows = book.glossary().stream()
                .map(entry -> rowOf(entry, paragraphs, bases.finder(entry), language))
                .toList();
        final int dash = styled(paragraphs, Style.DASH);
        final int quotes = styled(paragraphs, Style.QUOTES);
        log.debug(
                "Rendering tally language={} paragraphs={} rows={} rendered rows={} dash={} quotes={}",
                language,
                paragraphs.size(),
                rows.size(),
                rows.stream().filter(row -> !row.groups().isEmpty()).count(),
                dash,
                quotes);
        return new RenderingTally(rows, paragraphs.size(), dash, quotes);
    }

    /** {@return the rows, in glossary order; never null} */
    public List<Row> rows() {
        return rows;
    }

    /** {@return how many decided body paragraphs were counted; 0 when the project holds none} */
    public int paragraphs() {
        return paragraphs;
    }

    /**
     * The rendering report of these counts (design D19).
     *
     * @param fixedParagraphs the paragraphs whose spelling the consistency pass replaced; 0 for a recount outside a run
     * @param notFixedParagraphs the paragraphs whose spelling it could not replace; 0 for a recount outside a run
     * @return the report; never null
     */
    public RenderingReport report(final int fixedParagraphs, final int notFixedParagraphs) {
        final List<RenderingReport.Row> reported = rows.stream()
                .filter(row -> row.named() >= REPORTED_MIN)
                .map(RenderingTally::reportRow)
                .toList();
        log.debug(
                "Rendering report rows={} of {} dash={} quotes={} fixed={} notFixed={}",
                reported.size(),
                rows.size(),
                dash,
                quotes,
                fixedParagraphs,
                notFixedParagraphs);
        return new RenderingReport(reported, dash, quotes, fixedParagraphs, notFixedParagraphs);
    }

    // The state is what a reader sees, one state per count of rendering groups; the pinning rule plays no part.
    private static RenderingReport.Row reportRow(final Row row) {
        final List<RenderingReport.Rendering> renderings = row.groups().stream()
                .map(group -> new RenderingReport.Rendering(group.base(), group.paragraphs()))
                .toList();
        final RenderingReport.State state =
                switch (renderings.size()) {
                    case 0 -> RenderingReport.State.NONE;
                    case 1 -> RenderingReport.State.AGREED;
                    default -> RenderingReport.State.SPLIT;
                };
        log.trace("Rendering report row term={} named={} state={}", row.entry().term(), row.named(), state);
        return new RenderingReport.Row(row.entry().term(), row.entry().type(), row.named(), renderings, state);
    }

    private static int styled(final List<Paragraph> paragraphs, final Style style) {
        return (int) paragraphs.stream()
                .filter(paragraph -> paragraph.style() == style)
                .count();
    }

    // The story paragraphs the stage reads, with the person's edit where there is one: the edits count too.
    private static List<Paragraph> paragraphs(
            final MarkList.Book book, final List<SegmentRecord> records, final String language) {
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final Set<SegmentKind> kept = book.brief().alsoTranslate().keptKinds();
        final List<Paragraph> paragraphs = new ArrayList<>();
        for (final Segment segment : MarkList.storySegments(book.document())) {
            final SegmentRecord record = byId.get(segment.id());
            if (record != null && MarkList.isListed(record, kept)) {
                final String target = Objects.requireNonNull(MarkList.maskedTarget(record), "target");
                paragraphs.add(new Paragraph(
                        segment.id(),
                        DisplayText.of(segment.masked()),
                        DisplayText.of(target),
                        DialogueStyle.styleOf(target, segment.masked(), language)));
            }
        }
        log.debug("Rendering tally reads {} of {} stored records", paragraphs.size(), records.size());
        return paragraphs;
    }

    // The run's learner is not reachable here, so the tally learns its own over the same paragraphs it counts.
    private static CooccurrenceLearner learner(
            final MarkList.Book book, final String language, final List<Paragraph> paragraphs) {
        final CooccurrenceLearner learner = new CooccurrenceLearner(
                LanguageRules.bundled().obliqueEndings(language), book.brief().sourceLanguage(), language);
        book.glossary().stream().filter(RenderingBases::isOneWordName).forEach(entry -> {
            if (entry.type() == TermType.TITLE) {
                learner.trackTitle(entry.term());
            } else {
                learner.trackName(entry.term());
            }
        });
        paragraphs.forEach(paragraph -> learner.observe(paragraph.source(), paragraph.target()));
        return learner;
    }

    private static Row rowOf(
            final GlossaryEntry entry,
            final List<Paragraph> paragraphs,
            final Function<String, Set<String>> finder,
            final String language) {
        final Map<String, List<String>> byBase = new LinkedHashMap<>();
        final Set<String> written = new HashSet<>();
        int named = 0;
        int rendered = 0;
        for (final Paragraph paragraph : paragraphs) {
            if (TermMatch.occursIn(entry.names(), paragraph.source())) {
                named++;
                final Set<String> found = finder.apply(paragraph.target());
                rendered += found.isEmpty() ? 0 : 1;
                found.forEach(base -> {
                    byBase.computeIfAbsent(base, any -> new ArrayList<>()).add(paragraph.id());
                    if (TermMatch.occursIn(base, paragraph.target())) {
                        written.add(base);
                    }
                });
            }
        }
        final List<Group> groups = groupsOf(byBase, written, language);
        log.debug(
                "Rendering tally row type={} named={} rendered={} groups={}",
                entry.type(),
                named,
                rendered,
                groups.size());
        return new Row(entry, named, rendered, groups);
    }

    // Most paragraphs first; the sort is stable, so a tie keeps the order the book first used the spellings.
    private static List<Group> groupsOf(
            final Map<String, List<String>> byBase, final Set<String> written, final String language) {
        final List<Group> groups = byBase.entrySet().stream()
                .map(base -> new Group(
                        base.getKey(),
                        base.getValue(),
                        written.contains(base.getKey()) && isDictionaryForm(base.getKey(), language)))
                .sorted(Comparator.comparingInt(Group::paragraphs).reversed())
                .toList();
        if (log.isTraceEnabled()) {
            log.trace(
                    "Rendering tally groups {}",
                    groups.stream()
                            .map(group ->
                                    group.base() + " " + group.paragraphs() + (group.pinnable() ? "" : " unpinnable"))
                            .toList());
        }
        return groups;
    }

    // A language with no table reads every word as its own dictionary form.
    private static boolean isDictionaryForm(final String base, final String language) {
        return NameForms.declensions(base, language).stream().anyMatch(NameForms.Declension::nominative);
    }
}
