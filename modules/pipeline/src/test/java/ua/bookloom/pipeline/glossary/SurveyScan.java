package ua.bookloom.pipeline.glossary;

import java.util.List;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import ua.bookloom.pipeline.index.BookIndex;

/**
 * Local-only survey seam: the scan exactly as the names pass runs it (the reading overload, the proposal minimum), which
 * the package-private overload hides from the eval package.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SurveyScan {

    /** The candidates the names pass would propose for the book's story. */
    public static List<NameCandidate> forNamesPass(final BookIndex index, @Nullable final String sourceLanguage) {
        return FrequencyScan.candidates(index, index.story(), FrequencyScan.PROPOSAL_MIN_COUNT, sourceLanguage, true);
    }
}
