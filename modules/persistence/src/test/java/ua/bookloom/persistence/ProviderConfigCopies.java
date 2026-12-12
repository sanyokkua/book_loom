package ua.bookloom.persistence;

import java.util.Objects;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.llm.ProviderAuth;
import ua.bookloom.api.llm.ProviderConfig;

/** Copies of a provider config with one field changed, built through its canonical constructor, for test fixtures. */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ProviderConfigCopies {

    /** {@code base} shown under {@code displayName}. */
    public static ProviderConfig withDisplayName(final ProviderConfig base, final @Nullable String displayName) {
        return copy(base, displayName, base.auth(), base.credentialRef(), base.modelsPath(), base.chatPath());
    }

    /** {@code base} signing in with {@code auth}. */
    public static ProviderConfig withAuth(final ProviderConfig base, final ProviderAuth auth) {
        return copy(base, base.displayName(), auth, base.credentialRef(), base.modelsPath(), base.chatPath());
    }

    /** {@code base} reading its key from the environment variable {@code credentialRef}. */
    public static ProviderConfig withCredentialRef(final ProviderConfig base, final @Nullable String credentialRef) {
        return copy(base, base.displayName(), base.auth(), credentialRef, base.modelsPath(), base.chatPath());
    }

    /** {@code base} listing its models at {@code modelsPath}. */
    public static ProviderConfig withModelsPath(final ProviderConfig base, final @Nullable String modelsPath) {
        return copy(base, base.displayName(), base.auth(), base.credentialRef(), modelsPath, base.chatPath());
    }

    /** {@code base} chatting at {@code chatPath}. */
    public static ProviderConfig withChatPath(final ProviderConfig base, final @Nullable String chatPath) {
        return copy(base, base.displayName(), base.auth(), base.credentialRef(), base.modelsPath(), chatPath);
    }

    private static ProviderConfig copy(
            final ProviderConfig base,
            final @Nullable String displayName,
            final ProviderAuth auth,
            final @Nullable String credentialRef,
            final @Nullable String modelsPath,
            final @Nullable String chatPath) {
        Objects.requireNonNull(base, "base");
        return new ProviderConfig(
                base.id(),
                base.kind(),
                base.baseUrl(),
                base.connectTimeout(),
                base.requestTimeout(),
                displayName,
                auth,
                base.apiKeyHeader(),
                credentialRef,
                modelsPath,
                chatPath,
                base.headers(),
                base.customModels(),
                base.engine(),
                base.engineChoice(),
                base.engineVersion(),
                base.nativeOfferDeclined());
    }
}
