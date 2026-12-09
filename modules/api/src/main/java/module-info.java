/**
 * Contracts only — ports, records/DTOs, enums, the {@code Result} envelope, {@code AppError}, {@code ErrorCode}.
 *
 * <p>The dependency floor: this module requires nothing internal and no framework. Every other module points at it,
 * so a framework dependency here would propagate to all eight
 * (docs/architecture/overview.md#module-layering).
 */
module ua.bookloom.api {
    // Compile-time only: JSpecify supplies the `@NullMarked` package markers that switch
    // NullAway on. Nothing reflects on them at runtime (02_QUALITY_GATES.md#null-safety).
    requires static org.jspecify;

    exports ua.bookloom.api;
    exports ua.bookloom.api.document;
    exports ua.bookloom.api.llm;
    exports ua.bookloom.api.persistence;
    exports ua.bookloom.api.pipeline;
    exports ua.bookloom.api.project;
    exports ua.bookloom.api.settings;
}
