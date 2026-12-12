package ua.bookloom.pipeline.prompt;

import java.util.Objects;

/**
 * A draft reply as the run read it: the translated text, or a user-safe diagnostic for the structural repair
 * instruction.
 *
 * @param kind whether the segment can be accepted directly or needs one structural repair call
 * @param translation the translated text; empty for an invalid reply
 * @param diagnostic why the reply was refused; empty for a structured one
 */
public record ParsedReply(ParsedReply.ReplyKind kind, String translation, String diagnostic) {

    /** The diagnostic of a reply whose control codes could not be mapped back to quote marks and dashes. */
    public static final String CONTROL_CHARACTERS_DIAGNOSTIC =
            "held control characters; write quote marks and dashes as « » “ ” — themselves";

    /** Rejects missing classification, target text, or diagnostic values. */
    public ParsedReply {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(translation, "translation");
        Objects.requireNonNull(diagnostic, "diagnostic");
    }

    /** The outcome determines whether a segment can be accepted directly or needs one structural repair call. */
    public enum ReplyKind {
        /** A valid target object was parsed. */
        STRUCTURED,

        /** Any reply outside the contract. */
        INVALID_STRUCTURED
    }
}
