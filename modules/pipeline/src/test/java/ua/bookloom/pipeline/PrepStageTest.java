package ua.bookloom.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static ua.bookloom.pipeline.ChunkRunFixtures.formats;
import static ua.bookloom.pipeline.TranslationJobTestSupport.brief;
import static ua.bookloom.pipeline.TranslationJobTestSupport.job;
import static ua.bookloom.pipeline.TranslationJobTestSupport.project;
import static ua.bookloom.pipeline.TranslationJobTestSupport.replies;
import static ua.bookloom.pipeline.TranslationJobTestSupport.report;

import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.pipeline.JobEvent;
import ua.bookloom.api.pipeline.ModelCallStarted;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Narrator;
import ua.bookloom.api.project.NarratorHint;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.TranslationJobTestSupport.TestProject;
import ua.bookloom.pipeline.run.PrepStage;

/** Preparing a run proposes the book's names into an empty glossary, offline, and leaves a filled one alone. */
class PrepStageTest {

    private static final String HALE_BOOK =
            "We met Hale.\n\nThen Hale left.\n\nLater Hale ran.\n\nSo Hale won.\n\nAnd Hale slept.";
    private static final String[] HALE_REPLIES = {
        "Ми зустріли Гейла.", "Потім Гейл пішов.", "Згодом Гейл побіг.", "Тож Гейл переміг.", "І Гейл спав."
    };

    @TempDir
    private Path tempDir;

    @Test
    void run_emptyGlossary_proposesTheScannedNamesBeforeTheFirstDraft() {
        final TestProject project = project(book(), brief("en", "uk"));
        final TranslationJobImpl translation = job(project, replies(HALE_REPLIES));
        final AtomicReference<List<GlossaryEntry>> atFirstCall = new AtomicReference<>();
        translation.subscribe(event -> keepFirstGlossary(project, atFirstCall, event));

        report(translation.run());

        assertThat(atFirstCall.get())
                .singleElement()
                .extracting(
                        GlossaryEntry::term,
                        GlossaryEntry::target,
                        GlossaryEntry::type,
                        GlossaryEntry::gender,
                        GlossaryEntry::locked)
                .containsExactly("Hale", null, TermType.OTHER, Gender.UNKNOWN, false);
    }

    @Test
    void run_glossaryHoldingHale_isNotRescanned() {
        final TestProject project = project(book(), brief("en", "uk"));
        final GlossaryEntry hale = GlossaryEntry.of(
                project.id() + ":hale", project.id(), "Hale", "Гейл", TermType.CHARACTER, Gender.MALE, false);
        project.stores().glossary().add(hale);

        report(job(project, replies(HALE_REPLIES)).run());

        assertThat(glossary(project)).containsExactly(hale);
    }

    @Test
    void run_emptyGlossary_sendsNoPrescanRequest() {
        final TestProject project = project(book(), brief("en", "uk"));
        final ScriptedChatModel model = replies(HALE_REPLIES);

        report(job(project, model).run());

        assertThat(formats(model)).doesNotContain("prescan").containsOnly("draft");
    }

    // The pinned title row is in every draft request that holds the title, which the old locked list never was.
    @Test
    void run_bookWithMrHale_sendsThePinnedTitleInEveryDraftHoldingMr() {
        final String text = String.join(
                "\n\n",
                "Mr. Hale waited.",
                "Then Mr. Hale left.",
                "Later Mr. Hale ran.",
                "So Mr. Hale won.",
                "And Mr. Hale slept.");
        final TestProject project = project(TestBooks.markdown(tempDir.resolve("Mr.md"), text), brief("en", "uk"));
        final ScriptedChatModel model = replies(HALE_REPLIES);

        report(job(project, model).run());

        final List<String> drafts = model.requests().stream()
                .filter(request -> "draft".equals(ScriptedChatModel.callName(request)))
                .map(ChunkRunFixtures::userMessage)
                .filter(message -> message.contains("Mr."))
                .toList();
        assertThat(drafts).isNotEmpty().allMatch(message -> message.contains("mr → пан (title)"));
    }

    private Path book() {
        return TestBooks.markdown(tempDir.resolve("Book.md"), HALE_BOOK);
    }

    private static List<GlossaryEntry> glossary(final TestProject project) {
        return Objects.requireNonNull(
                project.stores().glossary().all(project.id()).data(), "glossary");
    }

    private static void keepFirstGlossary(
            final TestProject project, final AtomicReference<List<GlossaryEntry>> kept, final JobEvent event) {
        if (event instanceof ModelCallStarted) {
            kept.compareAndSet(null, glossary(project));
        }
    }

    private static final String FIRST_PERSON_BOOK = String.join(
            "\n\n",
            "I walked home through the cold rain. I did not look back.",
            "The street was empty, and I counted the lamps as I passed them.",
            "I had left the letter on the table. I knew that I would regret it.",
            "When I reached the gate, I stopped and listened for a long time.");

    @Test
    void run_firstPersonBook_storesTheNarratorHintAndLeavesTheBriefAlone() {
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("First.md"), FIRST_PERSON_BOOK), brief("en", "uk"));

        final PrepStage.Prepared prepared = PrepStage.prepare(
                        project.stores().glossary(),
                        project.id(),
                        brief("en", "uk"),
                        Objects.requireNonNull(project.stores().openProjects().get(project.id())),
                        Objects.requireNonNull(project.stores().openProjects().index(project.id())))
                .data();

        assertThat(Objects.requireNonNull(prepared).narratorHint())
                .isNotNull()
                .extracting(NarratorHint::person)
                .isEqualTo(NarratorHint.Person.FIRST);
        assertThat(project.stores().projects().find(project.id()).data())
                .hasValueSatisfying(
                        stored -> assertThat(stored.brief().narrator()).isEqualTo(Narrator.unspecified()));
    }

    @Test
    void run_languageWithoutPronounData_storesNoHint() {
        final TestProject project = project(book(), brief("es", "uk"));

        final PrepStage.Prepared prepared = PrepStage.prepare(
                        project.stores().glossary(),
                        project.id(),
                        brief("es", "uk"),
                        Objects.requireNonNull(project.stores().openProjects().get(project.id())),
                        Objects.requireNonNull(project.stores().openProjects().index(project.id())))
                .data();

        assertThat(Objects.requireNonNull(prepared).narratorHint()).isNull();
    }

    @Test
    void run_emptyGlossaryWithAListedFirstName_proposesItUntypedWithNoGender() {
        final String text =
                "We met Rosalind.\n\nThen Rosalind left.\n\nLater Rosalind ran.\n\nSo Rosalind won.\n\nAnd Rosalind slept.";
        final TestProject project = project(TestBooks.markdown(tempDir.resolve("H.md"), text), brief("en", "uk"));
        final TranslationJobImpl translation = job(project, replies(HALE_REPLIES));

        report(translation.run());

        assertThat(glossary(project))
                .singleElement()
                .extracting(
                        GlossaryEntry::term,
                        GlossaryEntry::type,
                        GlossaryEntry::gender,
                        GlossaryEntry::genderOrigin,
                        GlossaryEntry::locked)
                .containsExactly("Rosalind", TermType.OTHER, Gender.UNKNOWN, null, false);
    }

    // --- the source language is Auto -------------------------------------------------------------------------

    private static final String FRENCH_BOOK = String.join(
            "\n\n",
            "Il lisait Le Rouge hier soir.",
            "Elle lisait Le Rouge hier soir.",
            "Ils lisaient Le Rouge hier soir.",
            "On lisait Le Rouge hier soir.");

    private PrepStage.Prepared prepare(final TestProject project, final BookBrief brief) {
        return Objects.requireNonNull(PrepStage.prepare(
                        project.stores().glossary(),
                        project.id(),
                        brief,
                        Objects.requireNonNull(project.stores().openProjects().get(project.id())),
                        Objects.requireNonNull(project.stores().openProjects().index(project.id())))
                .data());
    }

    // IF a book of unknown language were not judged, THEN its first-person narration would go unnoticed; it is read
    // with every language that names its first-person pronoun, none of which is shown or chosen.
    @Test
    void run_autoSourceBookDeclaringNothing_storesTheFirstPersonHint() {
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("First.md"), FIRST_PERSON_BOOK), brief(null, "uk"));

        final PrepStage.Prepared prepared = prepare(project, brief(null, "uk"));

        assertThat(Objects.requireNonNull(prepared).narratorHint())
                .isNotNull()
                .extracting(NarratorHint::person)
                .isEqualTo(NarratorHint.Person.FIRST);
    }

    // Auto still analyses a book that declares a language the application recognises, in that language.
    @Test
    void run_autoSourceBookDeclaringEnglish_storesTheNarratorHint() {
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("First.md"), FIRST_PERSON_BOOK, "en"), brief(null, "uk"));

        final PrepStage.Prepared prepared = prepare(project, brief(null, "uk"));

        assertThat(Objects.requireNonNull(prepared).narratorHint())
                .isNotNull()
                .extracting(NarratorHint::person)
                .isEqualTo(NarratorHint.Person.FIRST);
    }

    // IF the empty-glossary scan read a French book as English, THEN "Le Rouge" would open the glossary.
    @Test
    void run_autoSourceFrenchBook_proposesNoFunctionWordAsAName() {
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("Livre.md"), FRENCH_BOOK), brief(null, "uk"));

        prepare(project, brief(null, "uk"));

        assertThat(glossary(project)).extracting(GlossaryEntry::term).containsExactly("Rouge");
    }

    // IF a held character got a gender from a first-name list or a pronoun count at a run's start, THEN a neighbour's
    // pronoun would be sent with every later request that names it.
    @Test
    void prepare_heldCharactersAndClearPronouns_writesNoGender() {
        final String text = String.join("\n\n", Collections.nCopies(5, "Ysolde came in. She sat down."));
        final TestProject project =
                project(TestBooks.markdown(tempDir.resolve("Y.md"), text + "\n\nHarry waved."), brief("en", "uk"));
        project.stores().glossary().add(held(project, "Ysolde"));
        project.stores().glossary().add(held(project, "Harry"));

        prepare(project, brief("en", "uk"));

        assertThat(glossary(project))
                .extracting(GlossaryEntry::term, GlossaryEntry::gender, GlossaryEntry::genderOrigin)
                .containsExactlyInAnyOrder(tuple("Harry", Gender.UNKNOWN, null), tuple("Ysolde", Gender.UNKNOWN, null));
    }

    private static GlossaryEntry held(final TestProject project, final String term) {
        return GlossaryEntry.of(
                project.id() + ":" + term, project.id(), term, null, TermType.CHARACTER, Gender.UNKNOWN, false);
    }
}
