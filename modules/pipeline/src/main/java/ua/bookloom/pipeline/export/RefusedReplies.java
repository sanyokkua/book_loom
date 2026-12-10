package ua.bookloom.pipeline.export;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.UnitRole;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.checks.CheckFinding;
import ua.bookloom.pipeline.checks.FindingKind;
import ua.bookloom.pipeline.checks.TextCheckInput;
import ua.bookloom.pipeline.checks.TextChecks;

/**
 * The one rule by which export writes a FLAGGED segment's refused reply in place of its source: the reply restores into
 * the segment's markup, is not the source itself, and passes every blocking check. The run reads the same rule to keep
 * the refused reply export would write when a later draft brings one export would not.
 */
// Checkstyle parses source text before Lombok's annotation processor creates the private constructor,
// so suppress only its source-level utility-constructor false positive.
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
@Slf4j
public final class RefusedReplies {

    /**
     * Restores a refused reply the way export writes it.
     *
     * @param segment the non-null segment the reply was given for
     * @param rejected the reply in masked form, or null when the segment has none
     * @param unmask restores a masked reply into the segment's markup, failing when the placeholders do not match; never
     *     null
     * @param sourceLanguage the source language tag the blocking checks need, or null when none is declared
     * @param targetLanguage the non-null target language tag
     * @return the restored reply if export writes it, or empty if it writes the source instead
     */
    public static Optional<String> written(
            final Segment segment,
            @Nullable final String rejected,
            final BiFunction<Segment, String, Result<String>> unmask,
            @Nullable final String sourceLanguage,
            final String targetLanguage) {
        Objects.requireNonNull(segment, "segment");
        Objects.requireNonNull(unmask, "unmask");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        if (rejected == null || rejected.isBlank()) {
            log.debug("segment={} refused reply not fit: there is none", segment.id());
            return Optional.empty();
        }
        final Result<String> restored = unmask.apply(segment, rejected);
        if (restored.isErr()) {
            log.debug("segment={} refused reply not fit: its placeholders do not match", segment.id());
            return Optional.empty();
        }
        final String shown = DisplayText.of(rejected);
        final String origin = DisplayText.of(segment.masked());
        final List<FindingKind> blocking = blockingKinds(origin, shown, sourceLanguage, targetLanguage);
        if (shown.equals(origin) || !blocking.isEmpty()) {
            log.debug(
                    "segment={} refused reply not fit: echo={} blocking={}",
                    segment.id(),
                    shown.equals(origin),
                    blocking);
            return Optional.empty();
        }
        log.debug("segment={} refused reply fit to write", segment.id());
        return Optional.of(Objects.requireNonNull(restored.data(), "restored"));
    }

    private static List<FindingKind> blockingKinds(
            final String origin, final String shown, @Nullable final String source, final String target) {
        return TextChecks.reread(new TextCheckInput(
                        origin, shown, source, target, List.of(), List.of(), UnitRole.BODY, List.of()))
                .stream()
                .filter(CheckFinding::blocking)
                .map(CheckFinding::kind)
                .toList();
    }
}
