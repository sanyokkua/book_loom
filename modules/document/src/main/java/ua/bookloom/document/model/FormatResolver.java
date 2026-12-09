package ua.bookloom.document.model;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.document.BookFormat;
import ua.bookloom.api.document.BookInspector;

/**
 * Resolves a book's format from its file-name extension and confirms that resolution against its leading bytes.
 *
 * <p><strong>Why the extension decides and the bytes only confirm.</strong> Every valid plain-text file is also a
 * valid Markdown file — nothing in the bytes separates them — so the file name is not a hint here, it is the only
 * signal there is. The leading bytes are still checked, because {@code .epub} and {@code .fb2.zip} are both zip
 * archives and would otherwise be interchangeable.
 *
 * <p><strong>Why not sniff, and why not try each reader.</strong> Trying each parser and keeping whichever
 * succeeds is worse than useless: Markdown accepts literally any bytes, so a corrupt EPUB would parse as a
 * Markdown book whose text is the base64 of a zip, and the user would discover it only after translating it. A
 * failure that produces a plausible wrong answer beats no answer only in the wrong direction.
 *
 * <p>The awkward inputs are real, not hypothetical: a downloaded book can arrive as a {@code .txt.zip} bundle
 * carrying images and shortcuts alongside the text, or as a <em>directory</em> whose name ends in {@code .fb2}.
 * Each is refused with its own reason before any parser runs.
 *
 * <p>Public in a package this module does not export (task 4.2): the class is visible to every package inside
 * {@code :document} — including {@code ua.bookloom.document.inspect} and the format packages, which need
 * {@link #probe} without opening the whole book — while staying invisible outside the module, since
 * {@code ua.bookloom.document.model} is never {@code exports}ed.
 */
// Checkstyle's HideUtilityClassConstructor parses source text before Lombok's annotation processor runs,
// so it cannot see the private constructor @NoArgsConstructor generates below; suppressed per the escape
// hatch checkstyle.xml documents for exactly this case (java-coding-style.md, ADR-0024).
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FormatResolver {

    /** A zip archive's local-file-header signature, {@code PK}. */
    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};

    private static final int PROLOG_PROBE_BYTES = 8192;
    // Text never holds a NUL byte, and more than one control character in ten (tab, line breaks and form feed aside)
    // is a binary file, whatever its name says.
    private static final int MAX_CONTROL_SHARE_DIVISOR = 10;
    private static final int FIRST_PRINTABLE = 0x20;
    private static final int DELETE = 0x7F;
    private static final String FICTION_BOOK_ROOT = "<FictionBook";

    /**
     * Resolves {@code source}'s format.
     *
     * @param source the file to open
     * @return the resolved format
     * @throws CorruptContainerException if the path is not a regular file, its extension names no supported
     *     format, or its leading bytes contradict the format its extension names
     */
    public static BookFormat resolve(Path source) {
        Objects.requireNonNull(source, "source");
        final String fileName = source.getFileName().toString();
        log.debug("Resolving the format file={}", fileName);
        refuseUnlessRegularFile(source);
        final BookFormat candidate = BookFormat.ofFileName(fileName).orElseThrow(() -> {
            log.debug("Refusing: the extension names no supported format file={}", fileName);
            return new CorruptContainerException("This file type is not one this application can open");
        });
        confirmAgainstContent(source, fileName, candidate);
        log.debug("Format resolved file={} format={}", fileName, candidate);
        return candidate;
    }

    /**
     * Resolves {@code source}'s format without throwing — the non-throwing counterpart {@link BookInspector}
     * inspection needs, since a resolution failure there is a normal {@code UNSUPPORTED} verdict rather than a
     * fault (task 4.2).
     *
     * @param source the file to inspect
     * @return the resolved format, or empty when {@link #resolve} would have refused it
     */
    public static Optional<BookFormat> probe(Path source) {
        try {
            return Optional.of(resolve(source));
        } catch (CorruptContainerException _) {
            log.debug("Probe could not resolve a format file={}", source.getFileName());
            return Optional.empty();
        }
    }

    /**
     * A directory named {@code book.fb2} is a real thing the corpus supplied. It has to fail as "not a file"
     * rather than as an invalid EPUB, which is what a reader would have said.
     */
    private static void refuseUnlessRegularFile(Path source) {
        if (!Files.isRegularFile(source)) {
            log.debug("Refusing: not a regular file file={}", source.getFileName());
            throw new CorruptContainerException("This is not a file that can be opened as a book");
        }
    }

    /**
     * Confirms the extension against the leading bytes: a zip signature where a container is expected, a FictionBook
     * root element where a bare FB2 is, and text where Markdown or TXT is. Any text is valid Markdown and TXT, so for
     * those two only what is certainly not text is refused: an archive (an EPUB renamed {@code .txt}), a NUL byte or a
     * run of control characters. A UTF-16 or UTF-32 byte-order mark announces text with NUL bytes, so it passes.
     */
    private static void confirmAgainstContent(Path source, String fileName, BookFormat candidate) {
        final byte[] prolog = readProlog(source);
        log.debug("Confirming the format file={} candidate={} prologBytes={}", fileName, candidate, prolog.length);
        if (candidate == BookFormat.EPUB || candidate.matchedSuffix(fileName).equalsIgnoreCase(".fb2.zip")) {
            refuseUnless(startsWithZipMagic(prolog), "This file does not contain the archive its name promises");
            return;
        }
        if (candidate == BookFormat.FB2) {
            refuseUnless(looksLikeFictionBook(prolog), "This file does not contain the FictionBook its name promises");
            return;
        }
        refuseUnless(looksLikeText(prolog), "This file does not contain the text its name promises");
    }

    private static boolean looksLikeText(byte[] prolog) {
        if (startsWithZipMagic(prolog)) {
            log.debug("Not text: the prolog opens with the zip signature");
            return false;
        }
        if (hasWideBom(prolog)) {
            log.debug("Text: the prolog opens with a UTF-16 or UTF-32 byte-order mark");
            return true;
        }
        int controls = 0;
        for (final byte b : prolog) {
            final int value = b & 0xFF;
            if (value == 0) {
                log.debug("Not text: the prolog holds a NUL byte");
                return false;
            }
            if ((value < FIRST_PRINTABLE && !Character.isWhitespace(value)) || value == DELETE) {
                controls++;
            }
        }
        log.debug("Control characters in the prolog controls={} of bytes={}", controls, prolog.length);
        return controls * MAX_CONTROL_SHARE_DIVISOR <= prolog.length;
    }

    // FF FE or FE FF opens UTF-16 (and FF FE 00 00 UTF-32 LE); 00 00 FE FF opens UTF-32 BE.
    private static boolean hasWideBom(byte[] prolog) {
        final int first = prolog.length > 0 ? prolog[0] & 0xFF : -1;
        final int second = prolog.length > 1 ? prolog[1] & 0xFF : -1;
        final boolean utf16 = (first == 0xFF && second == 0xFE) || (first == 0xFE && second == 0xFF);
        final boolean utf32be = prolog.length > 3
                && first == 0
                && second == 0
                && (prolog[2] & 0xFF) == 0xFE
                && (prolog[3] & 0xFF) == 0xFF;
        return utf16 || utf32be;
    }

    private static void refuseUnless(boolean confirmed, String reason) {
        if (!confirmed) {
            log.debug("Refusing: the content contradicts the extension");
            throw new CorruptContainerException(reason);
        }
    }

    private static boolean startsWithZipMagic(byte[] prolog) {
        return prolog.length >= ZIP_MAGIC.length
                && Arrays.equals(prolog, 0, ZIP_MAGIC.length, ZIP_MAGIC, 0, ZIP_MAGIC.length);
    }

    /**
     * Looks for the root element rather than requiring an XML declaration, because a real FB2 may open with a
     * byte-order mark, whitespace, a declaration, or the root element directly. Read as ISO-8859-1 so every byte
     * maps to a character and the search works whatever the document's real encoding turns out to be.
     */
    private static boolean looksLikeFictionBook(byte[] prolog) {
        return new String(prolog, java.nio.charset.StandardCharsets.ISO_8859_1).contains(FICTION_BOOK_ROOT);
    }

    private static byte[] readProlog(Path source) {
        try (InputStream in = Files.newInputStream(source)) {
            return in.readNBytes(PROLOG_PROBE_BYTES);
        } catch (IOException e) {
            log.debug("Unable to read the prolog file={}", source.getFileName());
            throw new CorruptContainerException("Unable to read this file", e);
        }
    }
}
