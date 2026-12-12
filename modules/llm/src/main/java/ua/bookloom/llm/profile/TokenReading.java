package ua.bookloom.llm.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/** What reading the word tokens of a name collected; mutable and confined to one parse. */
final class TokenReading {

    @Nullable
    Double size;

    @Nullable
    Double effective;

    @Nullable
    Double active;

    @Nullable
    Integer experts;

    @Nullable
    String format;

    boolean qat;

    /** Position in {@link #pending} where a "distill" word was met, or -1. */
    int distillIndex = -1;

    final Set<String> variants = new TreeSet<>();

    /** Words left over for the family, version and line. */
    final List<PendingWord> pending = new ArrayList<>();
}
