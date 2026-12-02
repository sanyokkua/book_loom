package ua.bookloom.pipeline.prompt;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The proofread call's reply schema (design D11): a list of edits, each a focus item's id, words copied from its
 * current translation and the words that take their place; an empty list is no change. Its {@code title} repeats the
 * format name, because an Ollama request carries the schema alone as {@code format}, so the name shows on both
 * dialects' wire.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProofreadSchema {

    /** The response-format name, the pseudo model's switch and the schema's title. */
    public static final String FORMAT_NAME = "proofread";

    /** The edit list, required; each edit with its segment id, the words to find and the words to put in. */
    public static final String SCHEMA = """
            {"title":"proofread","type":"object","properties":{\
            "edits":{"type":"array","items":{"type":"object","properties":{\
            "id":{"type":"string"},"find":{"type":"string"},"replace":{"type":"string"}},\
            "required":["id","find","replace"]}}},\
            "required":["edits"]}
            """.strip();
}
