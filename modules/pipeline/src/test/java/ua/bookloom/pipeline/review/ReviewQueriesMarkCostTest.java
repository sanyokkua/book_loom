package ua.bookloom.pipeline.review;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.review.ReviewFixtures.FLAGGED_ID;
import static ua.bookloom.pipeline.review.ReviewFixtures.MONSTER_TARGET;
import static ua.bookloom.pipeline.review.ReviewFixtures.flag;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import ua.bookloom.api.pipeline.ReviewFilter;
import ua.bookloom.pipeline.proofread.MarkList;
import ua.bookloom.pipeline.review.ReviewFixtures.Desk;

/**
 * The whole-book mark list is built only by a read that needs it: on a real book it takes seconds, and the desk reads
 * one segment and its lists after every action.
 */
class ReviewQueriesMarkCostTest {

    @TempDir
    private Path tempDir;

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger marks;
    private @Nullable Level previousLevel;

    @BeforeEach
    void attachAppender() {
        marks = (Logger) LoggerFactory.getLogger(MarkList.class);
        previousLevel = marks.getLevel();
        marks.setLevel(Level.DEBUG);
        appender.start();
        marks.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        marks.detachAppender(appender);
        marks.setLevel(previousLevel);
        appender.stop();
    }

    @Test
    void segmentAndFlaggedQueue_neverBuildTheMarkList() {
        // one segment's view and the flagged list need no open mark
        final Desk desk = ReviewFixtures.epub(tempDir);
        flag(desk, FLAGGED_ID, MONSTER_TARGET);

        desk.queries().segment(desk.projectId(), FLAGGED_ID);
        desk.queries().queue(desk.projectId(), ReviewFilter.ALL_FLAGGED);

        assertThat(markListBuilds()).isZero();
    }

    @Test
    void secondLookQueue_buildsTheMarkListOnce() {
        // Worth a second look lists the open marks, so it is the read that pays for them
        final Desk desk = ReviewFixtures.epub(tempDir);
        flag(desk, FLAGGED_ID, MONSTER_TARGET);

        desk.queries().queue(desk.projectId(), ReviewFilter.SUSPICIOUS);

        assertThat(markListBuilds()).isEqualTo(1);
    }

    private long markListBuilds() {
        return appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(line -> line.startsWith("Open marks"))
                .count();
    }
}
