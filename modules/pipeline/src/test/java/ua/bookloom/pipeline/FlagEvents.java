package ua.bookloom.pipeline;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.FlaggedSegment;
import ua.bookloom.api.pipeline.SegmentDecided;

/** What a job announces as it flags a segment, which a later last draft of that segment replaces in the store. */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class FlagEvents {

    /**
     * The flags a job announces, by segment and reason, as each decision is made.
     *
     * @param job the job to listen to, before it runs
     * @return the live list of flags, in the order they were announced
     */
    static List<FlaggedSegment> announcedBy(final TranslationJobImpl job) {
        final List<FlaggedSegment> flags = new CopyOnWriteArrayList<>();
        job.subscribe(event -> {
            if (event instanceof SegmentDecided decided && decided.status() == SegmentStatus.FLAGGED) {
                final ErrorCode reason = decided.reason();
                if (reason != null) {
                    flags.add(new FlaggedSegment(decided.segmentId(), reason));
                }
            }
        });
        return flags;
    }
}
