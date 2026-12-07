package ua.bookloom.ui.dialog;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.ToIntFunction;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import ua.bookloom.ui.control.SearchableCombo;
import ua.bookloom.ui.i18n.LanguageNames;
import ua.bookloom.ui.i18n.MessageKey;
import ua.bookloom.ui.i18n.Messages;

/** The target-language box the two language cards share, so both list, search and mark used languages alike. */
// Checkstyle reads the source before Lombok adds the private constructor.
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class LanguageBoxes {

    /**
     * Builds the box of every language but the book's own. Typing narrows the list by the shown name, the English name
     * and the tag, so "Pol" then Return is Polish.
     *
     * @param source the book's source language, left out of the list; {@code null} while it is found out from the text
     * @param usedCount how many projects of the book already translate into a tag; a used one is marked with the count
     * @return the box, with nothing chosen
     */
    static SearchableCombo<String> targets(
            final LanguageNames languages,
            final Messages messages,
            final @Nullable String source,
            final ToIntFunction<String> usedCount) {
        Objects.requireNonNull(languages, "languages");
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(usedCount, "usedCount");
        final Locale locale = messages.locale();
        final List<String> targets = languages.list(locale).stream()
                .filter(tag -> !tag.equals(source))
                .toList();
        log.debug("target box of {} languages, source {} left out", targets.size(), source);
        return SearchableCombo.parsed(
                targets,
                tag -> listText(languages, messages, tag, usedCount.applyAsInt(tag)),
                tag -> languages.searchText(tag, locale),
                text -> languages.parse(text, locale).filter(tag -> !tag.equals(source)));
    }

    private static String listText(
            final LanguageNames languages, final Messages messages, final String tag, final int used) {
        final String language = languages.listName(tag, messages.locale());
        return used == 0 ? language : messages.get(MessageKey.DIALOG_TRANSLATE_INTO_USED, language, used);
    }
}
