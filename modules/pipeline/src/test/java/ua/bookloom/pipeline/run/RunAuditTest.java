package ua.bookloom.pipeline.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.persistence.PromptFrameRepository;
import ua.bookloom.api.persistence.RunRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.persistence.SettingsRepository;
import ua.bookloom.api.persistence.TmRepository;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.project.OpenProjects;

/** The final audit is advice: when it fails, the run goes on and what the stores hold stays as it was. */
class RunAuditTest {

    private static final String PROJECT = "p1";

    private final ListAppender<ILoggingEvent> logged = new ListAppender<>();
    private SegmentRepository segments;
    private RunStores stores;

    @BeforeEach
    void setUp() {
        final Injector injector = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule());
        segments = injector.getInstance(SegmentRepository.class);
        stores = new RunStores(
                failing(ProjectRepository.class),
                segments,
                injector.getInstance(CheckpointPort.class),
                injector.getInstance(OpenProjects.class),
                injector.getInstance(RunRepository.class),
                injector.getInstance(GlossaryRepository.class),
                injector.getInstance(TmRepository.class),
                injector.getInstance(PromptFrameRepository.class),
                injector.getInstance(SettingsRepository.class));
        logged.start();
        ((Logger) LoggerFactory.getLogger("ua.bookloom")).addAppender(logged);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger("ua.bookloom")).detachAppender(logged);
        logged.stop();
    }

    // A store that throws stands for any failure inside the audit: the catch must hold it so the Proofread stage runs.
    @Test
    void run_projectStoreThatThrows_warnsWithTheTypeOnlyAndLeavesTheRecordsAlone() {
        final SegmentRecord record = new SegmentRecord(
                PROJECT,
                "u:0",
                "u",
                0,
                SegmentKind.PARAGRAPH,
                SegmentStatus.ACCEPTED,
                "Ішов дощ.",
                "Ішов дощ.",
                null,
                null,
                0.9,
                null,
                List.of(),
                SegmentPath.DRAFT,
                false,
                null);
        assertThat(segments.saveAll(PROJECT, List.of(record)).isOk()).isTrue();

        assertThatCode(() -> RunAudit.run(stores, PROJECT)).doesNotThrowAnyException();

        assertThat(segments.all(PROJECT).data()).containsExactly(record);
        assertThat(logged.list)
                .filteredOn(event -> event.getLevel() == Level.WARN)
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.getFormattedMessage())
                            .contains("Final audit failed", PROJECT, IllegalStateException.class.getName());
                    assertThat(event.getThrowableProxy()).isNull();
                });
    }

    private static <T> T failing(final Class<T> port) {
        return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[] {port}, (proxy, method, args) -> {
            throw new IllegalStateException("the store is down");
        }));
    }
}
