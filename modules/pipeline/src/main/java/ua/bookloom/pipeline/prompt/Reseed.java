package ua.bookloom.pipeline.prompt;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * How a draft is sent again so it can differ from the replies its segment already got: its own seed, and at the merge
 * at Max (design D22) its own temperature. The seeds are primes apart from {@link ChatRequests#RETRY_SEED}, which the
 * cut-off retry and the example-copy re-ask already send on the same request.
 *
 * @param seed the sampling seed the draft call is sent with
 * @param temperature the temperature the draft call is sent at, or null for the draft's own
 */
public record Reseed(int seed, @Nullable Double temperature) {

    /** A segment's last draft: its own seed at the draft's own temperature. */
    public static final Reseed LAST_DRAFT = new Reseed(ChatRequests.LAST_DRAFT_SEED, null);

    /** The two extra drafts of a merge at Max, a cool one and a warmer one (design D22). */
    public static final List<Reseed> MERGE_DRAFTS = List.of(new Reseed(32_749, 0.2), new Reseed(65_521, 0.4));
}
