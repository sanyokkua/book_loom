package ua.bookloom.ui.state;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * An executor that runs each task at once on the calling thread until it is held, and then keeps the tasks until it
 * is released, so a test decides when one background answer lands while the work before it runs inline.
 */
final class HoldableExecutor extends AbstractExecutorService {

    private final List<Runnable> held = new CopyOnWriteArrayList<>();
    private volatile boolean holding;

    /** Keeps every later task until {@link #release()}. */
    void hold() {
        holding = true;
    }

    /** Runs the kept tasks on the calling thread, in order, and runs later tasks at once again. */
    void release() {
        holding = false;
        final List<Runnable> batch = new ArrayList<>(held);
        held.clear();
        batch.forEach(Runnable::run);
    }

    @Override
    public void execute(final Runnable command) {
        if (holding) {
            held.add(command);
        } else {
            command.run();
        }
    }

    @Override
    public void shutdown() {
        // Nothing to stop.
    }

    @Override
    public List<Runnable> shutdownNow() {
        return List.of();
    }

    @Override
    public boolean isShutdown() {
        return false;
    }

    @Override
    public boolean isTerminated() {
        return false;
    }

    @Override
    public boolean awaitTermination(final long timeout, final TimeUnit unit) {
        return true;
    }
}
