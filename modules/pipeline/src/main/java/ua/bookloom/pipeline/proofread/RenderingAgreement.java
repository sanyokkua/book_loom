package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.pipeline.proofread.RenderingTally.Group;
import ua.bookloom.pipeline.proofread.RenderingTally.Row;

/**
 * The pinning rule of the consistency pass (design D17, step 2), read from a {@link RenderingTally} with no model
 * call: which rows the book agrees on, which rows to pin or fill and with what, and which paragraphs hold a minority
 * rendering of a pinned row. Only one-word characters, places and titles are pinned or filled; other rows are only
 * reported, because a word swap in a common noun or a phrase can break the grammar around it. Rows the person pinned
 * or locked are never changed.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class RenderingAgreement {

    /**
     * The fewest paragraphs that must name a row before the book's rendering can be pinned: one more than the names
     * scan's own floor of 3 plus a rival, so a rare name is never pinned on one or two uses
     * ({@code openspec/changes/archive/2026-12-12-finish-app-for-release/research/review-digest.md#consistency-numbers}).
     */
    static final int MIN_PARAGRAPHS = 5;

    /**
     * The share of the rendered paragraphs the leading rendering must hold: rows with a right rendering sit at
     * 98–100 %, the undecided ones at 58 % and 75 %, so 80 % separates them
     * ({@code openspec/changes/archive/2026-12-12-finish-app-for-release/research/review-digest.md#consistency-numbers}).
     */
    static final double AGREEMENT = 0.8;

    /**
     * The fewest paragraphs that must name an empty one-word row before it is filled from the book: the review's
     * option (d)
     * ({@code openspec/changes/archive/2026-12-12-finish-app-for-release/research/review-digest.md#consistency-numbers}).
     */
    static final int FREQUENT_EMPTY = 10;

    /**
     * A row to change.
     *
     * @param term the row's term
     * @param target the rendering to give it
     * @param pinned {@code true} to pin it with the book as origin, {@code false} to store it as a suggestion
     */
    record Decision(String term, String target, boolean pinned) {}

    /**
     * A paragraph holding another rendering than the pinned one.
     *
     * @param term the row's term
     * @param segmentId the paragraph
     * @param rendering the base spelling it holds
     */
    record Minority(String term, String segmentId, String rendering) {}

    /**
     * The rendering a row agrees on.
     *
     * @param row the non-null counted row
     * @return the leading group if the row is named in {@link #MIN_PARAGRAPHS} paragraphs or more and the group holds
     *     at least {@link #AGREEMENT} of the rendered ones, or empty if not
     */
    static Optional<Group> agreed(final Row row) {
        Objects.requireNonNull(row, "row");
        if (row.named() < MIN_PARAGRAPHS || row.groups().isEmpty()) {
            return Optional.empty();
        }
        final Group leading = row.groups().getFirst();
        return leading.paragraphs() >= AGREEMENT * row.rendered() ? Optional.of(leading) : Optional.empty();
    }

    /**
     * The rows to pin or fill.
     *
     * @param tally the non-null tally
     * @return one decision per row to change, in tally order; never null, empty when none changes
     */
    static List<Decision> decide(final RenderingTally tally) {
        Objects.requireNonNull(tally, "tally");
        final List<Decision> decisions = new ArrayList<>();
        tally.rows()
                .forEach(row -> decisionOf(row)
                        .filter(decision -> isPinnable(row, decision))
                        .ifPresent(decisions::add));
        log.debug("Rendering agreement rows={} decisions={}", tally.rows().size(), decisions.size());
        return List.copyOf(decisions);
    }

    /**
     * Whether a row as stored now may still be changed by a decision: neither locked nor held by the person, a rule or
     * an earlier pin of the book, so a continued run changes nothing.
     *
     * @param entry the non-null row
     * @return {@code true} if its target is a suggestion or empty and it is not locked, {@code false} otherwise
     */
    static boolean isOpen(final GlossaryEntry entry) {
        return !entry.locked() && (entry.isSuggested() || entry.target() == null);
    }

    /**
     * The paragraphs that hold another rendering than the one a row is now pinned or locked to.
     *
     * @param tally the non-null tally
     * @param current the rows as stored now, by term; a row missing here has no minority
     * @return one entry per paragraph and rendering, in tally order; never null
     */
    static List<Minority> minorities(final RenderingTally tally, final Map<String, GlossaryEntry> current) {
        Objects.requireNonNull(tally, "tally");
        Objects.requireNonNull(current, "current");
        final List<Minority> minorities = new ArrayList<>();
        tally.rows().forEach(row -> {
            final GlossaryEntry now = current.get(row.entry().term());
            if (now != null) {
                minorities.addAll(minoritiesOf(row, now));
            }
        });
        log.debug("Rendering agreement minority paragraphs={}", minorities.size());
        return List.copyOf(minorities);
    }

    // A row held to one rendering (pinned or locked, one word of a name kind): every group of another base spelling.
    private static List<Minority> minoritiesOf(final Row row, final GlossaryEntry now) {
        final String target = now.target();
        if (target == null || now.isSuggested() || !RenderingBases.isOneWordName(now)) {
            return List.of();
        }
        return row.groups().stream()
                .filter(group -> !group.base().equals(target.strip()))
                .flatMap(group -> group.segmentIds().stream().map(id -> new Minority(now.term(), id, group.base())))
                .toList();
    }

    // Only a rendering the book writes as a word that reads as a dictionary form is pinned or filled: a cut-off stem
    // (Темз) or an oblique case (Вельмі) would go into every later prompt and sweep. Otherwise the row stays as stored.
    private static boolean isPinnable(final Row row, final Decision decision) {
        final boolean pinnable = row.groups().stream()
                .anyMatch(group -> group.pinnable() && group.base().equals(decision.target()));
        if (!pinnable) {
            log.debug(
                    "Rendering agreement leaves a row type={}: its rendering is no written dictionary form",
                    row.entry().type());
            log.trace("Rendering agreement leaves {} → {}: not pinnable", decision.term(), decision.target());
        }
        return pinnable;
    }

    private static Optional<Decision> decisionOf(final Row row) {
        final GlossaryEntry entry = row.entry();
        if (!RenderingBases.isOneWordName(entry) || !isOpen(entry)) {
            log.debug("Rendering agreement skips a row type={} state={}", entry.type(), entry.targetState());
            return Optional.empty();
        }
        final Optional<Group> agreed = agreed(row);
        if (entry.isSuggested()) {
            log.debug("Rendering agreement suggested row named={} agreed={}", row.named(), agreed.isPresent());
            return agreed.map(group -> new Decision(entry.term(), group.base(), true));
        }
        if (!RenderingBases.isOneWordName(entry)
                || row.named() < FREQUENT_EMPTY
                || row.groups().isEmpty()) {
            log.debug(
                    "Rendering agreement empty row named={} groups={}: left empty",
                    row.named(),
                    row.groups().size());
            return Optional.empty();
        }
        log.debug("Rendering agreement empty row named={} filled, pinned={}", row.named(), agreed.isPresent());
        return Optional.of(new Decision(entry.term(), row.groups().getFirst().base(), agreed.isPresent()));
    }
}
