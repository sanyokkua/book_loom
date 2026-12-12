package ua.bookloom.pipeline.glossary;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Refusal;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Suggestion;

/** The warning for a refused rendering the retry did not replace. */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class LeftWithoutTarget {

    static void warnLeftWithoutTarget(
            final int index, final Map<String, Refusal> refused, final List<Suggestion> retried) {
        log.debug("Suggestion batch {}: {} refused, {} replaced", index, refused.size(), retried.size());
        final Set<String> answered = retried.stream().map(s -> s.entry().id()).collect(Collectors.toSet());
        refused.forEach((id, refusal) -> {
            if (!answered.contains(id)) {
                log.warn(
                        "Suggestion batch {}: entry {} is left without a target, refused: {}",
                        index,
                        id,
                        refusal.why());
            }
        });
    }
}
