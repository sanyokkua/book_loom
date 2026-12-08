package ua.bookloom.ui.dialog;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A hand-written {@link ConfirmPrompt} that records each question and confirms none. */
public final class RecordingConfirmPrompt implements ConfirmPrompt {

    private final List<Question> asked = new CopyOnWriteArrayList<>();

    private final List<List<Object>> texts = new CopyOnWriteArrayList<>();

    @Override
    public void ask(
            final Question question,
            final List<Object> titleArgs,
            final List<Object> textArgs,
            final Runnable confirmed) {
        asked.add(question);
        texts.add(List.copyOf(textArgs));
    }

    public List<List<Object>> textArgs() {
        return List.copyOf(texts);
    }

    public List<Question> asked() {
        return List.copyOf(asked);
    }
}
