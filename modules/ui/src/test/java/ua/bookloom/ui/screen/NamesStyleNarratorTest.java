package ua.bookloom.ui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.Result;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.ui.BookFixtures;
import ua.bookloom.ui.ThemeTestSupport;
import ua.bookloom.ui.ViewNames;

/**
 * Start translation on Names &amp; style asks nothing about the book: a book told as "I" whose narrator's gender nobody
 * stated, with characters of unknown gender, starts the run at once, because the run's Prepare stage reads both.
 */
class NamesStyleNarratorTest extends TranslatingScreenTestBase {

    private static final List<GlossaryEntry> CHARACTERS = IntStream.rangeClosed(1, 5)
            .mapToObj(i -> GlossaryEntry.of(
                    "e" + i, "p1", "Person" + i, "Особа" + i, TermType.CHARACTER, Gender.UNKNOWN, false))
            .toList();

    // IF Start still asked who narrates or which gender each character has, THEN a person would answer a coin flip
    // before every run, and an automatic run could never start by itself.
    @Test
    void start_fiveCharactersOfUnknownGenderAndUnstatedNarrator_startsWithNoCard() throws Exception {
        projects.on(
                BOOK,
                Result.ok(BookFixtures.withNarratorHint(
                        BookFixtures.frankensteinImport(), BookFixtures.firstPersonHint())));
        openImport();
        openBook(BOOK);
        chooseTarget();
        ThemeTestSupport.onFx(() -> {
            injector.getInstance(ua.bookloom.ui.state.SettingsViewModel.class)
                    .model()
                    .set(MODEL);
            return null;
        });
        glossary.willAnswer(Result.ok(CHARACTERS));
        onFx(() -> shell.activate(ViewNames.IMPORT));
        onFx(() -> shell.activate(ViewNames.NAMES_STYLE));

        onFx(() -> button("names-style-start").fire());
        job.awaitRunStarted();

        assertThat(scene.getRoot().lookupAll(".dialog-card")).isEmpty();
        assertThat(ThemeTestSupport.onFx(() -> navigator.currentView().get())).isEqualTo(ViewNames.TRANSLATING);
    }
}
