package ua.bookloom.app.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/** The detailed log rolls near its cap, so a rotation's gzip is short: it runs under the lock every logging thread needs. */
class TraceRotationTest {

    @TempDir
    private Path tempDir;

    @AfterEach
    void restoreLogging() {
        if (LoggerFactory.getILoggerFactory() instanceof LoggerContext context) {
            context.stop();
            context.reset();
        }
    }

    // IF the size were checked once a minute (Logback's default), THEN a flood of TRACE lines would grow the file far
    // past its cap, and the gzip of that file would stall every logging thread, the FX thread included, for seconds.
    @Test
    @SuppressWarnings("unchecked")
    void configure_traceFileOn_checksTheFileSizeEverySecond() throws IOException {
        final Path logDir = Files.createDirectory(tempDir.resolve("logs"));
        LoggingBootstrap.configure(
                logDir,
                false,
                new ResolvedLogLevel(Level.INFO, ResolvedLogLevel.Source.DEFAULT, null),
                new ResolvedTraceFile(true, ResolvedTraceFile.Source.ENVIRONMENT, null),
                () -> "# session");
        final LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        final RollingFileAppender<ILoggingEvent> trace = (RollingFileAppender<ILoggingEvent>)
                context.getLogger(Logger.ROOT_LOGGER_NAME).getAppender(LoggingBootstrap.TRACE_APPENDER_NAME);

        final SizeBasedTriggeringPolicy<ILoggingEvent> trigger =
                (SizeBasedTriggeringPolicy<ILoggingEvent>) trace.getTriggeringPolicy();

        assertThat(trigger.getCheckIncrement()).isNotNull();
        assertThat(trigger.getCheckIncrement().getMilliseconds()).isEqualTo(1_000L);
    }
}
