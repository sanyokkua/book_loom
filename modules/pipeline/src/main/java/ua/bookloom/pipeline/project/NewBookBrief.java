package ua.bookloom.pipeline.project;

import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.LanguageEvidence;
import ua.bookloom.api.persistence.SettingsRepository;
import ua.bookloom.api.pipeline.QualityDial;
import ua.bookloom.api.project.BookBrief;
import ua.bookloom.api.settings.AppSetting;
import ua.bookloom.util.lang.LanguageTags;

/**
 * What a newly imported book starts with: the source language its text suggests, the last target and the quality
 * Settings chose, or the mark that leaves the quality to the AI model.
 */
// Checkstyle parses source text before Lombok creates the private constructor (ADR-0024).
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NewBookBrief {

    static BookBrief of(final LanguageEvidence evidence, final SettingsRepository settings) {
        Objects.requireNonNull(evidence, "evidence");
        Objects.requireNonNull(settings, "settings");
        final String source = preselectSource(evidence);
        final BookBrief brief = withDefaultDial(BookBrief.defaults(source), settings);
        final String target = lastTarget(settings, source);
        return target == null ? brief : brief.withLanguages(source, target);
    }

    private static @Nullable String lastTarget(final SettingsRepository settings, final @Nullable String source) {
        final Result<Optional<String>> stored = settings.get(AppSetting.LAST_TARGET_LANGUAGE);
        if (stored.isErr()) {
            log.warn(
                    "last target language unreadable, leaving the target empty code={}",
                    Objects.requireNonNull(stored.error()).code());
            return null;
        }
        final String last = Objects.requireNonNull(stored.data()).orElse(null);
        final boolean offered = last != null && !last.equals(source);
        log.debug("target prefill last={} source={} offered={}", last, source, offered);
        return offered ? last : null;
    }

    // No stored quality leaves it to the AI model: the run that starts chooses by the model's size.
    private static BookBrief withDefaultDial(final BookBrief brief, final SettingsRepository settings) {
        final Result<Optional<QualityDial>> stored = settings.get(AppSetting.DEFAULT_DIAL);
        if (stored.isErr()) {
            log.warn(
                    "default quality unreadable, leaving it to the AI model code={}",
                    Objects.requireNonNull(stored.error()).code());
            return brief.withDialByModel(brief.dial());
        }
        final QualityDial dial = Objects.requireNonNull(stored.data()).orElse(null);
        log.debug("default quality for a new book dial={} byModel={}", dial, dial == null);
        return dial == null ? brief.withDialByModel(brief.dial()) : brief.withDial(dial);
    }

    private static @Nullable String preselectSource(final LanguageEvidence evidence) {
        final String chosen =
                switch (evidence.verdict()) {
                    case MISMATCH -> evidence.contentMajority();
                    case MATCH -> LanguageTags.normalize(evidence.declared()).orElse(null);
                    case ABSENT -> evidence.contentMajority();
                    case UNRECOGNIZED -> null;
                };
        log.debug(
                "source preselection verdict={} declared={} contentMajority={} chosen={}",
                evidence.verdict(),
                evidence.declared(),
                evidence.contentMajority(),
                chosen);
        return chosen;
    }
}
