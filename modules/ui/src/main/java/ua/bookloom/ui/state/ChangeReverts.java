package ua.bookloom.ui.state;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.property.ObjectProperty;
import javafx.collections.ObservableList;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.EntryChanges;
import ua.bookloom.api.pipeline.GlossaryService;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.ui.i18n.ErrorWords;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/**
 * Puts one row of an operation's results back through the same service calls the screen's own edits use: an added row
 * is removed, a removed row is added again with its entry, a changed row is set back to what it was. The screen's rows
 * and marks follow once the service has stored it; a refusal is reported in place and leaves the row as it is. A changed
 * row that no longer holds what the operation wrote (the person edited it since) is not put back, so a hand edit is
 * never overwritten silently. FX thread only.
 *
 * @param glossary the port the glossary rows are written through
 * @param calls the background calls the writes run on
 * @param rows the glossary table's rows
 * @param marks the rows marked as changed by the last operation
 * @param notice the line the screen reports in place
 * @param project the project the screen shows now
 * @param messages the texts of the refusal line
 */
@Slf4j
record ChangeReverts(
        GlossaryService glossary,
        GlossaryCalls calls,
        ObservableList<GlossaryEntry> rows,
        ChangeMarks marks,
        ObjectProperty<@Nullable GlossaryNotice> notice,
        Supplier<String> project,
        Messages messages) {

    ChangeResults.Reversal removeName(final GlossaryEntry added) {
        return done -> write(
                "revert added name",
                () -> glossary.remove(added.projectId(), added.id()),
                added.projectId(),
                gone -> {
                    rows.removeIf(row -> row.id().equals(added.id()));
                    marks.glossary().unmark(added.id());
                },
                done);
    }

    ChangeResults.Reversal addName(final GlossaryEntry removed) {
        return done -> write(
                "revert removed name",
                () -> glossary.add(removed),
                removed.projectId(),
                back -> {
                    if (GlossaryEdits.indexOf(rows, back.id()) < 0) {
                        rows.add(back);
                    }
                },
                done);
    }

    ChangeResults.Reversal setNameBack(final EntryChanges.Change<GlossaryEntry> change) {
        final GlossaryEntry before = change.before();
        return done -> {
            final int now = GlossaryEdits.indexOf(rows, before.id());
            if (now >= 0 && !rows.get(now).equals(change.after())) {
                refuseEdited(before.term(), done);
                return;
            }
            write(
                    "revert changed name",
                    () -> glossary.update(before),
                    before.projectId(),
                    stored -> {
                        final int at = GlossaryEdits.indexOf(rows, stored.id());
                        if (at >= 0) {
                            rows.set(at, stored);
                        }
                        marks.glossary().unmark(stored.id());
                    },
                    done);
        };
    }

    private void refuseEdited(final String term, final Consumer<Boolean> done) {
        log.warn("revert of a changed row refused: the row was edited after the operation");
        log.trace("revert refused for term '{}'", term);
        notice.set(
                new GlossaryNotice(GlossaryNotice.Level.ERROR, messages.get(MessageKey.RESULTS_REVERT_EDITED, term)));
        done.accept(false);
    }

    private <T> void write(
            final String what,
            final Supplier<Result<T>> work,
            final String projectId,
            final Consumer<T> onStored,
            final Consumer<Boolean> done) {
        log.debug("{} of project {} started", what, projectId);
        calls.run(what, work, answer -> {
            final AppError failure = answer.error();
            if (failure != null) {
                log.warn("{} failed with {}", what, failure.code());
                notice.set(new GlossaryNotice(GlossaryNotice.Level.ERROR, ErrorWords.message(messages, failure)));
                done.accept(false);
                return;
            }
            if (projectId.equals(project.get())) {
                onStored.accept(Objects.requireNonNull(answer.data(), "data"));
            }
            done.accept(true);
        });
    }
}
