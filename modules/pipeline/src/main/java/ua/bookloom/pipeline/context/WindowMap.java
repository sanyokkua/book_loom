package ua.bookloom.pipeline.context;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.Tokens;
import ua.bookloom.pipeline.glossary.NameForms;
import ua.bookloom.pipeline.lexicon.TermMatch;
import ua.bookloom.pipeline.memory.ProtectedMask;
import ua.bookloom.pipeline.memory.ProtectedSpan;
import ua.bookloom.pipeline.memory.TermFacts;
import ua.bookloom.pipeline.qa.CheckName;
import ua.bookloom.pipeline.qa.LockedRendering;

/**
 * Chooses the map lines of one call from its window alone (design D8): an entry is sent only when its base form, a
 * recorded form or — on the target side of a proofread — a form its target generates occurs in the window, so a draft
 * and its repair see the same names and nothing from elsewhere in the book. A large glossary would drown a short
 * passage, and a name that is not in the passage invites the model to put it there.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WindowMap {

    // Texts are joined with a blank line, so no name runs from one segment into the next.
    private static final String TARGET = "target";
    private static final String JOIN = "\n\n";

    /** One chosen line with where the window first names its entry and how often. */
    private record Placed(int at, String line, int occurrences, boolean kept) {}

    /** The glossary's share of one call's lines while they are chosen; used inside {@link #select} only. */
    // The terms the window does not name are collected and logged in one line: a line each, for every entry in every
    // window of a book, was a hundred thousand TRACE lines per proofread plan.
    private record Glossary(List<Placed> lines, Set<String> locked, List<Placed> suggested, List<String> leftOut) {}

    /** What one call reads its names from. */
    private record Texts(
            String sources, String targets, @Nullable String targetLanguage) {}

    /**
     * The map lines of one call.
     *
     * @param window the non-null window whose source text decides what is present
     * @param targets the non-null current translations of the focus a proofread also reads; empty for a draft or a
     *     repair
     * @param map the non-null book map
     * @param masks the non-null masks of the focus items, whose tokens a locked entry is listed by
     * @param targetLanguage the target language tag the target forms are generated in, or null when unknown
     * @return the lines; never null, {@link MapLines#NONE}-equal when the window names nothing on the map
     */
    public static MapLines select(
            final Window window,
            final List<String> targets,
            final BookMap map,
            final List<ProtectedMask> masks,
            @Nullable final String targetLanguage) {
        return MapLines.of(selectCounted(window, targets, map, masks, targetLanguage));
    }

    /**
     * The map lines of one call with how often the window names each and whether it may be dropped, read as
     * {@link #select} reads them.
     *
     * @param window the non-null window whose source text decides what is present
     * @param targets the non-null current translations of the focus a proofread also reads; empty otherwise
     * @param map the non-null book map
     * @param masks the non-null masks of the focus items, whose tokens a locked entry is listed by
     * @param targetLanguage the target language tag the target forms are generated in, or null when unknown
     * @return the entries, the glossary's first, then the locked and the suggested, each in the order the window names
     *     them; never null, empty when the window names nothing on the map
     */
    public static List<MapEntry> selectCounted(
            final Window window,
            final List<String> targets,
            final BookMap map,
            final List<ProtectedMask> masks,
            @Nullable final String targetLanguage) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(targets, "targets");
        Objects.requireNonNull(map, "map");
        Objects.requireNonNull(masks, "masks");
        final Texts texts = new Texts(
                String.join(JOIN, window.visibleSources()),
                String.join(
                        JOIN,
                        targets.stream().map(text -> Tokens.replace(text, " ")).toList()),
                targetLanguage);
        final Glossary glossary = glossary(map, masks, texts);
        final List<MapEntry> entries = new ArrayList<>(ordered(MapEntry.Section.GLOSSARY, glossary.lines()));
        glossary.locked().forEach(line -> entries.add(new MapEntry(MapEntry.Section.LOCKED, line, 1, true)));
        entries.addAll(ordered(MapEntry.Section.SUGGESTED, glossary.suggested()));
        logLines(MapLines.of(entries), map);
        return List.copyOf(entries);
    }

    private static Glossary glossary(final BookMap map, final List<ProtectedMask> masks, final Texts texts) {
        final Glossary glossary =
                new Glossary(new ArrayList<>(), new LinkedHashSet<>(), new ArrayList<>(), new ArrayList<>());
        for (final GlossaryEntry entry : map.entries()) {
            if (entry.locked() && hasTarget(entry)) {
                glossary.locked().addAll(lockedLines(entry, masks));
            } else {
                place(glossary, entry, texts);
            }
        }
        log.trace(
                "Window map left out {} not named in the window: {}",
                glossary.leftOut().size(),
                glossary.leftOut());
        return glossary;
    }

    private static void place(final Glossary glossary, final GlossaryEntry entry, final Texts texts) {
        final int at = firstAt(entry, texts);
        if (at < 0) {
            glossary.leftOut().add(entry.term());
            return;
        }
        final int occurrences = Math.max(1, TermMatch.namedCount(entry.names(), texts.sources()));
        // A pinned name, and a character whose gender the line states, are never dropped to fit the window.
        final boolean kept = !entry.isSuggested() || statesGender(entry);
        (entry.isSuggested() ? glossary.suggested() : glossary.lines())
                .add(new Placed(at, lineOf(entry), occurrences, kept));
    }

    // Tokens are numbered per segment, so in a batch two items' ⟦g0⟧ differ: a line is prefixed with its item's id.
    private static List<String> lockedLines(final GlossaryEntry entry, final List<ProtectedMask> masks) {
        final boolean batch = masks.size() > 1;
        final String target = Objects.requireNonNull(entry.target(), TARGET);
        final String facts = TermFacts.of(entry.type(), entry.gender(), entry.genderOrigin());
        final List<String> lines = IntStream.range(0, masks.size())
                .boxed()
                .flatMap(index -> hiddenTokens(entry.term(), target, masks.get(index)).stream()
                        .map(token -> token + " → " + target + ", " + facts)
                        .map(line -> batch ? (index + 1) + ": " + line : line))
                .distinct()
                .toList();
        if (lines.isEmpty()) {
            log.trace("Window map left out locked {}: its token is not in the window", entry.term());
        }
        return lines;
    }

    // A locked entry is listed by each token it hides behind in the mask, none when the mask does not hide it.
    private static List<String> hiddenTokens(final String term, final String target, final ProtectedMask mask) {
        if (!mask.presentLocked().contains(new LockedRendering(term, target))) {
            return List.of();
        }
        return mask.spans().stream()
                .filter(span ->
                        span.check() == CheckName.LOCKED_TERM && span.restored().equals(target))
                .map(ProtectedSpan::token)
                .toList();
    }

    private static boolean hasTarget(final GlossaryEntry entry) {
        final String target = entry.target();
        return target != null && !target.isBlank();
    }

    // The source side by the entry's names; a proofread's target side by the forms its target generates.
    private static int firstAt(final GlossaryEntry entry, final Texts texts) {
        final int inSource = earliest(entry.names(), texts.sources());
        if (inSource >= 0 || texts.targets().isEmpty() || !hasTarget(entry)) {
            return inSource;
        }
        final String target = Objects.requireNonNull(entry.target(), TARGET);
        final int inTarget = earliest(
                NameForms.forms(target, entry.gender(), texts.targetLanguage()).all(), texts.targets());
        return inTarget < 0 ? -1 : texts.sources().length() + JOIN.length() + inTarget;
    }

    private static int earliest(final Iterable<String> names, final String text) {
        int earliest = -1;
        for (final String name : names) {
            final int at = TermMatch.namedAt(name, text);
            if (at >= 0 && (earliest < 0 || at < earliest)) {
                earliest = at;
            }
        }
        return earliest;
    }

    private static boolean statesGender(final GlossaryEntry entry) {
        return entry.type() == TermType.CHARACTER
                && entry.gender() != Gender.UNKNOWN
                && entry.genderOrigin() != Origin.LIKELY;
    }

    private static String lineOf(final GlossaryEntry entry) {
        return MapLines.line(
                entry.term(), entry.target(), TermFacts.of(entry.type(), entry.gender(), entry.genderOrigin()));
    }

    private static List<MapEntry> ordered(final MapEntry.Section section, final List<Placed> placed) {
        return placed.stream()
                .sorted(Comparator.comparingInt(Placed::at))
                .map(found -> new MapEntry(section, found.line(), found.occurrences(), found.kept()))
                .toList();
    }

    private static void logLines(final MapLines lines, final BookMap map) {
        log.debug(
                "Window map glossary={}/{} suggested={} locked={}",
                lines.glossary().size(),
                map.entries().size(),
                lines.suggested().size(),
                lines.locked().size());
        if (log.isTraceEnabled()) {
            Stream.of(lines.glossary(), lines.locked(), lines.suggested())
                    .flatMap(List::stream)
                    .forEach(line -> log.trace("Window map line {}", line));
        }
    }
}
