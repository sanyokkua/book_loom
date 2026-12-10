package ua.bookloom.ui;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.pipeline.ProofreadProgress;
import ua.bookloom.api.pipeline.ProofreadTally;

/** A hand-written {@link ProofreadProgress} that answers with one scripted tally, none by default. */
public final class ScriptedProofreadProgress implements ProofreadProgress {

    private volatile @Nullable ProofreadTally tally;
    private final AtomicInteger tallies = new AtomicInteger();

    /** Makes every project answer with {@code scripted}; {@code null} answers no window left. */
    public void tallyIs(final @Nullable ProofreadTally scripted) {
        tally = scripted;
    }

    /** {@return how many tallies were read; each one plans every window of the book} */
    public int tallyReads() {
        return tallies.get();
    }

    @Override
    public Result<Optional<ProofreadTally>> tally(final String projectId, final int batchSize) {
        tallies.incrementAndGet();
        return Result.ok(Optional.ofNullable(tally));
    }
}
