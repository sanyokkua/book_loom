package ua.bookloom.ui.state;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import javafx.beans.property.ReadOnlyObjectWrapper;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelSelection;

/**
 * Keeps the run notice that names the input a start is missing — the book or the model — in step with what the person
 * has supplied: set when a start is refused, withdrawn the moment that input exists, so a ready start never reads as
 * refused. A missing target language is never published (design D23): the two screens with a Start are locked without
 * one, and Import asks for it before it starts, so a start that still lacks it is refused without a notice.
 * FX thread only.
 */
@Slf4j
final class MissingInputNotice {

    private final ReadOnlyObjectWrapper<@Nullable RunNotice> notice;
    private final CurrentProject current;
    private final SettingsViewModel settings;

    MissingInputNotice(
            final ReadOnlyObjectWrapper<@Nullable RunNotice> notice,
            final CurrentProject current,
            final SettingsViewModel settings) {
        this.notice = Objects.requireNonNull(notice, "notice");
        this.current = Objects.requireNonNull(current, "current");
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * Refuses a start that lacks an input.
     *
     * @return the chosen model when nothing is missing, or empty after publishing the notice that names the first
     *     missing input (none for a missing target language)
     */
    Optional<ModelSelection> refuseIfMissing() {
        final Optional<ModelSelection> selection = settings.selection();
        final Optional<RunNotice.Input> missing =
                RunNotice.Input.firstMissing(current.brief().get(), selection.isPresent());
        if (missing.isPresent() && missing.get() == RunNotice.Input.TARGET_LANGUAGE) {
            log.debug("run refused: the target language is missing; its steps are locked, so no notice is published");
            return Optional.empty();
        }
        if (missing.isPresent()) {
            log.debug("run refused: {} is missing", missing.get());
            notice.set(new RunNotice.MissingInput(missing.get()));
            return Optional.empty();
        }
        notice.set(null);
        return selection;
    }

    void modelTextChanged() {
        clearIfSupplied(RunNotice.Input.MODEL, () -> settings.selection().isPresent());
    }

    void bookChanged(final @Nullable OpenedBook book) {
        clearIfSupplied(RunNotice.Input.BOOK, () -> book != null);
    }

    // Withdraws a refusal that named the input once that input exists.
    private void clearIfSupplied(final RunNotice.Input input, final BooleanSupplier supplied) {
        if (notice.get() instanceof RunNotice.MissingInput(var which) && which == input && supplied.getAsBoolean()) {
            log.debug("{} is now supplied: withdrawing the missing-input notice", input);
            notice.set(null);
        }
    }
}
