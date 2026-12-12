package ua.bookloom.pipeline.proofread;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;

/**
 * Remembers what a pure, costly reading of one text found while the book map it reads against stays the same: after
 * each desk action four whole-book readers (the desk counts, the export statement, the pending count, the proofread
 * standing) read every segment against the glossary at once, and reading them afresh each time kept several cores
 * busy with the glossary patterns. A changed map starts an empty memo; a memo past its limit is dropped whole.
 *
 * @param <R> what the reading is taken against, compared by value (the glossary and languages)
 * @param <K> the text read, compared by value
 * @param <V> what the reading found
 */
@Slf4j
final class ReadingMemo<R, K, V> {

    private static final int LIMIT = 50_000;

    private final String name;
    private final AtomicReference<Held<R, K, V>> held = new AtomicReference<>();

    private record Held<R, K, V>(R against, Map<K, V> found) {}

    ReadingMemo(final String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    /**
     * What the reading found for a text against a map, read once for each pair while the map stays the same.
     *
     * @param against the non-null map and languages the reading takes
     * @param key the non-null text read
     * @param reading the pure reading, run only when nothing is remembered for the pair
     * @return what the reading found; never null
     */
    V read(final R against, final K key, final Function<K, V> reading) {
        final Map<K, V> found = foundFor(Objects.requireNonNull(against, "against"));
        if (found.size() > LIMIT) {
            log.debug("{} memo passed {} texts and is dropped", name, LIMIT);
            found.clear();
        }
        return found.computeIfAbsent(Objects.requireNonNull(key, "key"), reading);
    }

    private Map<K, V> foundFor(final R against) {
        final Held<R, K, V> now = held.get();
        if (now != null && now.against().equals(against)) {
            // Holding the instance just given lets the next comparison end at its first, same-list check.
            held.compareAndSet(now, new Held<>(against, now.found()));
            return now.found();
        }
        log.debug("{} memo: a new map or language, texts are read afresh", name);
        final Held<R, K, V> fresh = new Held<>(against, new ConcurrentHashMap<>());
        held.set(fresh);
        return fresh.found();
    }
}
