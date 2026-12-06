package ua.bookloom.pipeline.context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.pipeline.CallKind;
import ua.bookloom.pipeline.prompt.PromptName;
import ua.bookloom.pipeline.prompt.PromptTemplates;
import ua.bookloom.pipeline.prompt.ProofreadInstruction;

/**
 * Writes the call's own blocks of a translate-family prompt (design D8): block 11 from the repair and format re-ask
 * templates, block 12 from the translate template (a proofread call's from the proofread template and the target's
 * instruction) and block 13's items, so the wording of each is the catalogue's, never code.
 */
@Slf4j
final class CallBlocks {

    private static final String TEXT = "{text}";
    private static final String REASON = "{reason}";

    private final PromptTemplates templates;
    private final BlockWords words;

    CallBlocks(final PromptTemplates templates, final BlockWords words) {
        this.templates = templates;
        this.words = words;
    }

    // Block 12: the translate task, a proofread call's minimal-edit instruction and rules from the target's file, or a
    // merge's task over its numbered drafts.
    String task(final CallKind kind, @Nullable final String source, final String target, final KindExtra extra) {
        if (kind == CallKind.MERGE) {
            log.debug("Plan {}: {} drafts", kind, extra.drafts().size());
            return templates
                    .renderUser(PromptName.MERGE, Map.of("drafts", numbered(extra.drafts())))
                    .strip();
        }
        if (kind == CallKind.PROOFREAD) {
            final ProofreadInstruction.Block block = templates.proofreadBlock(source, target);
            final Map<String, String> values = new HashMap<>();
            values.put("instruction", block.instruction());
            values.put("rules", block.rules());
            return templates.renderUser(PromptName.PROOFREAD, values).strip();
        }
        return templates
                .renderUser(PromptName.TRANSLATE, RunFrames.languageSlots(source, target))
                .strip();
    }

    // Numbered as the merge task counts them; never in item markup, so a reader of the items sees the source alone.
    private static String numbered(final List<String> drafts) {
        final List<String> lines = new ArrayList<>();
        for (int index = 0; index < drafts.size(); index++) {
            lines.add((index + 1) + ". " + drafts.get(index));
        }
        return String.join("\n", lines);
    }

    // Block 11: a repair's previous attempt and defects, a re-ask's rejected reply and diagnosis, and a note.
    String kindExtra(final CallKind kind, final Focus focus, final KindExtra extra) {
        final List<String> parts = new ArrayList<>();
        if (kind == CallKind.REPAIR) {
            final List<String> defects = defects(focus);
            log.debug(
                    "Plan {}: {} defect lines, previous attempt {}",
                    kind,
                    defects.size(),
                    extra.previousAttempt() != null);
            if (!defects.isEmpty() || extra.previousAttempt() != null) {
                final Map<String, String> values = new HashMap<>();
                values.put("defects", String.join("\n", defects));
                values.put("previousAttempt", Objects.toString(extra.previousAttempt(), ""));
                parts.add(templates.renderUser(PromptName.REPAIR, values).strip());
            }
        }
        final @Nullable String rejected = extra.rejectedReply();
        if (kind == CallKind.STRUCTURAL_REPAIR && rejected != null) {
            log.debug("Plan {}: re-ask of a {}-character reply", kind, rejected.length());
            parts.add(templates
                    .renderUser(
                            PromptName.FORMAT_REASK, Map.of("rejectedReply", rejected, "diagnostic", extra.diagnosis()))
                    .strip());
        }
        if (!extra.note().isBlank()) {
            parts.add(words.get(BlockWords.NOTE_HEADING) + "\n" + extra.note().strip());
        }
        return String.join("\n\n", parts);
    }

    // A proofread item is named by its segment's id, so a reply answers the segment, never a position in the window.
    private List<String> proofreadItem(final FocusItem item, final List<String> reasons) {
        final List<String> lines = new ArrayList<>();
        lines.add(words.get(BlockWords.PROOFREAD_OPEN).replace("{id}", item.segmentId()));
        lines.add(words.get(BlockWords.PROOFREAD_SOURCE).replace(TEXT, item.maskedSource()));
        lines.add(words.get(BlockWords.PROOFREAD_CURRENT)
                .replace(TEXT, Objects.requireNonNull(item.currentTarget(), "currentTarget")));
        reasons.stream()
                .filter(reason -> !reason.isBlank())
                .forEach(reason ->
                        lines.add(words.get(BlockWords.PROOFREAD_REASON).replace(REASON, reason)));
        lines.add(words.get(BlockWords.PROOFREAD_CLOSE));
        return lines;
    }

    private List<String> defects(final Focus focus) {
        final List<String> lines = new ArrayList<>();
        final boolean one = focus.items().size() == 1;
        for (int index = 0; index < focus.items().size(); index++) {
            final String id = Integer.toString(index + 1);
            focus.reasons().getOrDefault(focus.items().get(index).segmentId(), List.of()).stream()
                    .filter(reason -> !reason.isBlank())
                    .forEach(reason -> lines.add(
                            one
                                    ? words.get(BlockWords.REPAIR_LINE_ONE).replace(REASON, reason)
                                    : words.get(BlockWords.REPAIR_LINE)
                                            .replace("{id}", id)
                                            .replace(REASON, reason)));
        }
        return lines;
    }

    String items(final Focus focus, final List<String> reminder) {
        final List<String> lines = new ArrayList<>();
        lines.add(words.get(BlockWords.ITEMS_OPEN));
        for (int index = 0; index < focus.items().size(); index++) {
            final FocusItem item = focus.items().get(index);
            if (item.currentTarget() == null) {
                lines.add(words.get(BlockWords.ITEM)
                        .replace("{id}", Integer.toString(index + 1))
                        .replace(TEXT, item.maskedSource()));
            } else {
                lines.addAll(proofreadItem(item, focus.reasons().getOrDefault(item.segmentId(), List.of())));
            }
        }
        lines.add(words.get(BlockWords.ITEMS_CLOSE));
        lines.addAll(reminder);
        return String.join("\n", lines);
    }
}
