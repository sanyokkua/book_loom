package ua.bookloom.pipeline;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * An invented Markdown book of chapters, each a {@code #} heading and three long one-sentence paragraphs: four segments,
 * over the 300-token chapter minimum, so every chapter is a chapter of its own.
 */
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ChapterBooks {

    /** The segments of one chapter: its heading and three paragraphs. */
    static final int CHAPTER_SEGMENTS = 4;

    private static final int PARAGRAPHS = 3;
    private static final String TAIL = " the boats waited by the shore while the river ran slowly past the old mill,"
            + " the narrow bridge, the quiet market and the long grey wall of the town, and the people who lived there"
            + " watched the water rise a little with every hour of the long and cloudy afternoon, saying nothing at"
            + " all about the rain that was coming down from the hills or about the ferry that had not crossed since";
    private static final List<String> NUMBERS = List.of(
            "One",
            "Two",
            "Three",
            "Four",
            "Five",
            "Six",
            "Seven",
            "Eight",
            "Nine",
            "Ten",
            "Eleven",
            "Twelve",
            "Thirteen");

    /** The Markdown text of a book of {@code chapters} chapters, at most thirteen. */
    static String markdown(final int chapters) {
        return IntStream.rangeClosed(1, chapters)
                .mapToObj(ChapterBooks::chapter)
                .collect(Collectors.joining("\n\n"));
    }

    /** The heading of chapter {@code number}, as its segment holds it. */
    static String heading(final int number) {
        return "Chapter " + NUMBERS.get(number - 1);
    }

    /** A phrase only chapter {@code number}'s paragraphs hold. */
    static String marker(final int number) {
        return "In the " + NUMBERS.get(number - 1).toLowerCase(Locale.ROOT) + " part";
    }

    static String paragraph(final int number) {
        return marker(number) + TAIL + " the morning.";
    }

    private static String chapter(final int number) {
        return "# " + heading(number) + "\n\n"
                + IntStream.range(0, PARAGRAPHS)
                        .mapToObj(index -> paragraph(number))
                        .collect(Collectors.joining("\n\n"));
    }
}
