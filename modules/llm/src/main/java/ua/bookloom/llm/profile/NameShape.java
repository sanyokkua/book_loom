package ua.bookloom.llm.profile;

import org.jspecify.annotations.Nullable;

/**
 * A name with its wrapping taken off: the part still to be read as words, and what the wrapping said.
 *
 * @param text the words to read, tag and "@variant" folded in with "-", original letter case
 * @param unspecified "latest" when the tag was the moving one, or null
 * @param hubDefaultQuant true when a Hugging Face repository was named with no tag and no file, so the engine picks
 *     the quant
 * @param ggufFile true when the name was a ".gguf" file
 * @param sidecar the companion kind of a file ("mmproj", "mtp", "imatrix"), or null
 * @param subfolder the folder that held the file or that the link opened, or null
 * @param repo the repository {@code org/name} the paste named, or null
 * @param auxiliary set when the name is no model at all (a README, an importance matrix, one weights shard); the
 *     other fields then carry nothing
 */
record NameShape(
        String text,
        @Nullable String unspecified,
        boolean hubDefaultQuant,
        boolean ggufFile,
        @Nullable String sidecar,
        @Nullable String subfolder,
        @Nullable String repo,
        @Nullable Auxiliary auxiliary) {

    NameShape withSidecar(final String kind) {
        return new NameShape(text, unspecified, hubDefaultQuant, ggufFile, kind, subfolder, repo, auxiliary);
    }

    /** A shape for a name that is no model; the words of {@code text} are only read when {@code auxiliary} says so. */
    static NameShape ofAuxiliary(final String text, final Auxiliary auxiliary) {
        return new NameShape(text, null, false, false, null, null, null, auxiliary);
    }
}
