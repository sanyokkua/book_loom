package ua.bookloom.ui.dialog;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/** A hand-written {@link TargetLanguagePrompt} that records each question and lets the test answer the last one. */
public final class RecordingTargetLanguagePrompt implements TargetLanguagePrompt {

    /** One question asked: the book's source language and the targets its other projects already have. */
    public record Asked(@Nullable String source, List<String> used) {}

    private final List<Asked> asked = new CopyOnWriteArrayList<>();
    private volatile @Nullable Consumer<String> onChosen;
    private volatile @Nullable Runnable onCancelled;

    @Override
    public void ask(
            final @Nullable String sourceTag,
            final List<String> usedTargets,
            final Consumer<String> chosen,
            final Runnable cancelled) {
        asked.add(new Asked(sourceTag, List.copyOf(usedTargets)));
        onChosen = chosen;
        onCancelled = cancelled;
    }

    /** Presses Start translation on the last question with this language. */
    public void choose(final String tag) {
        require(onChosen).accept(tag);
    }

    /** Closes the last question with Cancel or Escape. */
    public void cancel() {
        require(onCancelled).run();
    }

    /** The questions asked, oldest first. */
    public List<Asked> asked() {
        return List.copyOf(asked);
    }

    private static <T> T require(final @Nullable T answer) {
        if (answer == null) {
            throw new IllegalStateException("nothing was asked");
        }
        return answer;
    }
}
