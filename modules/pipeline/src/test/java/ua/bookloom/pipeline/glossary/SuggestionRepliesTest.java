package ua.bookloom.pipeline.glossary;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Judge;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Standing;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Suggestion;
import ua.bookloom.util.lang.Script;

/** What a suggestion reply may write: one usable rendering per term of its batch, nothing else. */
class SuggestionRepliesTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final GlossaryEntry HALE =
            GlossaryEntry.of("p1:hale", "p1", "Hale", null, TermType.CHARACTER, Gender.UNKNOWN, false);
    private static final Map<String, GlossaryEntry> BATCH = Map.of("hale", HALE);

    private static List<Suggestion> read(final String target) {
        return readOpen(
                MAPPER,
                "{\"suggestions\":[{\"term\":\"Hale\",\"target\":\"" + target + "\",\"gender\":\"male\"}]}",
                BATCH,
                Script.LATIN,
                null);
    }

    @Test
    void read_cleanRendering_keepsItStripped() {
        assertThat(read("  Гейл "))
                .extracting(Suggestion::entry, Suggestion::target)
                .containsExactly(tuple(HALE, "Гейл"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "Гейл\\nГейлі",
                "⟦g0⟧ Гейл",
                "Hale",
                "Гейлs",
                "Гейллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллллл"
            })
    void read_unusableRendering_isDropped(final String target) {
        assertThat(read(target)).isEmpty();
    }

    @Test
    void read_latinLookAlikeInsideACyrillicWord_isRepairedAndKept() {
        assertThat(read("Гeйл")).extracting(Suggestion::target).containsExactly("Гейл");
    }

    @Test
    void read_anyScriptAllowed_keepsALatinRendering() {
        final List<Suggestion> kept = readOpen(
                MAPPER,
                "{\"suggestions\":[{\"term\":\"hale\",\"target\":\"Hale\",\"gender\":\"x\"}]}",
                BATCH,
                null,
                null);

        assertThat(kept).extracting(Suggestion::target).containsExactly("Hale");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"suggestions\":[{\"term\":\"Moreau\",\"target\":\"Моро\",\"gender\":\"male\"}]}",
                "{\"verdicts\":[]}",
                "not json at all"
            })
    void read_termOutsideTheBatchOrNoSuggestions_keepsNothing(final String reply) {
        assertThat(readOpen(MAPPER, reply, BATCH, null, null)).isEmpty();
    }

    private static List<Suggestion> readIn(final String target, final Script targetScript) {
        return readOpen(
                MAPPER,
                "{\"suggestions\":[{\"term\":\"Hale\",\"target\":\"" + target + "\",\"gender\":\"male\"}]}",
                BATCH,
                null,
                targetScript);
    }

    // IF a suggestion in another script were kept, THEN the glossary would hold a name no draft can match.
    @ParameterizedTest
    @ValueSource(strings = {"والدو", "Hale", "Гейлs"})
    void read_letterOutsideTheTargetScript_isDropped(final String target) {
        assertThat(readIn(target, Script.CYRILLIC)).isEmpty();
    }

    @Test
    void read_renderingInTheTargetScript_isKept() {
        assertThat(readIn("Гейл-Мак'Грегор", Script.CYRILLIC))
                .extracting(Suggestion::target)
                .containsExactly("Гейл-Мак'Грегор");
    }

    // A name kept as written is locked by rule: its rendering is final, but the suggested gender the person never
    // confirmed stays a suggestion (15i review).
    @Test
    void onto_brandLockedByRule_keepsASuggestedGenderSuggested() {
        final GlossaryEntry held = GlossaryEntry.of(
                        "p:orrel", "p", "Orrel", null, TermType.CHARACTER, Gender.UNKNOWN, false)
                .withSuggestedGender(Gender.MALE);

        final GlossaryEntry written = new Suggestion(held, "Orrel")
                .locking(new LockRule.Basis(true, false, false, true), true)
                .onto(held);

        assertThat(written.locked()).isTrue();
        assertThat(written.target()).isEqualTo("Orrel");
        assertThat(written.genderOrigin()).isEqualTo(ua.bookloom.api.project.Origin.LIKELY);
    }

    /** Reads as the glossary's suggestion step does, with a judge that leaves every rendering to the script rules. */
    private static List<Suggestion> readOpen(
            final ObjectMapper mapper,
            final String reply,
            final Map<String, GlossaryEntry> batch,
            final @Nullable Script sourceScript,
            final @Nullable Script targetScript) {
        final Judge open = new Judge() {
            @Override
            public Standing standing(final GlossaryEntry entry, final String rendering) {
                return Standing.OPEN;
            }

            @Override
            public @Nullable String suggestionRefusal(final GlossaryEntry entry, final String rendering) {
                return null;
            }
        };
        return SuggestionReplies.read(mapper, reply, batch, sourceScript, targetScript, open, UnaryOperator.identity())
                .kept();
    }
}
