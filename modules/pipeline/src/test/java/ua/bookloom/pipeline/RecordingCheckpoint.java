package ua.bookloom.pipeline;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import ua.bookloom.api.Result;
import ua.bookloom.api.persistence.CheckpointPort;
import ua.bookloom.api.project.ChunkCommit;
import ua.bookloom.api.project.NamesCommit;

/** A checkpoint that hands every commit to a real one and keeps what it was given, or throws on every call. */
public final class RecordingCheckpoint implements CheckpointPort {

    private final CheckpointPort delegate;
    private final List<ChunkCommit> chunkCommits = new CopyOnWriteArrayList<>();
    private final List<NamesCommit> namesCommits = new CopyOnWriteArrayList<>();

    public RecordingCheckpoint(final CheckpointPort delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    /** A checkpoint whose every call throws the failure, as a broken store would. */
    public static CheckpointPort throwing(final RuntimeException failure) {
        return new CheckpointPort() {
            @Override
            public Result<Integer> commit(final ChunkCommit commit) {
                throw failure;
            }

            @Override
            public Result<Integer> commitNames(final NamesCommit commit) {
                throw failure;
            }
        };
    }

    public List<ChunkCommit> chunkCommits() {
        return chunkCommits;
    }

    public List<NamesCommit> namesCommits() {
        return namesCommits;
    }

    @Override
    public Result<Integer> commit(final ChunkCommit commit) {
        chunkCommits.add(commit);
        return delegate.commit(commit);
    }

    @Override
    public Result<Integer> commitNames(final NamesCommit commit) {
        namesCommits.add(commit);
        return delegate.commitNames(commit);
    }
}
