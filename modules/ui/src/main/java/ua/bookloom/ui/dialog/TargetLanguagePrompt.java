package ua.bookloom.ui.dialog;

import java.util.List;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * The Translate into which language? card asked when an automatic translation is started on a book whose brief has no
 * target language; an interface so its caller can be tested against a recording fake.
 */
public interface TargetLanguagePrompt {

    /**
     * Asks for the target language. Escape and Cancel run {@code cancelled}. FX thread only.
     *
     * @param sourceTag the book's source language, never offered as a target; {@code null} while it is found out from
     *     the text
     * @param usedTargets the targets the book's other projects already have; Start stays off for each of them
     * @param onChosen what Start translation does with the chosen tag
     * @param cancelled what Cancel or Escape does
     */
    void ask(@Nullable String sourceTag, List<String> usedTargets, Consumer<String> onChosen, Runnable cancelled);
}
