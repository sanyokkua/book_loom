package ua.bookloom.app.cli;

import com.google.inject.Inject;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.InspectionVerdict;
import ua.bookloom.api.pipeline.ImportedBook;
import ua.bookloom.api.pipeline.ProjectChange;
import ua.bookloom.api.pipeline.ProjectService;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.project.NamePolicy;

/**
 * Imports the command's book into a stored project and saves on its brief what the command names: the languages, and
 * the quality dial and name policy when given — the choices a person makes on the Book Brief screen.
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_ = {@Inject})
final class BookOpener {

    /**
     * The opened project.
     *
     * @param projectId the stored project's id
     * @param brief the brief as saved
     */
    record Opened(String projectId, BookBrief brief) {}

    private final ProjectService projects;

    /**
     * Imports the book and saves its brief.
     *
     * @param arguments the parsed command; never null
     * @return the project and its brief, or the error the import or the save answered
     */
    Result<Opened> open(TranslateArguments arguments) {
        Objects.requireNonNull(arguments, "arguments");
        final Result<ImportedBook> imported = projects.create(arguments.source());
        if (imported.isErr()) {
            return Result.err(Objects.requireNonNull(imported.error()));
        }
        final ImportedBook book = Objects.requireNonNull(imported.data());
        final @Nullable String projectId = book.projectId();
        final @Nullable BookBrief opened = book.brief();
        log.debug(
                "translate command import projectId={} verdict={}",
                projectId,
                book.inspection().verdict());
        if (projectId == null || opened == null) {
            log.warn(
                    "translate command book refused verdict={}",
                    book.inspection().verdict());
            return Result.err(refusal(book.inspection().verdict()));
        }
        return save(projectId, briefFor(opened, arguments));
    }

    private Result<Opened> save(String projectId, BookBrief brief) {
        final Result<ProjectChange> saved = projects.updateBrief(projectId, brief);
        log.debug(
                "translate command brief saved={} source={} target={} dial={} names={}",
                saved.isOk(),
                brief.sourceLanguage(),
                brief.targetLanguage(),
                brief.dial(),
                brief.names());
        if (saved.isErr()) {
            return Result.err(Objects.requireNonNull(saved.error()));
        }
        if (!(saved.data() instanceof ProjectChange.Saved)) {
            log.warn("translate command brief not saved project={}: the name or pair clashes", projectId);
            return Result.err(AppError.of(
                    ErrorCode.validation,
                    "The brief was not saved",
                    "Another project of this book has the same name or pair."));
        }
        return Result.ok(new Opened(projectId, brief));
    }

    // Absent --from keeps what the import preselected; `--from auto` forces Auto even for a book that declares a
    // language.
    private static @Nullable String sourceFor(BookBrief opened, TranslateArguments arguments) {
        if (arguments.isSourceAuto()) {
            return null;
        }
        return arguments.sourceLanguage() == null ? opened.sourceLanguage() : arguments.sourceLanguage();
    }

    private static BookBrief briefFor(BookBrief opened, TranslateArguments arguments) {
        final String source = sourceFor(opened, arguments);
        final BookBrief languages = opened.withLanguages(source, arguments.targetLanguage());
        final RunOptions options = arguments.options();
        final NamePolicy names = Objects.requireNonNullElse(options.names(), languages.names());
        final QualityDial dial = Objects.requireNonNullElse(options.quality(), languages.dial());
        final BookBrief brief = new BookBrief(
                languages.sourceLanguage(),
                languages.targetLanguage(),
                languages.genre(),
                languages.register(),
                languages.voiceEra(),
                languages.audience(),
                names,
                languages.foreignPassages(),
                languages.footnotes(),
                languages.units(),
                languages.balance(),
                languages.alsoTranslate(),
                dial,
                languages.narrator());
        // With no --quality, a brief that leaves the quality to the AI model keeps that mark for the run to resolve.
        final boolean byModel = options.quality() == null && languages.dialByModel();
        log.debug("command-line quality dial={} byModel={}", dial, byModel);
        return byModel ? brief.withDialByModel(dial) : brief;
    }

    private static AppError refusal(InspectionVerdict verdict) {
        return switch (verdict) {
            case DRM_PROTECTED ->
                AppError.of(
                        ErrorCode.validation,
                        "This book is protected",
                        "This book is protected and cannot be translated. Its content is encrypted, so there is"
                                + " nothing to translate.");
            case NO_TEXT ->
                AppError.of(
                        ErrorCode.validation,
                        "This book has no text to translate",
                        "This book has no text to translate. Its body holds no words.");
            case DAMAGED ->
                AppError.of(
                        ErrorCode.validation,
                        "This file could not be opened",
                        "This file could not be read as a book — its content is not the format its name"
                                + " promises, so the file may be damaged.");
            case UNSUPPORTED, READABLE ->
                AppError.of(
                        ErrorCode.validation,
                        "This file could not be opened",
                        "This file could not be read as a book — its structure is missing, malformed, or not a format"
                                + " this application supports.");
        };
    }
}
