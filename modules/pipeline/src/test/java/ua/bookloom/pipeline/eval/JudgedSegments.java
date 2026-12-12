package ua.bookloom.pipeline.eval;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.document.PlaceholderPair;
import ua.bookloom.api.document.Segment;
import ua.bookloom.pipeline.Tokens;

/** An eval segment as the document module would parse it, so the run's own gate can restore and judge a reply. */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class JudgedSegments {

    /** {@code bare} with a map entry for each token and the tokens paired as they open and close. */
    static Segment of(final Segment bare) {
        return new Segment(
                bare.id(),
                bare.unit(),
                bare.order(),
                bare.kind(),
                bare.sourceInner(),
                bare.masked(),
                placeholders(bare.masked()),
                bare.sourceHash(),
                bare.prevKey(),
                bare.nextKey(),
                bare.anchor(),
                bare.targetInner(),
                bare.status(),
                bare.confidence(),
                null,
                pairs(bare.masked()),
                List.of());
    }

    // The document gate restores each token from the segment's map, so every token the text holds needs an entry; the
    // eval's text has no markup behind a token, so the original is empty.
    private static Map<String, String> placeholders(final String masked) {
        final Map<String, String> map = new LinkedHashMap<>();
        Tokens.inOrder(masked).forEach(token -> map.put(token.substring(1, token.length() - 1), ""));
        return map;
    }

    // The document module pairs the tokens of an inline element; the eval's texts hold either one lone token or tokens
    // that open and close in turn.
    private static List<PlaceholderPair> pairs(final String masked) {
        final List<String> tokens = Tokens.inOrder(masked);
        if (tokens.size() < 2 || tokens.size() % 2 != 0) {
            return List.of();
        }
        return IntStream.range(0, tokens.size() / 2)
                .mapToObj(i -> new PlaceholderPair(tokens.get(2 * i), tokens.get(2 * i + 1), null))
                .toList();
    }
}
