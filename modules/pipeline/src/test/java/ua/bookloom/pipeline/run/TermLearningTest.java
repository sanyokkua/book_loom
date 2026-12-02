package ua.bookloom.pipeline.run;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import com.google.inject.Injector;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.ByteSpanAnchor;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.persistence.LexiconRepository;
import ua.bookloom.api.persistence.ProjectRepository;
import ua.bookloom.api.persistence.PromptFrameRepository;
import ua.bookloom.api.persistence.RunRepository;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.persistence.SummaryRepository;
import ua.bookloom.api.persistence.TmRepository;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.document.DocumentModule;
import ua.bookloom.persistence.InMemoryPersistenceModule;
import ua.bookloom.pipeline.project.OpenProjects;

/** What a stored chunk teaches a name: counted once its records are stored, never for what was not kept. */
class TermLearningTest {

    private static final String PROJECT = "p1";
    private static final int FILLER = 12;
    private RunStores stores;
    private TermLearning learning;

    @BeforeEach
    void setUp() {
        final Injector injector = Guice.createInjector(new DocumentModule(), new InMemoryPersistenceModule());
        stores = new RunStores(
                injector.getInstance(ProjectRepository.class),
                injector.getInstance(SegmentRepository.class),
                injector.getInstance(CheckpointPort.class),
                injector.getInstance(OpenProjects.class),
                injector.getInstance(RunRepository.class),
                injector.getInstance(GlossaryRepository.class),
                injector.getInstance(TmRepository.class),
                injector.getInstance(SummaryRepository.class),
                injector.getInstance(LexiconRepository.class),
                injector.getInstance(PromptFrameRepository.class));
        learning = new TermLearning(stores, PROJECT);
    }

    private static Segment segment(final int order, final String source) {
        return new Segment(
                "u:" + order,
                "u",
                order,
                SegmentKind.PARAGRAPH,
                source,
                source,
                Map.of(),
                "h" + order,
                null,
                null,
                new ByteSpanAnchor(0, source.length()),
                null,
                SegmentStatus.PENDING,
                0.0);
    }

    private static SegmentRecord decided(
            final Segment segment, final String target, final SegmentStatus status, final SegmentPath path) {
        return new SegmentRecord(
                PROJECT,
                segment.id(),
                segment.unit(),
                segment.order(),
                segment.kind(),
                status,
                target,
                target,
                null,
                null,
                0.9,
                null,
                List.of(),
                path,
                false,
                null);
    }

    // Filler segments in book order, each with its decided record.
    private List<Map.Entry<Segment, SegmentRecord>> book() {
        final List<Map.Entry<Segment, SegmentRecord>> book = new ArrayList<>();
        for (int i = 0; i < FILLER; i++) {
            final Segment segment = segment(book.size(), "It rained.");
            book.add(Map.entry(
                    segment, decided(segment, "Ішов дощ, і він мовчав.", SegmentStatus.ACCEPTED, SegmentPath.DRAFT)));
        }
        return book;
    }

    private void learnFrom(final List<Map.Entry<Segment, SegmentRecord>> book) {
        book.forEach(pair -> learning.decided(pair.getKey(), pair.getValue()));
        learning.committed();
    }

    @Test
    void decidedPairs_flaggedMemoryReusedVerbatimAndEdited_teachNothing() {
        final Segment segment = segment(0, "The master walked on.");
        final String target = "Господар ішов далі.";

        assertThat(TermLearning.pairOf(segment, decided(segment, target, SegmentStatus.FLAGGED, SegmentPath.DRAFT)))
                .isEmpty();
        assertThat(TermLearning.pairOf(segment, decided(segment, target, SegmentStatus.ACCEPTED, SegmentPath.TM_REUSE)))
                .isEmpty();
        assertThat(TermLearning.pairOf(segment, decided(segment, target, SegmentStatus.ACCEPTED, SegmentPath.VERBATIM)))
                .isEmpty();
        assertThat(TermLearning.pairOf(segment, decided(segment, target, SegmentStatus.REVISED, SegmentPath.USER)))
                .isEmpty();
        assertThat(TermLearning.pairOf(segment, decided(segment, target, SegmentStatus.ACCEPTED, SegmentPath.REPAIRED)))
                .isPresent();
    }

    private List<Map.Entry<Segment, SegmentRecord>> companyBook(final String[][] pairs) {
        final List<Map.Entry<Segment, SegmentRecord>> book = book();
        for (final String[] pair : pairs) {
            final Segment segment = segment(book.size(), pair[0]);
            book.add(Map.entry(segment, decided(segment, pair[1], SegmentStatus.ACCEPTED, SegmentPath.DRAFT)));
        }
        return book;
    }

    @Test
    void committed_nameWithNoTarget_getsTheSpellingTheBookUsedAsASuggestion() {
        stores.glossary().add(GlossaryEntry.of("g1", PROJECT, "Zerubin", null, TermType.CHARACTER, Gender.MALE, false));
        learning = new TermLearning(stores, PROJECT, "en", "uk");
        learnFrom(companyBook(new String[][] {
            {"Zerubin walked on.", "Зерубін ішов далі."},
            {"They saw Zerubin.", "Вони бачили Зерубіна."},
            {"Zerubin slept.", "Зерубін спав."}
        }));

        final GlossaryEntry entry =
                Objects.requireNonNull(stores.glossary().all(PROJECT).data()).getFirst();
        assertThat(entry.target()).isEqualTo("Зерубін");
        assertThat(entry.isSuggested()).isTrue();
    }

    @Test
    void committed_nameTheCurrentEntryAlreadyHasATargetFor_isLeftAsThePersonSetIt() {
        stores.glossary().add(GlossaryEntry.of("g1", PROJECT, "Zerubin", null, TermType.CHARACTER, Gender.MALE, false));
        stores.glossary()
                .update(GlossaryEntry.of(
                        "g1", PROJECT, "Zerubin", "Зерубин", TermType.CHARACTER, Gender.FEMALE, false));
        learning = new TermLearning(stores, PROJECT, "en", "uk");
        learnFrom(companyBook(new String[][] {
            {"Zerubin walked on.", "Зерубін ішов далі."},
            {"Zerubin sat.", "Зерубін сидів."},
            {"Zerubin slept.", "Зерубін спав."}
        }));

        assertThat(Objects.requireNonNull(stores.glossary().all(PROJECT).data()).getFirst())
                .extracting(GlossaryEntry::target, GlossaryEntry::gender)
                .containsExactly("Зерубин", Gender.FEMALE);
    }

    @Test
    void committed_nameWithALockedTarget_isLeftAlone() {
        stores.glossary()
                .add(GlossaryEntry.of("g1", PROJECT, "Zerubin", "Зерубин", TermType.CHARACTER, Gender.MALE, true));
        learning = new TermLearning(stores, PROJECT, "en", "uk");
        learnFrom(companyBook(new String[][] {
            {"Zerubin walked on.", "Зерубін ішов далі."},
            {"Zerubin sat.", "Зерубін сидів."},
            {"Zerubin slept.", "Зерубін спав."}
        }));

        assertThat(Objects.requireNonNull(stores.glossary().all(PROJECT).data())
                        .getFirst()
                        .target())
                .isEqualTo("Зерубин");
    }

    // IF a form of address written before a name were taken for the name's spelling, THEN "Ashdown" would be
    // suggested as "Міс".
    @Test
    void committed_titleWrittenBesideAName_isNotTheNamesSpelling() {
        stores.glossary()
                .add(GlossaryEntry.of("g1", PROJECT, "Ashdown", null, TermType.CHARACTER, Gender.FEMALE, false));
        learning = new TermLearning(stores, PROJECT, "en", "uk");
        learnFrom(companyBook(new String[][] {
            {"Ms Ashdown walked on.", "Тоді Міс Ешдаун ішла далі."},
            {"Ms Ashdown sat.", "Потім Міс Ешдоун сиділа тихо."},
            {"Ms Ashdown slept.", "Вночі Міс Ешдан спала міцно."}
        }));

        assertThat(Objects.requireNonNull(stores.glossary().all(PROJECT).data())
                        .getFirst()
                        .target())
                .isNull();
    }
}
