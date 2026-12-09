package ua.bookloom.llm.profile;

import org.jspecify.annotations.Nullable;

/**
 * Where a name came from, as far as the app reads it.
 *
 * @param org the vendor in an {@code Org_Model} repository name ("qwen" in {@code Qwen_Qwen3.5-9B}), or null
 * @param repo the repository {@code org/name} the paste named, or null
 */
public record NameOrigin(@Nullable String org, @Nullable String repo) {}
