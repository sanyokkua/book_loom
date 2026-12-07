package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ModelSelection;
import ua.bookloom.api.llm.ModelSettings;
import ua.bookloom.api.llm.OutputLengthField;
import ua.bookloom.api.llm.TemperatureChoice;

/** Choosing a model: what the form shows for it, what the program says about it, and following the current model. */
class ModelFormSelectTest extends ModelFormTestBase {

    // IF the loaded figure were stored as the person's choice, THEN opening a model would make the form dirty.
    @Test
    void select_loaded16384NothingStored_suggests16384AndClean() throws Exception {
        capabilities.report("ollama", "gpt-oss", null, 16384);
        buildForm();

        select(GPT_OSS);

        assertThat(onFx(() -> form.facts().get().loaded())).isEqualTo(16384);
        assertThat(draft().contextOn()).isFalse();
        assertThat(dirty()).isFalse();
        onFx(() -> {
            form.switchContext(true);
            return null;
        });
        assertThat(draft().contextText()).isEqualTo("16384");
        assertThat(dirty()).isTrue();
    }

    @Test
    void select_storedContext_showsItWithTheSwitchOnAndTheReportedFacts() throws Exception {
        modelSettings.put(ModelSettings.defaults("ollama", "gemma4:e4b")
                .withChoices(TemperatureChoice.CHOOSE, null, 16384, null, OutputLengthField.MAX_TOKENS));
        capabilities.report("ollama", "gemma4:e4b", 131072, 16384);
        buildForm();

        select(GEMMA);

        assertThat(draft().contextOn()).isTrue();
        assertThat(draft().contextText()).isEqualTo("16384");
        assertThat(onFx(() -> form.facts().get().contextLength())).isEqualTo(131072);
        assertThat(dirty()).isFalse();
    }

    @Test
    void select_structuredFromLastTest_yes() throws Exception {
        structured.record("ollama", "gemma4:e4b", true);
        buildForm();

        select(GEMMA);

        assertThat(onFx(() -> form.facts().get().structured())).isTrue();
    }

    // IF a model never tested this session showed "no", THEN a person would think it cannot answer structurally.
    @Test
    void select_noTest_structuredNull() throws Exception {
        buildForm();

        select(GEMMA);

        assertThat(onFx(() -> form.facts().get().structured())).isNull();
    }

    @Test
    void facts_testFinishesWhileShown_followsTheNewAnswer() throws Exception {
        buildForm();
        select(GEMMA);

        onFx(() -> {
            structured.record("ollama", "gemma4:e4b", false);
            return null;
        });

        assertThat(onFx(() -> form.facts().get().structured())).isFalse();
    }

    // IF a slow answer for the model left behind landed last, THEN the form would show another model's figures.
    @Test
    void select_staleLoad_ignored() throws Exception {
        capabilities.report("ollama", "gemma4:e4b", 131072, 16384);
        final CountDownLatch release = new CountDownLatch(1);
        capabilities.holdUntil("ollama", "gemma4:e4b", release);
        buildForm();
        onFx(() -> {
            form.select(GEMMA);
            return null;
        });
        select(GPT_OSS);

        release.countDown();
        pool.awaitFinished(2);
        await(() -> true);

        assertThat(onFx(() -> form.selected().get())).isEqualTo(GPT_OSS);
        assertThat(onFx(() -> form.facts().get().contextLength())).isNull();
        assertThat(onFx(() -> form.facts().get().loading())).isFalse();
    }

    // IF choosing the same model again dropped the typing, THEN coming back to the tab would lose it.
    @Test
    void select_sameModelWhileDirty_keepsTheTyping() throws Exception {
        buildForm();
        select(GEMMA);
        edit(draft -> draft.withContext(true, "4096", null));

        onFx(() -> {
            form.select(GEMMA);
            return null;
        });

        assertThat(draft().contextText()).isEqualTo("4096");
        assertThat(dirty()).isTrue();
    }

    @Test
    void discard_restoresBaseline() throws Exception {
        buildForm();
        select(GEMMA);
        edit(draft -> draft.withChoice(TemperatureChoice.OMIT).withLimit(true, "200"));

        onFx(() -> {
            form.discard();
            return null;
        });

        assertThat(draft()).isEqualTo(ModelDraft.of(ModelSettings.defaults("ollama", "gemma4:e4b")));
        assertThat(dirty()).isFalse();
    }

    @Test
    void subject_namesModelAndProvider() throws Exception {
        buildForm();
        assertThat(onFx(form::subject)).isEmpty();

        select(GEMMA);

        assertThat(onFx(form::subject)).isEqualTo("gemma4:e4b · Ollama");
    }

    // IF the form kept the model it showed first, THEN a model chosen on Providers would get the other's settings.
    @Test
    void selection_changed_loadsThatModelsStoredSettings() throws Exception {
        modelSettings.put(ModelSettings.defaults("ollama", "gemma4:e4b")
                .withChoices(TemperatureChoice.CHOOSE, null, 16384, null, OutputLengthField.MAX_TOKENS));
        buildForm();
        enterTheTab();
        adopt("gemma4:e4b");
        assertThat(draft().contextText()).isEqualTo("16384");

        adopt("gpt-oss");

        assertThat(onFx(() -> form.selected().get())).isEqualTo(GPT_OSS);
        assertThat(draft()).isEqualTo(ModelDraft.of(ModelSettings.defaults("ollama", "gpt-oss")));
        assertThat(dirty()).isFalse();
    }

    // IF the draft of the model left behind stayed, THEN Save would store it under the newly chosen model.
    @Test
    void selection_changedWhileDirty_discardsTheDraft() throws Exception {
        buildForm();
        enterTheTab();
        adopt("gemma4:e4b");
        edit(draft -> draft.withContext(true, "4096", null));

        adopt("gpt-oss");

        assertThat(draft().contextOn()).isFalse();
        assertThat(dirty()).isFalse();
        assertThat(modelSettings.updateCount()).isZero();
    }

    // IF reading the providers again re-chose the same model, THEN saving a provider would drop the model's typing.
    @Test
    void selection_providersReadAgain_keepsTheDraft() throws Exception {
        buildForm();
        enterTheTab();
        adopt("gemma4:e4b");
        edit(draft -> draft.withContext(true, "4096", null));
        final AtomicBoolean read = new AtomicBoolean();

        onFx(() -> {
            viewModel.reloadProviders(() -> read.set(true));
            return null;
        });
        await(read::get);

        assertThat(dirty()).isTrue();
        assertThat(draft().contextText()).isEqualTo("4096");
    }

    // IF the stored settings waited for the program's answer, THEN a slow server would lock the form for seconds.
    @Test
    void select_reportHeldBack_storedSettingsShownAndFormNotReading() throws Exception {
        modelSettings.put(ModelSettings.defaults("ollama", "gemma4:e4b")
                .withChoices(TemperatureChoice.CHOOSE, null, 16384, null, OutputLengthField.MAX_TOKENS));
        final CountDownLatch release = new CountDownLatch(1);
        capabilities.holdUntil("ollama", "gemma4:e4b", release);
        buildForm();

        onFx(() -> {
            form.select(GEMMA);
            return null;
        });
        await(() -> !form.reading().get());

        assertThat(draft().contextText()).isEqualTo("16384");
        assertThat(onFx(() -> form.facts().get().loading())).isTrue();
        release.countDown();
        await(() -> !form.facts().get().loading());
    }

    // IF the form kept a model whose provider was deleted, THEN Save would write a row nothing lists.
    @Test
    void selection_currentForgotten_clearsTheSelection() throws Exception {
        buildForm();
        enterTheTab();
        adopt("gemma4:e4b");

        onFx(() -> {
            viewModel.forgetCurrent();
            return null;
        });
        await(() -> form.selected().get() == null);

        assertThat(onFx(() -> form.reading().get())).isFalse();
        assertThat(dirty()).isFalse();
    }

    // What entering the Models tab does: from then on the form follows the current model.
    private void enterTheTab() {
        onFx(() -> {
            form.followCurrent();
            return null;
        });
    }

    // IF the form read a model before the tab was ever entered, THEN restoring the stored model at launch would ask
    // the server about it with nobody looking.
    @Test
    void selection_changedBeforeTheTabWasEntered_readsNothing() throws Exception {
        buildForm();

        onFx(() -> {
            viewModel.adopt(new ModelSelection("ollama", "gemma4:e4b"));
            return null;
        });
        await(() -> true);

        assertThat(onFx(() -> form.selected().get())).isNull();
        assertThat(capabilities.asked()).isEmpty();
    }

    // Makes an Ollama model the current one, as Providers does, and waits until the form has read it.
    private void adopt(final String model) throws Exception {
        onFx(() -> {
            viewModel.adopt(new ModelSelection("ollama", model));
            return null;
        });
        await(() -> form.selected().get() != null
                && model.equals(form.selected().get().modelId())
                && !form.reading().get()
                && !form.facts().get().loading());
    }
}
