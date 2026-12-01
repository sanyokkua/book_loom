package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.List;
import org.junit.jupiter.api.Test;
import ua.bookloom.pipeline.proofread.Mark;
import ua.bookloom.pipeline.proofread.Mark.Tier;

class BookRunMeasuresTest {

    @Test
    void reasonPrefixes_marksWithRepeatedAndColonlessReasons_countsEachMarkOncePerPrefix() {
        final List<Mark> marks = List.of(
                new Mark("m1", Tier.MARKED, List.of("name form missing: A → B", "gender ending against: x")),
                new Mark("m2", Tier.MARKED, List.of("name form missing: C → D", "name form missing: E → F")),
                new Mark("m3", Tier.DOUBTFUL, List.of("no colon here")));

        assertThat(BookRunMeasures.reasonPrefixes(marks))
                .containsExactly(
                        entry("gender ending against", 1), entry("name form missing", 2), entry("no colon here", 1));
    }
}
