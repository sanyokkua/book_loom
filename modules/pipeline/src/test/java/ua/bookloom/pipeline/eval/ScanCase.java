package ua.bookloom.pipeline.eval;

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A deterministic scan case of the real-run corpus: a few synthetic lines repeated as a book repeats them, and what the
 * production scan must and must not propose. The names the model scan is given are decided here, before any model is
 * asked.
 *
 * @param id the case id
 * @param lines the English lines, in order
 * @param repeat how many times the lines repeat, so a term clears the scan's counting thresholds
 * @param mustPropose the terms the scan must propose, as it writes them
 * @param mustNotPropose the terms the scan must not propose: generic words that are no name
 * @param knownFailure whether production proposes wrongly today; reported outside every rate, and the test fails once
 *     the scan is right so the flag is dropped with the fix
 * @param fixedBy the task that fixes a known failure
 * @param rationale why the case exists
 */
record ScanCase(
        String id,
        List<String> lines,
        int repeat,
        List<String> mustPropose,
        List<String> mustNotPropose,
        boolean knownFailure,
        @Nullable String fixedBy,
        String rationale) {

    /** Rejects missing parts and copies the lists. */
    ScanCase {
        Objects.requireNonNull(id, "id");
        lines = List.copyOf(lines);
        mustPropose = List.copyOf(mustPropose);
        mustNotPropose = List.copyOf(mustNotPropose);
    }
}
