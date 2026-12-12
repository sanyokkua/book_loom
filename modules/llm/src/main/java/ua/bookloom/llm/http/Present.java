package ua.bookloom.llm.http;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

/** Whether a reply field read only for its presence holds anything: JSON null, an empty list and blank text do not. */
// Lives outside the dto package, which holds records only (ArchUnit records-first).
// Checkstyle parses source text before Lombok runs, so it cannot see the private constructor (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Present {

    public static boolean in(final @Nullable JsonNode field) {
        return field != null
                && !field.isNull()
                && !(field.isContainerNode() && field.isEmpty())
                && !(field.isTextual() && field.asText().isBlank());
    }
}
