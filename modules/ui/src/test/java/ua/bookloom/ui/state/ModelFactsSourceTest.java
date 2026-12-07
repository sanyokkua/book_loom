package ua.bookloom.ui.state;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.bookloom.ui.ThemeTestSupport.onFx;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.llm.ModelSelection;

/** The facts of the model a place describes: read when a model is followed, the latest one winning. */
class ModelFactsSourceTest extends ModelFormTestBase {

    private static final ModelSelection E4B = new ModelSelection("ollama", "gemma4:e4b");
    private static final ModelSelection OSS = new ModelSelection("ollama", "gpt-oss");

    // IF a slow answer for the model left behind landed last, THEN the picker would describe a model it no longer
    // holds.
    @Test
    void follow_olderAnswerArrivesLast_isDropped() throws Exception {
        capabilities.report("ollama", "gemma4:e4b", 131072, 16384);
        capabilities.report("ollama", "gpt-oss", 4096, null);
        final CountDownLatch release = new CountDownLatch(1);
        capabilities.holdUntil("ollama", "gemma4:e4b", release);
        final ModelFactsSource source = buildFactsSource();
        onFx(() -> {
            source.follow(E4B);
            return null;
        });
        await(() -> capabilities.asked().contains("ollama/gemma4:e4b"));
        onFx(() -> {
            source.follow(OSS);
            return null;
        });
        await(() -> !source.facts().get().loading());

        release.countDown();
        pool.awaitFinished(4);
        await(() -> true);

        assertThat(onFx(() -> source.followed().get())).isEqualTo(OSS);
        assertThat(onFx(() -> source.facts().get().contextLength())).isEqualTo(4096);
        assertThat(onFx(() -> source.facts().get().loaded())).isNull();
    }

    // IF a throwing provider left the facts loading, THEN the picker would show a spinner that never ends.
    @Test
    void follow_reportThrows_endsLoadingWithNoFacts() throws Exception {
        capabilities.throwOnReport(new IllegalStateException("the adapter broke"));
        final ModelFactsSource source = buildFactsSource();

        onFx(() -> {
            source.follow(E4B);
            return null;
        });

        await(() -> !source.facts().get().loading());
        assertThat(onFx(() -> source.facts().get().contextLength())).isNull();
    }

    // IF a throwing store left the facts loading, THEN the server would never be asked and the spinner never end.
    @Test
    void follow_storeThrows_stillAsksTheServerAndEndsLoading() throws Exception {
        capabilities.report("ollama", "gemma4:e4b", 131072, null);
        modelSettings.duringFind(() -> {
            throw new IllegalStateException("the store broke");
        });
        final ModelFactsSource source = buildFactsSource();

        onFx(() -> {
            source.follow(E4B);
            return null;
        });

        await(() -> !source.facts().get().loading());
        assertThat(onFx(() -> source.facts().get().contextLength())).isEqualTo(131072);
    }

    // IF a refused task left the facts loading, THEN a closing window would leave a picker loading for good.
    @Test
    void follow_executorRefusesTheTask_endsLoadingWithNoFacts() throws Exception {
        final ExecutorService closed = Executors.newSingleThreadExecutor();
        closed.shutdown();
        final ModelFactsSource source = onFx(() -> new ModelFactsSource(sources(), closed, closed));

        onFx(() -> {
            source.follow(E4B);
            return null;
        });

        assertThat(onFx(() -> source.facts().get().loading())).isFalse();
    }
}
