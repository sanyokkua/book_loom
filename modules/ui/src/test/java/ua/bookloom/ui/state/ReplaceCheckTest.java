package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.ui.ShortPathProbe;
import ua.bookloom.ui.dialog.RecordingConfirmPrompt;

/** The replace question names each taken file on its own line, in the short form the Export screen shows. */
class ReplaceCheckTest {

    // IF the question held whole paths, THEN a label would break them at any space inside a folder name.
    @Test
    void ask_twoTakenFiles_listsEachShortenedPathOnItsOwnLine() {
        final RecordingConfirmPrompt prompt = new RecordingConfirmPrompt();
        final Path book = Path.of("/").resolve("books").resolve("Glass Harbour").resolve("a.uk.epub");
        final Path glossary =
                Path.of("/").resolve("books").resolve("Glass Harbour").resolve("a.uk.glossary.csv");

        new ReplaceCheck(prompt).ask(List.of(book, glossary), () -> {});

        final String lines = (String) prompt.textArgs().getFirst().get(1);
        assertThat(lines.lines().toList()).hasSize(2);
        assertThat(lines.lines().findFirst().orElseThrow()).contains("\u00A0▸ ").doesNotContain("Glass Harbour");
        assertThat(ShortPathProbe.plain(lines))
                .isEqualTo(ShortPath.of(book, Path.of(System.getProperty("user.home")))
                                .text()
                        + "\n"
                        + ShortPath.of(glossary, Path.of(System.getProperty("user.home")))
                                .text());
    }
}
