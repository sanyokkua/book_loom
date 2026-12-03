package ua.bookloom.pipeline.eval;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.bookloom.api.Result;
import ua.bookloom.api.llm.ChatModel;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.ForeignPassagePolicy;
import ua.bookloom.api.project.Gender;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.api.project.TermType;
import ua.bookloom.pipeline.eval.StageProbe.Call;
import ua.bookloom.pipeline.glossary.BookSlice;
import ua.bookloom.pipeline.glossary.SpellingJudge;
import ua.bookloom.pipeline.glossary.SpellingJudge.Verdict;
import ua.bookloom.pipeline.glossary.SuggestTargets;
import ua.bookloom.pipeline.index.IndexTestBooks;
import ua.bookloom.pipeline.prompt.CallFrame;
import ua.bookloom.pipeline.prompt.JsonReplies;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.prompt.StyleSheet;
import ua.bookloom.util.text.GlossaryKeys;

/**
 * Local-only survey of how the production name-spelling request ({@link SuggestTargets}, default name policy
 * Transliterate) spells real names: per term the raw first reply, the production validator's standing and refusal
 * for it, the retry's reply when one was asked, and the final target. {@code BOOKLOOM_SURVEY_TERMS} is a JSONL of
 * {@code {"id","term","lang","target"}} (optional {@code "type"}, default CHARACTER); the model is
 * {@code BOOKLOOM_EVAL_MODEL}. Output: {@code BOOKLOOM_SURVEY_OUT} (default {@code .temporary_context/name-survey}),
 * one {@code spelling-<model>-<src>-<tgt>.jsonl} per language pair. The names carry no book sentences, so the
 * request has no example sentences, unlike a run over a book.
 */
@Slf4j
@Tag("promptEval")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_EVAL_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "BOOKLOOM_SURVEY_TERMS", matches = ".+")
class NameSpellingSurveyTest {

    private static final int BATCH = 20;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String NEUTRAL_SENTENCE = "The day was long.";

    /** One term of the input. */
    private record Term(String id, String term, String lang, String target, TermType type) {}

    @Test
    void spelling_realModel_recordsEveryTermsReplyAndVerdict() throws IOException {
        final String model = System.getenv().getOrDefault("BOOKLOOM_EVAL_MODEL", PromptEvalTest.DEFAULT_MODEL);
        final Path out = outDir();
        final Map<String, List<Term>> pairs =
                readTerms(Path.of(Objects.requireNonNull(System.getenv("BOOKLOOM_SURVEY_TERMS")))).stream()
                        .collect(Collectors.groupingBy(
                                t -> t.lang() + "-" + t.target(), LinkedHashMap::new, Collectors.toList()));
        final ChatModel chat = PromptEvalTest.chatModel(model);
        for (final Map.Entry<String, List<Term>> pair : pairs.entrySet()) {
            final String name = "spelling-" + model.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + pair.getKey() + ".jsonl";
            final List<String> lines = spell(chat, pair.getValue());
            Files.write(out.resolve(name), lines);
            log.info("Spelling survey pair={} terms={} file={}", pair.getKey(), lines.size(), name);
        }
        assertThat(pairs).isNotEmpty();
    }

    private static Path outDir() throws IOException {
        final Path repoRoot = EvalProvenance.repoRoot();
        final String asked = System.getenv("BOOKLOOM_SURVEY_OUT");
        final Path dir =
                asked == null || asked.isBlank() ? repoRoot.resolve(".temporary_context/name-survey") : Path.of(asked);
        assertThat(EvalOutput.isSafeForBookText(dir, repoRoot))
                .as("survey output stays under .temporary_context: " + dir)
                .isTrue();
        return Files.createDirectories(dir);
    }

    private static List<Term> readTerms(final Path file) throws IOException {
        final List<Term> terms = new ArrayList<>();
        for (final String line : Files.readAllLines(file)) {
            if (line.isBlank()) {
                continue;
            }
            final JsonNode node = MAPPER.readTree(line);
            terms.add(new Term(
                    node.path("id").asText(),
                    node.path("term").asText(),
                    node.path("lang").asText(),
                    node.path("target").asText(),
                    TermType.valueOf(node.path("type").asText("CHARACTER"))));
        }
        return terms;
    }

    private static List<String> spell(final ChatModel chat, final List<Term> terms) {
        final List<String> lines = new ArrayList<>();
        for (int from = 0; from < terms.size(); from += BATCH) {
            lines.addAll(spellBatch(chat, terms.subList(from, Math.min(terms.size(), from + BATCH))));
        }
        return lines;
    }

    private static List<String> spellBatch(final ChatModel chat, final List<Term> batch) {
        final Term first = batch.getFirst();
        log.debug("Spelling survey batch size={} pair={}-{}", batch.size(), first.lang(), first.target());
        final CallFrame frame = new CallFrame(
                first.lang(),
                first.target(),
                StyleSheet.from(BookBrief.defaults(first.lang())),
                ForeignPassagePolicy.KEEP);
        final List<GlossaryEntry> entries = batch.stream()
                .map(t -> GlossaryEntry.of(t.id(), "survey", t.term(), null, t.type(), Gender.UNKNOWN, false))
                .toList();
        final StageProbe probe = new StageProbe(chat);
        final BookSlice story =
                BookSlice.story(IndexTestBooks.ofSegments(List.of(EvalProject.segment(0, NEUTRAL_SENTENCE))));
        final Result<List<GlossaryEntry>> answered = new SuggestTargets(new PromptTemplates(), MAPPER)
                .suggestOnto(entries, story, frame, NamePolicy.TRANSLITERATE, probe.calls(first.target()));
        final List<String> replies = probe.callsSince(0).stream()
                .filter(call -> call.request().callKind() == CallKind.SUGGEST_TARGETS && !call.failed())
                .map(Call::reply)
                .toList();
        final Map<String, String> finals = finalTargets(answered);
        return batch.stream()
                .map(t -> line(t, entries, replies, frame, finals, answered).toString())
                .toList();
    }

    private static Map<String, String> finalTargets(final Result<List<GlossaryEntry>> answered) {
        final Map<String, String> finals = new LinkedHashMap<>();
        if (answered.isOk()) {
            Objects.requireNonNull(answered.data()).stream()
                    .filter(GlossaryEntry::isSuggested)
                    .forEach(entry -> finals.put(entry.id(), entry.target()));
        }
        return finals;
    }

    private static ObjectNode line(
            final Term term,
            final List<GlossaryEntry> entries,
            final List<String> replies,
            final CallFrame frame,
            final Map<String, String> finals,
            final Result<List<GlossaryEntry>> answered) {
        final String key = GlossaryKeys.of(term.term());
        final List<String> mentioning =
                replies.stream().filter(reply -> rawTarget(reply, key) != null).toList();
        final ObjectNode line = MAPPER.createObjectNode()
                .put("id", term.id())
                .put("term", term.term())
                .put("lang", term.lang())
                .put("target", term.target())
                .put("callFailed", answered.isErr());
        put(line, "first", mentioning.isEmpty() ? null : mentioning.getFirst(), key, entries, frame);
        line.put("retried", mentioning.size() > 1);
        put(line, "retry", mentioning.size() > 1 ? mentioning.get(1) : null, key, entries, frame);
        line.put("final", finals.get(term.id()));
        return line;
    }

    private static void put(
            final ObjectNode line,
            final String prefix,
            @Nullable final String reply,
            final String key,
            final List<GlossaryEntry> entries,
            final CallFrame frame) {
        line.put(prefix + "Raw", reply == null ? null : rawTarget(reply, key));
        if (reply == null) {
            return;
        }
        final Verdict verdict =
                SpellingJudge.judge(MAPPER, reply, entries, frame, NamePolicy.TRANSLITERATE).entrySet().stream()
                        .filter(e -> GlossaryKeys.of(e.getKey()).equals(key))
                        .map(Map.Entry::getValue)
                        .findFirst()
                        .orElse(null);
        line.put(prefix + "Standing", verdict == null ? "DROPPED" : verdict.standing());
        line.put(prefix + "Refusal", verdict == null ? null : verdict.refusal());
    }

    // The target exactly as the reply wrote it, before any cleaning or rule.
    private static @Nullable String rawTarget(final String reply, final String key) {
        final JsonNode suggestions = JsonReplies.tolerant(MAPPER, reply)
                .map(root -> root.path("suggestions"))
                .orElse(null);
        if (suggestions == null || !suggestions.isArray()) {
            return null;
        }
        for (final JsonNode node : suggestions) {
            if (GlossaryKeys.of(node.path("term").asText("")).equals(key)) {
                return node.path("target").asText("");
            }
        }
        return null;
    }
}
