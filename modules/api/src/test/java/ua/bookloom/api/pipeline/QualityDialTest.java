package ua.bookloom.api.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.bookloom.api.llm.ModelProfile;

class QualityDialTest {

    // A small model's proofread costs a quarter of the run for about 1 % of changed text, so it starts at Fast.
    @ParameterizedTest
    @CsvSource({"SMALL, FAST", "LARGE, BALANCED"})
    void forTier_sizeClass_givesTheStartingDial(final ModelProfile.Tier tier, final QualityDial expected) {
        assertThat(QualityDial.forTier(tier)).isEqualTo(expected);
    }
}
