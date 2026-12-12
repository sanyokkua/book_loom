package ua.bookloom.pipeline.proofread;

import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Counts each minority paragraph of the consistency pass exactly once (design D19): fixed only when every minority
 * spelling in it was swept into a stored machine target, otherwise not fixed — refused by the gate, waiting as a
 * proposal, left by the pass, or resolved without a swap because the text no longer held the spelling.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class MinorityCounts {

    /**
     * The sweep's outcome counted by paragraph.
     *
     * @param minorities the paragraphs holding a minority spelling; never null
     * @param left the minority paragraphs the pass registered no deferral for; never null
     * @param swept what the term sweep did, the person's renames included; never null
     * @return the fixed and not-fixed paragraphs, disjoint; never null
     */
    static ConsistencyPass.Fixed of(final Set<String> minorities, final Set<String> left, final TermSweep.Swept swept) {
        final Set<String> notFixed = new HashSet<>(left);
        notFixed.addAll(swept.proposed());
        notFixed.addAll(swept.refused());
        minorities.stream()
                .filter(id -> !swept.stored().contains(id) || swept.unswept().contains(id))
                .forEach(notFixed::add);
        final Set<String> fixed = new HashSet<>(swept.stored());
        fixed.removeAll(notFixed);
        log.debug(
                "Consistency sweep minorities={} left={} stored={} proposed={} refused={} unswept={} fixed={} notFixed={}",
                minorities.size(),
                left.size(),
                swept.stored().size(),
                swept.proposed().size(),
                swept.refused().size(),
                swept.unswept().size(),
                fixed.size(),
                notFixed.size());
        return new ConsistencyPass.Fixed(fixed, swept.proposed(), swept.refused(), notFixed);
    }
}
