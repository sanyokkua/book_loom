package ua.bookloom.pipeline.proofread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.GlossaryRepository;
import ua.bookloom.api.project.GlossaryEntry;
import ua.bookloom.api.project.Origin;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Decision;
import ua.bookloom.pipeline.proofread.RenderingAgreement.Minority;

/**
 * The consistency pass that runs when the Translate stage ends (design D17): it only calls its parts in order. This
 * step pins or fills the rows the book agrees on and lists the paragraphs that hold another rendering of a held row.
 */
@Slf4j
final class ConsistencyPass {

    /**
     * What the pin step did.
     *
     * @param changed the rows it stored, as stored; never null
     * @param minorities the paragraphs holding another rendering of a pinned or locked row; never null
     */
    record Pinned(List<GlossaryEntry> changed, List<Minority> minorities) {

        /** Copies the lists. */
        Pinned {
            changed = List.copyOf(changed);
            minorities = List.copyOf(minorities);
        }
    }

    private final GlossaryRepository glossary;
    private final String projectId;

    ConsistencyPass(final GlossaryRepository glossary, final String projectId) {
        this.glossary = Objects.requireNonNull(glossary, "glossary");
        this.projectId = Objects.requireNonNull(projectId, "projectId");
    }

    /**
     * Pins or fills each row the tally agrees on, re-checking the rule on the row as stored at that instant.
     *
     * @param tally the non-null tally of the decided paragraphs
     * @return the rows changed and the minority paragraphs, or the first storage error as it was returned
     */
    Result<Pinned> pin(final RenderingTally tally) {
        Objects.requireNonNull(tally, "tally");
        final List<Decision> decisions = RenderingAgreement.decide(tally);
        log.debug("Consistency pin project={} decisions={}", projectId, decisions.size());
        final List<GlossaryEntry> changed = new ArrayList<>();
        for (final Decision decision : decisions) {
            final AtomicBoolean applied = new AtomicBoolean();
            final Result<Optional<GlossaryEntry>> stored = store(decision, applied);
            if (stored.isErr()) {
                log.warn("Consistency pin project={}: a glossary update failed", projectId);
                return Result.err(Objects.requireNonNull(stored.error(), "error"));
            }
            Objects.requireNonNull(stored.data(), "stored")
                    .filter(entry -> applied.get())
                    .ifPresent(changed::add);
        }
        return glossary.all(projectId).map(held -> {
            final Map<String, GlossaryEntry> current = new HashMap<>();
            held.forEach(entry -> current.put(entry.term(), entry));
            final List<Minority> minorities = RenderingAgreement.minorities(tally, current);
            log.debug(
                    "Consistency pin project={} changed={} minorities={}",
                    projectId,
                    changed.size(),
                    minorities.size());
            return new Pinned(changed, minorities);
        });
    }

    // The change is decided on the row as stored at that instant; applied records whether it changed the row.
    private Result<Optional<GlossaryEntry>> store(final Decision decision, final AtomicBoolean applied) {
        log.trace("Consistency pin {} → {} pinned={}", decision.term(), decision.target(), decision.pinned());
        return glossary.update(projectId, decision.term(), current -> {
            if (!RenderingAgreement.isOpen(current)) {
                log.debug("Consistency pin: the row changed since it was counted, left as it is");
                return current;
            }
            final GlossaryEntry next = decision.pinned()
                    ? current.withPinnedTarget(decision.target(), Origin.BOOK)
                    : current.withSuggestedTarget(decision.target());
            applied.set(!next.equals(current));
            log.debug("Consistency pin: row changed={}", applied.get());
            return next;
        });
    }
}
