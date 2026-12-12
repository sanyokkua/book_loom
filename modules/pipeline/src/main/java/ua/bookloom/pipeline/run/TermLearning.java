package ua.bookloom.pipeline.run;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.Tokens;
import ua.bookloom.pipeline.glossary.StopWords;
import ua.bookloom.pipeline.glossary.TargetText;
import ua.bookloom.pipeline.lexicon.CooccurrenceLearner;
import ua.bookloom.pipeline.lexicon.TermMatch;
import ua.bookloom.pipeline.prompt.LanguageRules;

/**
 * Teaches a glossary name without a target the spelling the run has already decided: the translated pairs of a chunk
 * are counted by the {@link CooccurrenceLearner} once the chunk is stored, and a name whose spelling the counts
 * establish gets it as a suggestion. A pair is counted only after its record is committed, so a stop never leaves a
 * count for a decision that was not kept; a run that continues over stored decisions replays them first, which gives
 * the same counts. A word the glossary holds as a name's target or a function word of the target language
 * ({@code коли}) is never a spelling. A suggestion is a hint, so a store that cannot be read or written is logged and
 * skipped.
 *
 * <p>Used from the job thread only.
 */
@Slf4j
final class TermLearning {

    private static final Pattern NON_LETTERS = Pattern.compile("[^\\p{L}\\p{M}'’ʼ-]+");

    /** A decided pair, tokens removed. */
    record Pair(String source, String target) {}

    private final CooccurrenceLearner learner;
    private final @Nullable String analysisLanguage;
    private final @Nullable String targetLanguage;
    private final SegmentRepository segments;
    private final GlossaryRepository glossary;
    private final String projectId;
    private final Set<String> stopWords;
    private final List<Pair> held = new ArrayList<>();

    TermLearning(final RunStores stores, final String projectId) {
        this(stores, projectId, null, null);
    }

    /** Learns with the languages' data: the target's oblique endings choose the dictionary form. */
    TermLearning(
            final RunStores stores,
            final String projectId,
            final @Nullable String analysisLanguage,
            final @Nullable String targetLanguage) {
        Objects.requireNonNull(stores, "stores");
        this.analysisLanguage = analysisLanguage;
        this.targetLanguage = targetLanguage;
        this.learner = new CooccurrenceLearner(
                targetLanguage == null ? List.of() : LanguageRules.bundled().obliqueEndings(targetLanguage),
                analysisLanguage,
                targetLanguage);
        this.segments = stores.segments();
        this.glossary = stores.glossary();
        this.projectId = Objects.requireNonNull(projectId, "projectId");
        this.stopWords = StopWords.bundled(targetLanguage).orElse(Set.of());
    }

    /**
     * The pair a decided record teaches: an accepted machine draft, repaired or not. A segment kept verbatim, a
     * flagged one, a memory reuse and the person's own edit teach nothing — a reuse would count one passage twice.
     */
    static Optional<Pair> pairOf(final Segment segment, final SegmentRecord record) {
        final String target = record.machineTarget();
        final boolean drafted = record.path() == SegmentPath.DRAFT || record.path() == SegmentPath.REPAIRED;
        if (record.status() != SegmentStatus.ACCEPTED || !drafted || target == null) {
            return Optional.empty();
        }
        final Pair pair = new Pair(Tokens.replace(segment.masked(), " "), Tokens.replace(target, " "));
        return pair.target().isBlank() ? Optional.empty() : Optional.of(pair);
    }

    /** Holds the pair of a decision until its chunk is stored. */
    void decided(final Segment segment, final SegmentRecord record) {
        pairOf(segment, record).ifPresent(held::add);
    }

    /** Counts the held pairs, now that their records are stored, and suggests what they establish. */
    void committed() {
        final List<Pair> stored = List.copyOf(held);
        held.clear();
        log.debug("Learning from a stored chunk project={} pairs={}", projectId, stored.size());
        learn(stored, false);
    }

    /**
     * Rebuilds the counts from the decisions stored before this run, and learns for every unnamed name, so a run
     * that continues learns what a run that never stopped would have.
     *
     * @param decided the book's segments that were decided before this run, in document order
     */
    void replay(final List<Segment> decided) {
        Objects.requireNonNull(decided, "decided");
        held.clear();
        final List<SegmentRecord> records = segments.all(projectId).data();
        if (records == null) {
            log.warn("Replay skipped project={}: the stored decisions could not be read", projectId);
            return;
        }
        final Map<String, SegmentRecord> byId =
                records.stream().collect(Collectors.toMap(SegmentRecord::segmentId, record -> record, (a, b) -> b));
        final List<Pair> stored = decided.stream()
                .flatMap(segment ->
                        Optional.ofNullable(byId.get(segment.id())).flatMap(record -> pairOf(segment, record)).stream())
                .toList();
        log.debug(
                "Replaying stored decisions project={} decided={} pairs={}", projectId, decided.size(), stored.size());
        learn(stored, true);
    }

    private void learn(final List<Pair> pairs, final boolean everyTerm) {
        final List<GlossaryEntry> names = glossary.all(projectId).data();
        if (names == null) {
            log.warn("Term learning skipped project={}: the glossary could not be read", projectId);
            return;
        }
        final List<GlossaryEntry> unnamed =
                names.stream().filter(TermLearning::lacksSpelling).toList();
        unnamed.forEach(entry -> learner.trackName(entry.term()));
        StopWords.titles(analysisLanguage).forEach(learner::trackTitle);
        pairs.forEach(pair -> learner.observe(pair.source(), pair.target()));
        final Set<String> excluded = new HashSet<>(wordsOf(names));
        excluded.addAll(stopWords);
        excluded.addAll(titleRenderings(excluded));
        log.debug("Term learning done project={} unnamed={}", projectId, unnamed.size());
        learnSpellings(unnamed, excluded, everyTerm ? null : pairs);
    }

    // A form of address written before names (Ms -> Міс) keeps company with each of them, so its rendering is never a
    // name's spelling.
    private Set<String> titleRenderings(final Set<String> excluded) {
        final Set<String> titles = StopWords.titles(analysisLanguage);
        final Set<String> renderings = titles.stream()
                .flatMap(title -> learner.established(title, excluded).stream())
                .map(CooccurrenceLearner.Learned::rendering)
                .collect(Collectors.toSet());
        log.debug("Title renderings kept out of name spellings project={} count={}", projectId, renderings.size());
        return renderings;
    }

    // A glossary name with no target gets, once the book has used one spelling for it, that spelling as a suggestion
    // the person can change; the first spelling wins, and a target already there — the person's or the model's — is
    // never replaced.
    private void learnSpellings(
            final List<GlossaryEntry> unnamed, final Set<String> excluded, final @Nullable List<Pair> pairs) {
        for (final GlossaryEntry entry : unnamed) {
            if (pairs == null || named(List.of(entry.term()), pairs)) {
                learner.established(entry.term(), excluded).ifPresent(found -> suggest(entry, found));
            }
        }
    }

    // One atomic step against the entry as it is now: a person's edit made on another thread meanwhile is never lost.
    private void suggest(final GlossaryEntry entry, final CooccurrenceLearner.Learned found) {
        final String spelling = Objects.requireNonNull(TargetText.clean(found.rendering(), targetLanguage), "spelling");
        final Result<Optional<GlossaryEntry>> stored = glossary.update(
                projectId,
                entry.term(),
                current -> lacksSpelling(current) && !spelling.isBlank()
                        ? current.withSuggestedTarget(spelling)
                        : current);
        if (stored.isErr()) {
            log.warn("A learned spelling could not be stored project={}", projectId);
            return;
        }
        log.debug("Learned spelling of a name set project={} support={}", projectId, found.support());
        log.trace("Learned spelling of {} is {}", entry.term(), found.rendering());
    }

    private static boolean lacksSpelling(final GlossaryEntry entry) {
        final boolean oneWord = entry.term().strip().indexOf(' ') < 0;
        final boolean aName = entry.type() == TermType.CHARACTER || entry.type() == TermType.PLACE;
        return aName
                && oneWord
                && !entry.locked()
                && (entry.target() == null || entry.target().isBlank());
    }

    private static boolean named(final List<String> forms, final List<Pair> pairs) {
        return pairs.stream().anyMatch(pair -> TermMatch.occursIn(forms, pair.source()));
    }

    private static Set<String> wordsOf(final List<GlossaryEntry> entries) {
        return entries.stream()
                .map(GlossaryEntry::target)
                .filter(Objects::nonNull)
                .flatMap(target -> NON_LETTERS.splitAsStream(target.toLowerCase(Locale.ROOT)))
                .filter(word -> !word.isEmpty())
                .collect(Collectors.toSet());
    }
}
