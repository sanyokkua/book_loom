package ua.bookloom.pipeline.batch;

import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.pipeline.DisplayText;

/** What a run's batch step shows beside the items, for the tests that draft a batch without a chunk. */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class BatchDrafterFixtures {

    /** The source of each item as a person reads it, in the items' order. */
    static List<String> sourcesOf(final List<BatchItem> items) {
        return items.stream().map(item -> DisplayText.of(item.masked())).toList();
    }
}
