package ua.bookloom.api.pipeline;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The open work the Export screen's banners name before a book is written, read from the stored records, verdicts and
 * deferrals with no model call.
 *
 * @param openMarks the segments that hold a proofread mark no window read, or whose rewrite was refused; never negative
 * @param waitingOnFact the segments that wait on a fact learned after they were decided — a character's gender the
 *     person or the book gave, or the narrator's gender — that the Proofread stage has not yet applied, so a Continue
 *     would; never negative
 * @param untranslated the paragraphs an export written now puts in the source language for want of a usable
 *     translation, decided by the code that writes the book; never negative
 * @param facts the names of the given facts those segments wait on, in the order the deferrals were recorded, each
 *     once; never null, empty when no segment waits on one
 * @param renderings the names and speech counted again from the stored texts at this read (design D19), with no
 *     consistency-pass counts; null when the project holds no decided body paragraph
 */
public record ExportOpenWork(
        int openMarks,
        int waitingOnFact,
        List<String> facts,
        int untranslated,
        @Nullable RenderingReport renderings) {

    /**
     * The name {@code facts} gives the narrator's gender, which the screen words in its own language; the brackets
     * keep it from ever equalling a character's name.
     */
    public static final String NARRATOR_FACT = "⟦narrator⟧";

    /** Nothing open. */
    public static final ExportOpenWork NONE = new ExportOpenWork(0, 0, List.of(), 0, null);

    /** Rejects a negative count and copies the list. */
    public ExportOpenWork {
        facts = List.copyOf(Objects.requireNonNull(facts, "facts"));
        if (openMarks < 0 || waitingOnFact < 0 || untranslated < 0) {
            throw new IllegalArgumentException(
                    "no count may be negative: " + openMarks + ", " + waitingOnFact + ", " + untranslated);
        }
    }
}
