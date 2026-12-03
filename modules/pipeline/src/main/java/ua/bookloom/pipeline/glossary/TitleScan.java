package ua.bookloom.pipeline.glossary;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.index.BookIndex;
import ua.bookloom.pipeline.index.Occurrences;
import ua.bookloom.pipeline.prompt.TitleRenderings;
import ua.bookloom.util.text.GlossaryKeys;

/**
 * The scan's title half: the forms of address ({@code mr}, {@code sir}) of the source language's bundled list that the
 * book uses often enough become ordinary glossary rows, so the request lists them by their word (design D16).
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TitleScan {

    /**
     * How often a listed title must occur before it is proposed. Two uses can be chance, and a book that writes a
     * form of address three times is one whose renderings can drift (design D16).
     */
    static final int MIN_COUNT = 3;

    /**
     * The name proposals followed by the title rows the book earns.
     *
     * @param projectId the project whose removal memory is read; never null
     * @param index the project's book index; never null
     * @param ordinals the ordinals of the segments to read; never null
     * @param sourceLanguage the book's language tag choosing the title list; null proposes no title
     * @param targetLanguage the target language tag giving the renderings; null leaves every target empty
     * @param glossary where the held rows and removals are read; nothing is written
     * @param names the scan's own name proposals; a name with a title's key is dropped for the title row
     * @return the names kept, then the new title rows, most used first; or a read's error
     */
    static Result<List<GlossaryEntry>> addTo(
            final String projectId,
            final BookIndex index,
            final List<Integer> ordinals,
            @Nullable final String sourceLanguage,
            @Nullable final String targetLanguage,
            final GlossaryRepository glossary,
            final List<GlossaryEntry> names) {
        Objects.requireNonNull(projectId, "projectId");
        log.debug("Title scan project={} source={} target={}", projectId, sourceLanguage, targetLanguage);
        if (sourceLanguage == null) {
            log.debug("Title scan skipped project={}: no source language", projectId);
            return Result.ok(names);
        }
        return glossary.all(projectId)
                .flatMap(held ->
                        propose(projectId, index, ordinals, sourceLanguage, targetLanguage, glossary, held, names));
    }

    private static Result<List<GlossaryEntry>> propose(
            final String projectId,
            final BookIndex index,
            final List<Integer> ordinals,
            final String sourceLanguage,
            @Nullable final String targetLanguage,
            final GlossaryRepository glossary,
            final List<GlossaryEntry> held,
            final List<GlossaryEntry> names) {
        final TitleRenderings renderings = TitleRenderings.forPair(sourceLanguage, targetLanguage);
        final Set<String> heldKeys = keysOf(held);
        final List<GlossaryEntry> titles = new ArrayList<>();
        for (final String title : frequent(index, ordinals, sourceLanguage)) {
            final Result<Boolean> skipped = isSkipped(projectId, title, heldKeys, glossary);
            if (skipped.isErr()) {
                return Result.err(Objects.requireNonNull(skipped.error(), "error"));
            }
            if (Boolean.TRUE.equals(skipped.data())) {
                continue;
            }
            titles.add(rowOf(projectId, title, renderings));
        }
        final Set<String> titleKeys = keysOf(titles);
        final List<GlossaryEntry> kept =
                names.stream().filter(name -> keptAgainst(name, titleKeys)).toList();
        log.debug(
                "Title scan project={}: {} titles proposed, {} name proposals kept",
                projectId,
                titles.size(),
                kept.size());
        final List<GlossaryEntry> all = new ArrayList<>(kept);
        all.addAll(titles);
        return Result.ok(all);
    }

    private static Result<Boolean> isSkipped(
            final String projectId, final String title, final Set<String> heldKeys, final GlossaryRepository glossary) {
        if (heldKeys.contains(GlossaryKeys.of(title))) {
            log.debug("Title {} skipped: the glossary holds it", title);
            return Result.ok(true);
        }
        final Result<Boolean> removed = glossary.wasRemoved(projectId, title);
        if (removed.isOk() && Boolean.TRUE.equals(removed.data())) {
            log.debug("Title {} skipped: the person removed it", title);
        }
        return removed;
    }

    private static boolean keptAgainst(final GlossaryEntry name, final Set<String> titleKeys) {
        final boolean clash = keysOf(List.of(name)).stream().anyMatch(titleKeys::contains);
        if (clash) {
            log.debug("Name proposal {} dropped: it is a title row", name.term());
        }
        return !clash;
    }

    // Lower-case titles used at least MIN_COUNT times, most used first, a tie in the order the book first used them.
    private static List<String> frequent(
            final BookIndex index, final List<Integer> ordinals, final String sourceLanguage) {
        final Set<String> titles = StopWords.titles(sourceLanguage);
        final Map<String, Integer> counts = new LinkedHashMap<>();
        for (final Occurrences.Read read : index.scanReads(ordinals, sourceLanguage)) {
            for (final Occurrences.Word word : read.words()) {
                if (titles.contains(word.key())) {
                    counts.merge(word.key(), 1, Integer::sum);
                }
            }
        }
        counts.forEach((title, count) -> log.trace("Title {} x{}", title, count));
        return counts.entrySet().stream()
                .filter(count -> count.getValue() >= MIN_COUNT)
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .toList();
    }

    private static GlossaryEntry rowOf(final String projectId, final String title, final TitleRenderings renderings) {
        final String target = renderings.render(title).orElse(null);
        final GlossaryEntry base = GlossaryEntry.of(
                GlossaryIds.of(projectId, title), projectId, title, target, TermType.TITLE, Gender.UNKNOWN, false);
        return new GlossaryEntry(
                base.id(),
                base.projectId(),
                base.term(),
                base.forms(),
                base.lemmaInferred(),
                base.target(),
                base.targetState(),
                target == null ? null : Origin.RULE,
                base.type(),
                base.placeKind(),
                Origin.RULE,
                base.gender(),
                base.genderOrigin(),
                base.noGenderEvidence(),
                base.meaning(),
                base.meaningChoice(),
                base.knowledge(),
                base.unsureMentions());
    }

    private static Set<String> keysOf(final List<GlossaryEntry> entries) {
        final Set<String> keys = new HashSet<>();
        entries.forEach(entry -> {
            keys.add(GlossaryKeys.of(entry.term()));
            entry.forms().forEach(form -> keys.add(GlossaryKeys.of(form)));
        });
        return keys;
    }
}
