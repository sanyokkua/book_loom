package ua.bookloom.llm.profile;

import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ModelKind;

/**
 * A name that is not a chat model: a companion file, a weights shard or a document.
 *
 * @param kind what it stands for
 * @param stem the model name an importance matrix was made for, which is still read for its family, or null
 */
record Auxiliary(ModelKind kind, @Nullable String stem) {}
