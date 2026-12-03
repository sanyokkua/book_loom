package ua.bookloom.pipeline.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.document.UnitRole;
import ua.bookloom.api.pipeline.ExportOpenWork;
import ua.bookloom.api.pipeline.RenderingReport;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Deferral;
import ua.bookloom.api.project.DeferralReason;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.index.IndexTestBooks;
import ua.bookloom.pipeline.proofread.MarkList;

/** What the Export screen's banners say still waits, read from an invented book whose character's gender arrived. */
class OpenWorkTest {

    private static final String PROJECT = "p";
    private static final BookBrief BRIEF = BookBrief.defaults("en").withLanguages("en", "uk");
    private static final Document BOOK =
            IndexTestBooks.document(IndexTestBooks.unit("body", UnitRole.BODY, "The door was shut.", "It rained."));

    // A gender the person gave after the run reaches the segment that waited on it: the banner names the fact.
    @Test
    void arrivedGender_namesTheFact() {
        final GlossaryEntry orrin =
                GlossaryEntry.of("e:orrin", PROJECT, "Orrin", "Оррін", TermType.CHARACTER, Gender.FEMALE, false);
        final Deferral waited =
                new Deferral("d1", PROJECT, "body:1", DeferralReason.GENDER_UNKNOWN, "Orrin", null, null, null);

        final ExportOpenWork work = OpenWork.of(
                new MarkList.Book(BRIEF, BOOK, List.of(orrin)),
                List.of(decided(0, "Двері були зачинені."), decided(1, "Ішов дощ.")),
                List.of(waited),
                0);

        assertThat(work)
                .isEqualTo(new ExportOpenWork(1, 1, List.of("Оррін"), 0, new RenderingReport(List.of(), 0, 0, 0, 0)));
    }

    // A book opened before its target language is chosen has no open work yet, and reading it is no failure.
    @Test
    void of_targetLanguageNotChosen_returnsNone() {
        final ExportOpenWork work =
                OpenWork.of(new MarkList.Book(BookBrief.defaults("en"), BOOK, List.of()), List.of(), List.of(), 0);

        assertThat(work).isEqualTo(ExportOpenWork.NONE);
    }

    // The Export screen counts the stored texts at each read, so a person's edit back to the second spelling shows.
    @Test
    void of_storedTexts_recountsTheRenderings() {
        final GlossaryEntry hale = GlossaryEntry.of(
                        "e:hale", PROJECT, "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                .withSuggestedTarget("Гейл");
        final Document book = IndexTestBooks.document(IndexTestBooks.unit(
                "body",
                UnitRole.BODY,
                Stream.generate(() -> "Hale nodded.").limit(20).toArray(String[]::new)));
        final List<SegmentRecord> records = Stream.concat(
                        IntStream.range(0, 19).mapToObj(at -> decided(at, "Гейл кивнув.")),
                        Stream.of(edited(19, "Гейл кивнув.", "Хейл кивнув.")))
                .toList();

        final ExportOpenWork work = OpenWork.of(new MarkList.Book(BRIEF, book, List.of(hale)), records, List.of(), 0);

        assertThat(work.renderings())
                .isEqualTo(new RenderingReport(
                        List.of(new RenderingReport.Row(
                                "Hale",
                                TermType.CHARACTER,
                                20,
                                List.of(
                                        new RenderingReport.Rendering("Гейл", 19),
                                        new RenderingReport.Rendering("Хейл", 1)),
                                RenderingReport.State.SPLIT)),
                        0,
                        0,
                        0,
                        0));
    }

    // With nothing decided there is nothing to report, so the Export screen shows no fold.
    @Test
    void of_noDecidedParagraph_hasNoRenderings() {
        final ExportOpenWork work = OpenWork.of(new MarkList.Book(BRIEF, BOOK, List.of()), List.of(), List.of(), 0);

        assertThat(work.renderings()).isNull();
    }

    private static SegmentRecord edited(final int position, final String machine, final String edit) {
        return new SegmentRecord(
                PROJECT,
                "body:" + position,
                "body",
                position,
                SegmentKind.PARAGRAPH,
                SegmentStatus.ACCEPTED,
                machine,
                machine,
                edit,
                edit,
                1.0,
                null,
                List.of(),
                SegmentPath.DRAFT,
                true,
                null);
    }

    private static SegmentRecord decided(final int position, final String text) {
        return new SegmentRecord(
                PROJECT,
                "body:" + position,
                "body",
                position,
                SegmentKind.PARAGRAPH,
                SegmentStatus.ACCEPTED,
                text,
                text,
                null,
                null,
                1.0,
                null,
                List.of(),
                SegmentPath.DRAFT,
                false,
                null);
    }
}
