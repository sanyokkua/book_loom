package ua.bookloom.llm.profile;

import java.util.Objects;
import ua.bookloom.api.llm.ModelIdentity;

/**
 * One parsed name.
 *
 * @param identity who the model is
 * @param origin where the name came from: the vendor and the repository
 */
public record ParsedName(ModelIdentity identity, NameOrigin origin) {

    public ParsedName {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(origin, "origin");
    }
}
