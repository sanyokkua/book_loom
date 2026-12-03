package ua.bookloom.pipeline.project;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.pipeline.ChapterTally;
import ua.bookloom.api.project.Project;
import ua.bookloom.api.project.SegmentRecord;

/**
 * Counts an open project's chapters and the finished ones: a chapter is finished when none of its segments is still to
 * be decided (the rule the run's work list follows: a pending record that is not kept as source). Chapter summaries are
 * gone (design D13), so no chapter is ever to be summarised or written.
 */
@Slf4j
@RequiredArgsConstructor
final class ChapterTallies {

    private final SegmentRepository segments;
    private final OpenProjects openProjects;

    /**
     * Tallies one stored project.
     *
     * @param project the non-null stored project
     * @return the tally; a {@code validation} error when its book is not open, or the storage error that stopped a read
     */
    Result<ChapterTally> tally(final Project project) {
        Objects.requireNonNull(project, "project");
        final ChapterBoundaries chapters = openProjects.chapters(project.id(), project.brief());
        if (openProjects.get(project.id()) == null || chapters == null) {
            log.debug("chapter tally project={}: no book is open", project.id());
            return Result.err(ProjectErrors.unknownProject(project.id()));
        }
        final Set<SegmentKind> kept = project.brief().alsoTranslate().keptKinds();
        return segments.all(project.id()).map(records -> counted(project.id(), chapters, open(records, kept)));
    }

    // The ids the run's work list would still queue.
    private static Set<String> open(final List<SegmentRecord> records, final Set<SegmentKind> kept) {
        return records.stream()
                .filter(record -> record.status() == SegmentStatus.PENDING && !record.isKeptAsSource(kept))
                .map(SegmentRecord::segmentId)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static ChapterTally counted(
            final String projectId, final ChapterBoundaries chapters, final Set<String> open) {
        final long finished = chapters.chapters().stream()
                .filter(chapter -> chapter.segmentIds().stream().noneMatch(open::contains))
                .count();
        final ChapterTally tally = new ChapterTally(chapters.chapters().size(), (int) finished, 0, 0);
        log.debug("chapter tally project={} chapters={} finished={}", projectId, tally.chapters(), tally.finished());
        return tally;
    }
}
