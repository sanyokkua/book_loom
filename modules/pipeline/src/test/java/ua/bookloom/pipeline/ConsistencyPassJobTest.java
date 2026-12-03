package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.pipeline.ProofreadProjects.ok;
import static ua.bookloom.pipeline.ProofreadProjects.update;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;
import static ua.bookloom.pipeline.TranslationJobTestSupport.stored;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.DeferralRepository;
import ua.bookloom.api.pipeline.JobReport;
import ua.bookloom.api.pipeline.JobState;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.pipeline.RenderingReport.Rendering;
import ua.bookloom.api.pipeline.RenderingReport.Row;
import ua.bookloom.api.pipeline.RenderingReport.State;
import ua.bookloom.api.pipeline.SegmentDecided;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.api.project.TargetState;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;

/**
 * The consistency pass inside a whole run (design D17, D19): when the Translate stage ends, code gives a name one
 * spelling and the book one dialogue style, and the run's report counts the stored texts. An invented en→uk book of 24
 * paragraphs naming {@code Hale}: two drafted with a second spelling, twelve as dash speech and three as quoted speech.
 */
class ConsistencyPassJobTest {

    private static final String GENITIVE_SECOND = "Book.md:5";
    private static final String DOOR_SECOND = "Book.md:2";
    private static final List<String> QUOTED = List.of("Book.md:21", "Book.md:22", "Book.md:23");
    private static final String VELK_EDITED = "Book.md:27";
    private static final Map<String, String> TARGETS = targets();

    @TempDir
    private Path tempDir;

    @AfterEach
    void cleanUpWorkers() {
        TranslationJobTestSupport.shutdownAll();
    }

    private static Map<String, String> targets() {
        final Map<String, String> targets = new LinkedHashMap<>();
        targets.put("Hale walked to the harbour.", "Гейл пішов до гавані.");
        targets.put("Nobody saw Hale that night.", "Ніхто не бачив Гейла тієї ночі.");
        targets.put("Hale opened the old door.", "Хейл відчинив старі двері.");
        targets.put("Boats waited for Hale.", "Човни чекали на Гейла.");
        targets.put("Hale smiled at the sea.", "Гейл посміхнувся морю.");
        targets.put("Wind found Hale on the hill.", "Вітер знайшов Хейла на пагорбі.");
        targets.put("Hale sat in the dark.", "Гейл сів у темряві.");
        targets.put("A bell woke Hale twice.", "Дзвін двічі будив Гейла.");
        targets.put("Hale counted the lamps.", "Гейл полічив лампи.");
        targets.put("\"Where is the key?\" asked Hale.", "— Де ключ? — спитав Гейл.");
        targets.put("\"Close the door,\" said Hale.", "— Зачини двері, — сказав Гейл.");
        targets.put("\"It is late,\" Hale said.", "— Уже пізно, — сказав Гейл.");
        targets.put("\"Who is there?\" Hale called.", "— Хто там? — гукнув Гейл.");
        targets.put("\"Bring the lamp,\" Hale told her.", "— Принеси лампу, — сказав їй Гейл.");
        targets.put("\"We sail at dawn,\" said Hale.", "— Ми відпливаємо на світанку, — сказав Гейл.");
        targets.put("\"Not yet,\" Hale whispered.", "— Ще ні, — прошепотів Гейл.");
        targets.put("\"Listen,\" said Hale.", "— Слухай, — сказав Гейл.");
        targets.put("\"Tide is turning,\" Hale warned.", "— Приплив змінюється, — попередив Гейл.");
        targets.put("\"Sit down,\" Hale said.", "— Сідай, — сказав Гейл.");
        targets.put("\"I heard a bell,\" said Hale.", "— Я чув дзвін, — сказав Гейл.");
        targets.put("\"Keep walking,\" Hale urged.", "— Іди далі, — підганяв Гейл.");
        targets.put("\"Stay here,\" said Hale.", "«Залишайся тут», — сказав Гейл.");
        targets.put("\"Is the boat ready?\" asked Hale.", "«Човен готовий?» — спитав Гейл.");
        targets.put("\"Go,\" said Hale, \"it is late.\"", "«Іди, — сказав Гейл, — уже пізно».");
        return targets;
    }

    private TestProject book(final QualityDial dial) {
        return book(dial, TARGETS);
    }

    private TestProject book(final QualityDial dial, final Map<String, String> targets) {
        final TestProject project = project(
                TestBooks.markdown(tempDir.resolve("Book.md"), String.join("\n\n", targets.keySet())),
                brief("en", "uk", dial));
        ok(project.stores()
                .glossary()
                .add(GlossaryEntry.of("g-hale", project.id(), "Hale", null, TermType.CHARACTER, Gender.MALE, false)
                        .withSuggestedTarget("Гейл")));
        return project;
    }

    @Test
    void run_fastOverSplitSpellings_endsWithOneSpellingAndOneStyle() {
        final TestProject project = book(QualityDial.FAST);
        final MappedModel model = MappedModel.of(TARGETS);
        final TranslationJobImpl translation = job(project, model);
        final AtomicInteger callsAtLastDraft = callsAtEachDecision(translation, model);

        final JobReport report = report(translation.run());

        assertThat(report.end()).isEqualTo(JobState.COMPLETED);
        assertThat(texts(project, List.of(DOOR_SECOND, GENITIVE_SECOND)))
                .containsExactly("Гейл відчинив старі двері.", "Вітер знайшов Гейла на пагорбі.");
        assertThat(texts(project, QUOTED))
                .containsExactly(
                        "— Залишайся тут, — сказав Гейл.",
                        "— Човен готовий? — спитав Гейл.",
                        "— Іди, — сказав Гейл, — уже пізно.");
        assertThat(hale(project))
                .extracting(GlossaryEntry::target, GlossaryEntry::targetState, GlossaryEntry::targetOrigin)
                .containsExactly("Гейл", TargetState.PINNED, Origin.BOOK);
        assertThat(report.renderingReport())
                .isEqualTo(new RenderingReport(
                        List.of(new Row(
                                "Hale", TermType.CHARACTER, 24, List.of(new Rendering("Гейл", 24)), State.AGREED)),
                        15,
                        0,
                        // the two second spellings; the three rewritten speech paragraphs are in the dash count only
                        2,
                        0));
        assertThat(model.requests()).as("no call after the last draft").hasSize(callsAtLastDraft.get());
    }

    // The stop is asked for while the pass registers its first replacement: the term sweep finishes its step, the
    // dialogue style waits, and a continued run carries it out with no model call.
    @Test
    void run_stopDuringThePass_endsCancelledAndAContinuedRunFinishesIt() {
        final TestProject imported = book(QualityDial.FAST);
        final MappedModel model = MappedModel.of(TARGETS);
        final AtomicReference<TranslationJobImpl> running = new AtomicReference<>();
        final TestProject project = new TestProject(
                imported.id(),
                imported.stores(),
                imported.documents(),
                stoppingOnFirstTermDeferral(imported.deferrals(), running));
        final TranslationJobImpl first = job(project, model);
        running.set(first);

        assertThat(report(first.run()).end()).isEqualTo(JobState.CANCELLED);

        assertThat(texts(project, List.of(DOOR_SECOND, GENITIVE_SECOND)))
                .containsExactly("Гейл відчинив старі двері.", "Вітер знайшов Гейла на пагорбі.");
        assertThat(texts(project, QUOTED)).allSatisfy(text -> assertThat(text).startsWith("«"));
        final int calls = model.requests().size();

        final JobReport continued = report(job(project, model).run());

        assertThat(continued.end()).isEqualTo(JobState.COMPLETED);
        assertThat(texts(project, QUOTED)).allSatisfy(text -> assertThat(text).startsWith("— "));
        assertThat(continued.renderingReport())
                .extracting(RenderingReport::rows)
                .asInstanceOf(InstanceOfAssertFactories.list(Row.class))
                .extracting(Row::state)
                .containsExactly(State.AGREED);
        assertThat(model.requests()).as("no call on Continue").hasSize(calls);
    }

    // A proofread edit made after the pass is in the run's report, which is counted when the Proofread stage ends. An
    // edit that drops a held name form is refused (the never-worse veto "name-dropped"), so the edit here turns a row
    // the pass left alone (three paragraphs to two, under the pinning rule) from 3:2 to 4:1.
    @Test
    void run_proofreadEditAfterThePass_isInTheRunsReport() {
        final Map<String, String> targets = withVelk();
        final TestProject project = book(QualityDial.BALANCED, targets);
        ok(project.stores()
                .glossary()
                .add(GlossaryEntry.of("g-velk", project.id(), "Velk", null, TermType.PLACE, Gender.MALE, false)
                        .withSuggestedTarget("Велк")));
        update(
                project,
                VELK_EDITED,
                record -> record.withStatus(SegmentStatus.FLAGGED)
                        .withMachineTarget(
                                "Вельк затих під важким сірим небом.", "Вельк затих під важким сірим небом."));
        final MappedModel model =
                MappedModel.of(targets).proofreading(TestReplies.proofreadEdits(VELK_EDITED, "Вельк", "Велк"));

        final JobReport report = report(job(project, model).run());

        assertThat(report.end()).isEqualTo(JobState.COMPLETED);
        assertThat(stored(project, VELK_EDITED).machineTarget()).isEqualTo("Велк затих під важким сірим небом.");
        assertThat(report.renderingReport())
                .extracting(RenderingReport::rows)
                .asInstanceOf(InstanceOfAssertFactories.list(Row.class))
                .containsExactly(
                        new Row("Hale", TermType.CHARACTER, 24, List.of(new Rendering("Гейл", 24)), State.AGREED),
                        new Row(
                                "Velk",
                                TermType.PLACE,
                                5,
                                List.of(new Rendering("Велк", 4), new Rendering("Вельк", 1)),
                                State.SPLIT));
    }

    /** The book's targets and five paragraphs naming {@code Velk}: three «Велк», then two «Вельк». */
    private static Map<String, String> withVelk() {
        final Map<String, String> targets = new LinkedHashMap<>(TARGETS);
        targets.put("Velk lay under snow.", "Велк лежав під снігом.");
        targets.put("Velk woke at dawn.", "Велк прокинувся на світанку.");
        targets.put("Velk slept late.", "Велк спав довго.");
        targets.put("Velk grew quiet under the heavy grey sky.", "Вельк затих під важким сірим небом.");
        targets.put("Velk was far.", "Вельк був далеко.");
        return targets;
    }

    private static List<String> texts(final TestProject project, final List<String> segmentIds) {
        return segmentIds.stream()
                .map(id -> stored(project, id).machineTarget())
                .toList();
    }

    private static GlossaryEntry hale(final TestProject project) {
        return ok(project.stores().glossary().findByTerm(project.id(), "Hale")).orElseThrow();
    }

    // The request count as each segment is decided, so the last value is the count at the last draft.
    private static AtomicInteger callsAtEachDecision(final TranslationJobImpl translation, final MappedModel model) {
        final AtomicInteger calls = new AtomicInteger(-1);
        translation.subscribe(event -> {
            if (event instanceof SegmentDecided) {
                calls.set(model.requests().size());
            }
        });
        return calls;
    }

    // Stops the run as the first TERM deferral is stored, which only the pass registers in this book.
    private static DeferralRepository stoppingOnFirstTermDeferral(
            final DeferralRepository store, final AtomicReference<TranslationJobImpl> running) {
        final AtomicBoolean stopped = new AtomicBoolean();
        return new DeferralRepository() {
            @Override
            public Result<Deferral> add(final Deferral deferral) {
                if (deferral.reason() == DeferralReason.TERM && stopped.compareAndSet(false, true)) {
                    Objects.requireNonNull(running.get(), "running").cancel();
                }
                return store.add(deferral);
            }

            @Override
            public Result<List<Deferral>> open(final String projectId) {
                return store.open(projectId);
            }

            @Override
            public Result<Boolean> resolve(final String projectId, final String deferralId) {
                return store.resolve(projectId, deferralId);
            }
        };
    }
}
