package ua.bookloom.pipeline.checks;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import ua.bookloom.api.document.UnitRole;

class TextChecksRereadTest {

    private static final String ENGLISH_PARAGRAPH =
            "The night was cold and the streets were empty, and nobody had seen the old man since the evening.";
    private static final TextCheckInput LEFTOVER = new TextCheckInput(
            ENGLISH_PARAGRAPH, ENGLISH_PARAGRAPH, "en", "uk", List.of(), List.of(), UnitRole.BODY, List.of());

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private Logger checks;
    private @Nullable Level previousLevel;

    @BeforeEach
    void attachAppender() {
        checks = (Logger) LoggerFactory.getLogger(TextChecks.class);
        previousLevel = checks.getLevel();
        checks.setLevel(Level.DEBUG);
        appender.start();
        checks.addAppender(appender);
    }

    @AfterEach
    void detachAppender() {
        checks.detachAppender(appender);
        checks.setLevel(previousLevel);
        appender.stop();
    }

    // The export re-reads every refused reply each time its statement is shown: a WARN each time flooded the log.
    @Test
    void reread_blockingFinding_findsItWithoutAWarning() {
        final List<CheckFinding> findings = TextChecks.reread(LEFTOVER);

        assertThat(findings).extracting(CheckFinding::kind).contains(FindingKind.LEFTOVER_LANGUAGE);
        assertThat(appender.list).noneMatch(event -> event.getLevel() == Level.WARN);
    }

    // The decision itself still leaves its WARN line, once.
    @Test
    void run_blockingFinding_warnsOnce() {
        TextChecks.run(LEFTOVER);

        assertThat(appender.list)
                .filteredOn(event -> event.getLevel() == Level.WARN)
                .extracting(ILoggingEvent::getFormattedMessage)
                .containsExactly("Text check LEFTOVER_LANGUAGE blocks acceptance at 0..97");
    }
}
