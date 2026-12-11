package ua.bookloom.ui.state;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.NarratorHint;
import ua.bookloom.api.project.NarratorPerson;

/**
 * Follows the open book's narrator hint for the Book Brief: whether the notice that the narrator's gender is not stated
 * is shown, and the one change the hint makes on its own, preselecting "first person", marked likely, while the
 * narrator is still unspecified. The gender is never chosen here; the run's Prepare stage reads it from the book. FX
 * thread only.
 */
@Slf4j
final class NarratorNotice {

    private final CurrentProject project;
    private final Consumer<UnaryOperator<BookBrief>> preselect;
    private final ReadOnlyBooleanWrapper shown = new ReadOnlyBooleanWrapper(false);

    NarratorNotice(final CurrentProject project, final Consumer<UnaryOperator<BookBrief>> preselect) {
        this.project = Objects.requireNonNull(project, "project");
        this.preselect = Objects.requireNonNull(preselect, "preselect");
        project.book().addListener((observed, was, now) -> onHint());
        project.brief().addListener((observed, was, now) -> derive(now));
        project.narratorHint().addListener((observed, was, now) -> onHint());
        onHint();
    }

    ReadOnlyBooleanProperty shown() {
        return shown.getReadOnlyProperty();
    }

    private void onHint() {
        final @Nullable NarratorHint hint = project.narratorHint().get();
        final @Nullable BookBrief brief = project.brief().get();
        if (isFirstPerson(hint) && brief != null && brief.narrator().person() == NarratorPerson.UNSPECIFIED) {
            log.debug("narrator preselected as first person from the detected narration");
            preselect.accept(held -> BriefRebuild.preselected(held, NarratorPerson.FIRST));
        }
        derive(project.brief().get());
    }

    // Shown while the source was found to be told as "I" (the pipeline's rule for a mixed book: at least a quarter of
    // the judged chapters) and the brief neither states the gender nor says the narrator is third person.
    private void derive(final @Nullable BookBrief brief) {
        final boolean now = isFirstPerson(project.narratorHint().get())
                && brief != null
                && brief.narrator().person() != NarratorPerson.THIRD
                && brief.narrator().gender() == Gender.UNKNOWN;
        shown.set(now);
        log.debug("narrator notice shown: {}", now);
    }

    private static boolean isFirstPerson(final @Nullable NarratorHint hint) {
        return hint != null && hint.hasFirstPersonShare();
    }
}
