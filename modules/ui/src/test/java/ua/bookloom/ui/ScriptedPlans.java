package ua.bookloom.ui;

import static ua.bookloom.ui.ScriptedProjects.notScripted;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import javafx.application.Platform;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.BookPlan;

/** What {@link ScriptedProjectService#plan} answers, and a record of who asked for a plan and on which thread. */
final class ScriptedPlans {

    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final List<Boolean> onFxThread = new CopyOnWriteArrayList<>();
    private volatile Result<BookPlan> answer = notScripted();

    Result<BookPlan> plan(final String projectId) {
        calls.add(Objects.requireNonNull(projectId, "projectId"));
        onFxThread.add(Platform.isFxApplicationThread());
        return answer;
    }

    void answer(final Result<BookPlan> next) {
        answer = Objects.requireNonNull(next, "next");
    }

    List<String> calls() {
        return List.copyOf(calls);
    }

    List<Boolean> onFxThread() {
        return List.copyOf(onFxThread);
    }
}
