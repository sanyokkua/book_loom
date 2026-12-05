package ua.bookloom.pipeline;

import ua.bookloom.api.AppError;
import ua.bookloom.api.ErrorCode;

/** Supplies the stable validation errors used by the translation-job lifecycle. */
final class TranslationJobErrors {

    private TranslationJobErrors() {}

    static AppError alreadyRun() {
        return AppError.of(
                ErrorCode.validation, "This job has already run", "Create a new translation job to run again.");
    }

    /** The project was removed while its run prepared, so there is nothing to translate into. */
    static AppError projectGone() {
        return AppError.of(
                ErrorCode.validation, "This project is not known", "The project was removed while its run started.");
    }
}
