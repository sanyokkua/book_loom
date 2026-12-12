package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.checks.NameSpelling;
import ua.bookloom.pipeline.glossary.NameForms;
import ua.bookloom.pipeline.glossary.StopWords;
import ua.bookloom.pipeline.lexicon.CooccurrenceLearner;
import ua.bookloom.pipeline.lexicon.TermMatch;
import ua.bookloom.pipeline.prompt.LanguageRules;
import ua.bookloom.pipeline.qa.TextSimilarity;

/**
 * Which base spelling each word of a target belongs to, for one row of {@link RenderingTally}. The fold (doubled
 * letters collapsed, voicing pairs merged) only finds the words that may belong to the row; it never merges two
 * spellings: {@code Бренз} and {@code Бренс} fold alike and are two groups, while {@code Бренз}, {@code Бренза} and
 * {@code Брензу} are one, because the forms table of {@code Бренз} holds all three.
 */
@Slf4j
final class RenderingBases {

    /**
     * How near, after the fold, a learned rendering must be to the row's spelling to be counted as a rival spelling of
     * it rather than another word: one letter in four ({@code Гейл} and {@code Хейл}, {@code Велк} and {@code Вельк}).
     * A starting value, confirmed on whole books by task 5.8.
     */
    static final double NEAR = 0.75;

    /** How many letters at a base's end hold the vowel a fleeting-vowel case drops: the two before the last letter. */
    private static final int FLEETING_SPAN = 3;

    private static final Pattern WORD = Pattern.compile("\\p{L}[\\p{L}\\p{M}'’ʼ-]*");
    // OTHER is a name the Names step never classified (the scan's default kind); the run's learner tracks it too.
    private static final Set<TermType> NAME_TYPES =
            Set.of(TermType.CHARACTER, TermType.PLACE, TermType.TITLE, TermType.OTHER);

    private final String language;
    private final List<String> pairs;
    private final CooccurrenceLearner learner;
    private final Map<String, String> targets = new HashMap<>();
    private final Map<String, String> leaders;
    private final Set<String> lowerCase;
    private final Set<String> stopWords;

    RenderingBases(
            final String language,
            final CooccurrenceLearner learner,
            final List<GlossaryEntry> glossary,
            final Set<String> lowerCase) {
        this.language = Objects.requireNonNull(language, "language");
        this.pairs = LanguageRules.bundled().voicingPairs(language);
        this.learner = Objects.requireNonNull(learner, "learner");
        this.lowerCase = Set.copyOf(lowerCase);
        this.stopWords = StopWords.of(language);
        glossary.stream()
                .filter(entry -> !isBlank(entry.target()))
                .forEach(entry -> targets.put(
                        entry.id(),
                        Objects.requireNonNull(entry.target(), "target").strip()));
        // Two rounds: the second refuses a word another row's leader of the first round already claims.
        this.leaders = leaders(glossary, leaders(glossary, Map.of()));
    }

    /**
     * Whether a row is a one-word character, place, title or not-yet-classified (other) name: the rows whose spellings are learned and searched.
     *
     * @param entry the non-null row
     * @return {@code true} if its term is one word of those kinds, {@code false} otherwise
     */
    static boolean isOneWordName(final GlossaryEntry entry) {
        return NAME_TYPES.contains(entry.type()) && entry.term().strip().chars().noneMatch(Character::isWhitespace);
    }

    /**
     * The base spellings of a row each target text holds.
     *
     * @param entry the non-null row
     * @return from a target's display text to the base spellings found in it; never null, empty when none
     */
    Function<String, Set<String>> finder(final GlossaryEntry entry) {
        final @Nullable String target = isBlank(entry.target()) ? null : entry.target();
        if (!isOneWordName(entry)) {
            // shortcut: report only, near spellings are not searched; upgrade if 5.8 shows term splits matter
            log.debug("Rendering bases type={}: the row's own target only", entry.type());
            return target == null ? text -> Set.of() : text -> exactIn(target, text);
        }
        final List<String> candidates = freeCandidates(entry, leaders);
        final @Nullable String leader = leaders.get(entry.id());
        final @Nullable String anchor = target == null ? leader : target.strip();
        if (anchor == null) {
            log.debug("Rendering bases type={}: no target and no gated leader", entry.type());
            return text -> Set.of();
        }
        final Set<String> bases = new LinkedHashSet<>();
        bases.add(anchor);
        final Map<String, String> caseForms = new HashMap<>();
        addLearned(entry, anchor, leader, candidates, bases, caseForms);
        log.debug(
                "Rendering bases type={} candidates={} bases={} caseForms={}",
                entry.type(),
                candidates.size(),
                bases.size(),
                caseForms.size());
        log.trace("Rendering bases {} → {} caseForms={}", entry.term(), bases, caseForms);
        final Spellings spellings = new Spellings(entry, bases, caseForms);
        return spellings::basesIn;
    }

    private void addLearned(
            final GlossaryEntry entry,
            final String anchor,
            @Nullable final String leader,
            final List<String> candidates,
            final Set<String> bases,
            final Map<String, String> caseForms) {
        if (leader != null) {
            addLeader(entry, anchor, leader, bases, caseForms);
        }
        candidates.stream()
                .filter(candidate -> isNear(candidate, anchor))
                .forEach(candidate -> addSpelling(entry, candidate, bases, caseForms));
    }

    // A leader far from a target the row already holds (a rule's, the person's or an earlier pin) is another word the
    // source's sentences carry (браслет beside герцог), never a spelling to sweep; only an open row may take it.
    private void addLeader(
            final GlossaryEntry entry,
            final String anchor,
            final String leader,
            final Set<String> bases,
            final Map<String, String> caseForms) {
        if (caseOf(entry, leader, bases).isEmpty() && !RenderingAgreement.isOpen(entry) && !isNear(leader, anchor)) {
            log.debug("Rendering bases type={}: a leader far from the held target is no base", entry.type());
            log.trace("Rendering bases {}: leader {} far from {}", entry.term(), leader, anchor);
            return;
        }
        addSpelling(entry, leader, bases, caseForms);
    }

    // A learned word that is a case of a base counts with that base, as the word itself only: its own forms could be
    // another row's words (the forms of пана hold пані).
    private void addSpelling(
            final GlossaryEntry entry,
            final String word,
            final Set<String> bases,
            final Map<String, String> caseForms) {
        final Optional<String> base = caseOf(entry, word, bases);
        log.debug("Rendering bases type={}: a learned word is a case form={}", entry.type(), base.isPresent());
        if (base.isPresent()) {
            caseForms.putIfAbsent(word.toLowerCase(Locale.ROOT), base.get());
        } else {
            bases.add(word);
        }
    }

    // A case of a base: a form its table generates, or a word a reading of which gives the base back (майстра reads as
    // a case of майстр, the base with the vowel of its last syllable dropped, which no table generates). A shared stem
    // is never enough (Ізабела beside Ізабель, старого beside старець). A word that folds like the base is a second
    // spelling of it (Бренс beside Бренз), never a case.
    private Optional<String> caseOf(final GlossaryEntry entry, final String word, final Set<String> bases) {
        final String lower = word.toLowerCase(Locale.ROOT);
        return bases.stream()
                .filter(base -> !fold(base).equals(fold(word)))
                .filter(base -> isFormOf(entry, lower, base) || readsAsCaseOf(word, base))
                .findFirst();
    }

    private boolean isFormOf(final GlossaryEntry entry, final String lower, final String base) {
        return NameForms.forms(base, entry.gender(), language).all().stream()
                .anyMatch(form -> form.toLowerCase(Locale.ROOT).equals(lower));
    }

    private boolean readsAsCaseOf(final String word, final String base) {
        return NameForms.declensions(word, language).stream()
                .map(NameForms.Declension::lemma)
                .anyMatch(lemma -> fold(lemma).equals(fold(base)) || dropsFleetingVowel(lemma, base));
    }

    // Whether the lemma is the base with one letter of its last syllable dropped: one of the two letters before the
    // base's last letter, so a dropped final soft sign (Ізабел of Ізабель) never counts.
    static boolean dropsFleetingVowel(final String lemma, final String base) {
        final String shorter = lemma.toLowerCase(Locale.ROOT);
        final String longer = base.toLowerCase(Locale.ROOT);
        if (longer.length() != shorter.length() + 1) {
            return false;
        }
        for (int at = Math.max(0, longer.length() - FLEETING_SPAN); at < longer.length() - 1; at++) {
            if ((longer.substring(0, at) + longer.substring(at + 1)).equals(shorter)) {
                return true;
            }
        }
        return false;
    }

    // The rendering the book mostly uses for each one-word name: the learner's gated leader, the words other rows hold
    // or claim excluded. A leader held back only by its own near spellings (Велк beside Вельк) is still the leader:
    // those are what the tally counts, not a rival name.
    private Map<String, String> leaders(final List<GlossaryEntry> glossary, final Map<String, String> claimed) {
        final Map<String, String> found = new HashMap<>();
        glossary.stream().filter(RenderingBases::isOneWordName).forEach(entry -> {
            final List<String> taken = takenBy(entry, claimed);
            learner.established(entry.term(), taken)
                    .or(() -> splitLeader(entry, claimed, taken))
                    .map(CooccurrenceLearner.Learned::rendering)
                    .filter(rendering -> !stopWords.contains(rendering.toLowerCase(Locale.ROOT)))
                    .ifPresent(rendering -> found.put(entry.id(), rendering));
        });
        log.debug("Rendering bases: {} gated leaders", found.size());
        return Map.copyOf(found);
    }

    private Optional<CooccurrenceLearner.Learned> splitLeader(
            final GlossaryEntry entry, final Map<String, String> claimed, final List<String> taken) {
        final List<String> candidates = freeCandidates(entry, claimed);
        if (candidates.isEmpty()) {
            return Optional.empty();
        }
        final String first = candidates.getFirst();
        final String stem = CooccurrenceLearner.stemOf(first);
        final List<String> withoutNear = new ArrayList<>(taken);
        candidates.stream()
                .filter(other -> !CooccurrenceLearner.stemOf(other).equals(stem) && isNear(other, first))
                .forEach(withoutNear::add);
        if (withoutNear.size() == taken.size()) {
            return Optional.empty();
        }
        log.debug("Rendering bases: gate re-read without {} near spellings", withoutNear.size() - taken.size());
        return learner.established(entry.term(), withoutNear);
    }

    // The stored targets and the claimed leaders of every other row.
    private List<String> takenBy(final GlossaryEntry entry, final Map<String, String> claimed) {
        final List<String> taken = new ArrayList<>();
        targets.forEach((id, word) -> addOther(taken, id, word, entry));
        claimed.forEach((id, word) -> addOther(taken, id, word, entry));
        return taken;
    }

    private static void addOther(
            final List<String> taken, final String id, final String word, final GlossaryEntry entry) {
        if (!id.equals(entry.id())) {
            taken.add(word);
        }
    }

    private List<String> freeCandidates(final GlossaryEntry entry, final Map<String, String> claimed) {
        final Set<String> takenStems = new HashSet<>();
        takenBy(entry, claimed).forEach(word -> takenStems.add(CooccurrenceLearner.stemOf(word)));
        return learner.candidates(entry.term()).stream()
                .map(CooccurrenceLearner.Learned::rendering)
                .filter(rendering -> !takenStems.contains(CooccurrenceLearner.stemOf(rendering)))
                .filter(rendering -> !stopWords.contains(rendering.toLowerCase(Locale.ROOT)))
                .toList();
    }

    private static Set<String> exactIn(final String target, final String text) {
        return TermMatch.occursIn(target, text) ? Set.of(target) : Set.of();
    }

    private boolean isNear(final String candidate, final String anchor) {
        return TextSimilarity.similarity(fold(candidate), fold(anchor)) >= NEAR;
    }

    private String fold(final String word) {
        return NameSpelling.fold(word, pairs);
    }

    private static boolean isBlank(@Nullable final String text) {
        return text == null || text.isBlank();
    }

    /**
     * The forms of one row's known bases, the learned words that are cases of them, and the rule that gives an unknown
     * fold-equal word its own base.
     */
    private final class Spellings {

        private final Map<String, String> formToBase = new HashMap<>();
        private final Set<String> foldedForms = new HashSet<>();
        private final Set<String> baseFolds = new HashSet<>();
        private final boolean discovers;

        Spellings(final GlossaryEntry entry, final Set<String> bases, final Map<String, String> caseForms) {
            this.discovers = entry.type() != TermType.TITLE;
            bases.forEach(base -> {
                baseFolds.add(fold(base));
                NameForms.forms(base, entry.gender(), language).all().forEach(form -> {
                    formToBase.putIfAbsent(form.toLowerCase(Locale.ROOT), base);
                    foldedForms.add(fold(form));
                });
            });
            caseForms.forEach(formToBase::putIfAbsent);
        }

        Set<String> basesIn(final String text) {
            final Set<String> found = new LinkedHashSet<>();
            final Matcher words = WORD.matcher(text);
            while (words.find()) {
                final @Nullable String base = baseOf(words.group());
                if (base != null) {
                    found.add(base);
                }
            }
            return found;
        }

        private @Nullable String baseOf(final String word) {
            final String known = formToBase.get(word.toLowerCase(Locale.ROOT));
            if (known != null
                    || !discovers
                    || !NameSpelling.CAPITALISED.matcher(word).matches()) {
                return known;
            }
            return discover(word);
        }

        // A capitalised word that folds like a known form and is no common word is another spelling of the name; its
        // base is the nominative whose fold is a known base's, else the word itself.
        private @Nullable String discover(final String word) {
            if (!foldedForms.contains(fold(word)) || NameSpelling.isCommonWord(word, language, lowerCase)) {
                return null;
            }
            final String base = NameForms.declensions(word, language).stream()
                    .map(NameForms.Declension::lemma)
                    .filter(lemma -> baseFolds.contains(fold(lemma)))
                    .findFirst()
                    .orElse(word);
            log.trace("Rendering bases: {} is a spelling of base {}", word, base);
            return base;
        }
    }
}
