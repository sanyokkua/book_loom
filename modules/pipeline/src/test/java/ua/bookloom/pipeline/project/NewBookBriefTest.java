package ua.bookloom.pipeline.project;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.inject.Guice;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.document.LanguageEvidence;
import ua.bookloom.api.document.LanguageEvidence.Verdict;
import ua.bookloom.api.persistence.SettingsRepository;
import ua.bookloom.api.settings.AppSetting;
import ua.bookloom.persistence.InMemoryPersistenceModule;

/** A new book offers the target language the person used last, unless it is the book's own language. */
class NewBookBriefTest {

    private static final LanguageEvidence ENGLISH = new LanguageEvidence("en", "en", "en", Verdict.MATCH);

    private SettingsRepository settings;

    @BeforeEach
    void setUp() {
        settings = Guice.createInjector(
                        new InMemoryPersistenceModule(),
                        binder -> binder.bind(Clock.class).toInstance(Clock.systemUTC()))
                .getInstance(SettingsRepository.class);
    }

    @Test
    void of_lastTargetUkAndEnglishBook_prefillsUk() {
        settings.put(AppSetting.LAST_TARGET_LANGUAGE, "uk");

        assertThat(NewBookBrief.of(ENGLISH, settings).targetLanguage()).isEqualTo("uk");
    }

    // Offering the book's own language as the target would ask for a translation into itself.
    @Test
    void of_lastTargetEqualsSource_leavesTargetEmpty() {
        settings.put(AppSetting.LAST_TARGET_LANGUAGE, "en");

        assertThat(NewBookBrief.of(ENGLISH, settings).targetLanguage()).isNull();
    }

    @Test
    void of_noLastTarget_leavesTargetEmpty() {
        assertThat(NewBookBrief.of(ENGLISH, settings).targetLanguage()).isNull();
    }
}
