package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.pipeline.prompt.PromptName;

/**
 * The merge at Max did not gain on the blind panel (task 7.1, design D22) and was removed (task 7.6): this keeps its
 * prompt and its call kind from coming back without a new measurement.
 */
class MergeGoneTest {

    private static final String MERGE = "MERGE";

    @Test
    void mergeIsGone_noPromptAndNoCallKindRemain() {
        assertThat(Arrays.stream(PromptName.values()).map(Enum::name)).doesNotContain(MERGE);
        assertThat(Arrays.stream(CallKind.values()).map(Enum::name)).doesNotContain(MERGE);
        assertThat(MergeGoneTest.class.getClassLoader().getResource("ua/bookloom/pipeline/prompt/merge.user.prompt"))
                .isNull();
    }
}
