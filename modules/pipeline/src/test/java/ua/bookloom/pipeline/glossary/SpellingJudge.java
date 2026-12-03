package ua.bookloom.pipeline.glossary;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.NamePolicy;
import ua.bookloom.pipeline.glossary.SuggestionReplies.Replies;
import ua.bookloom.pipeline.prompt.CallFrame;
import ua.bookloom.util.text.GlossaryKeys;

/**
 * Local-only survey seam: reads one suggestion reply with the production validator and reports, per term, how the
 * production rules stand on the rendering the reply gave.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SpellingJudge {

    /**
     * How the rules stand on one reply's rendering.
     *
     * @param target the rendering as the production reader cleaned it
     * @param standing the validator's standing, or {@code OK} for a rendering that was kept
     * @param refusal why it was refused for a retry, empty when kept
     */
    public record Verdict(String target, String standing, String refusal) {}

    /** The verdict per term of the batch; a term the reply left out, or dropped without a retry, has none. */
    public static Map<String, Verdict> judge(
            final ObjectMapper mapper,
            final String reply,
            final List<GlossaryEntry> batch,
            final CallFrame frame,
            final NamePolicy policy) {
        final Map<String, GlossaryEntry> byKey = new LinkedHashMap<>();
        batch.forEach(entry -> byKey.put(GlossaryKeys.of(entry.term()), entry));
        final TargetValidator validator = new TargetValidator(frame, policy, TargetContext.none());
        final Replies read = SuggestionReplies.read(
                mapper,
                reply,
                byKey,
                SuggestionScripts.refused(frame, policy),
                SuggestionScripts.required(frame),
                validator,
                text -> Objects.requireNonNull(TargetText.clean(text, frame.targetLanguage()), "clean"));
        final Map<String, Verdict> out = new LinkedHashMap<>();
        read.kept().forEach(kept -> out.put(kept.entry().term(), new Verdict(kept.target(), "OK", "")));
        read.refused()
                .forEach(refusal -> out.put(
                        refusal.entry().term(),
                        new Verdict(
                                refusal.rendering(),
                                validator
                                        .standing(refusal.entry(), refusal.rendering())
                                        .name(),
                                refusal.why())));
        return out;
    }
}
