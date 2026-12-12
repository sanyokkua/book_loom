package ua.bookloom.api.pipeline;

import java.util.List;
import java.util.Objects;
import ua.bookloom.api.project.TermType;

/**
 * How the book renders its names and its speech, counted from the stored texts when the run's Proofread stage ends
 * (design D19). It is never stored: a report is a count at the moment somebody reads it.
 *
 * @param rows every glossary row named in at least three decided body paragraphs, in glossary order; never null
 * @param dashParagraphs the decided body paragraphs written as dash speech
 * @param quoteParagraphs the decided body paragraphs written as quoted speech, a quoted dash included
 * @param fixedParagraphs the distinct paragraphs whose second spelling the consistency pass replaced; speech is
 *     reported by the dash and quotes counts only
 * @param notFixedParagraphs the distinct paragraphs whose spelling the pass could not replace: a swap the gate refused,
 *     or one waiting as a proposal on a paragraph the person edited or reviewed
 */
public record RenderingReport(
        List<Row> rows, int dashParagraphs, int quoteParagraphs, int fixedParagraphs, int notFixedParagraphs) {

    /** A row's state as a reader would see it; not the pinning rule. */
    public enum State {
        /** The stored texts hold exactly one rendering. */
        AGREED,
        /** The stored texts hold more than one rendering. */
        SPLIT,
        /** The stored texts hold none of the row's renderings. */
        NONE
    }

    /**
     * One rendering of a row: a base spelling counted with its inflected forms.
     *
     * @param text the base spelling as the book writes it; never blank
     * @param count the paragraphs holding it, at least one
     */
    public record Rendering(String text, int count) {

        /** Rejects a blank spelling and a rendering held by no paragraph. */
        public Rendering {
            Objects.requireNonNull(text, "text");
            if (text.isBlank() || count < 1) {
                throw new IllegalArgumentException("a rendering needs a spelling and at least one paragraph");
            }
        }
    }

    /**
     * One row of the report.
     *
     * @param term the glossary term
     * @param kind the row's kind
     * @param paragraphs the decided body paragraphs whose source names the row, at least one
     * @param renderings the renderings, the one in most paragraphs first; never null
     * @param state {@link State#NONE} with no rendering, {@link State#AGREED} with one, {@link State#SPLIT} with more
     */
    public record Row(String term, TermType kind, int paragraphs, List<Rendering> renderings, State state) {

        /** Rejects a missing part, a count beyond the row's and a state its renderings contradict. */
        public Row {
            Objects.requireNonNull(term, "term");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(state, "state");
            renderings = List.copyOf(renderings);
            if (paragraphs < 1 || renderings.stream().anyMatch(rendering -> rendering.count() > paragraphs)) {
                throw new IllegalArgumentException("a rendering cannot be in more paragraphs than name the row");
            }
            if (state != stateOf(renderings.size())) {
                throw new IllegalArgumentException("state " + state + " does not match the renderings");
            }
        }

        private static State stateOf(final int renderings) {
            return switch (renderings) {
                case 0 -> State.NONE;
                case 1 -> State.AGREED;
                default -> State.SPLIT;
            };
        }
    }

    /** Copies the rows and rejects a negative count. */
    public RenderingReport {
        rows = List.copyOf(rows);
        if (dashParagraphs < 0 || quoteParagraphs < 0 || fixedParagraphs < 0 || notFixedParagraphs < 0) {
            throw new IllegalArgumentException("a paragraph count cannot be negative");
        }
    }

    /**
     * Counts the rows in one state.
     *
     * @param state the non-null state
     * @return how many rows are in it
     */
    public int count(final State state) {
        Objects.requireNonNull(state, "state");
        return (int) rows.stream().filter(row -> row.state() == state).count();
    }
}
