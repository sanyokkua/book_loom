package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.pipeline.DisplayText;
import ua.bookloom.pipeline.checks.QuotedSpans;

/**
 * The one-off draw of a panel's sample (design D1, "Sample rule"): body paragraphs of at least {@link #MIN_WORDS}
 * words, an equal number with direct speech and without, drawn with one seeded shuffle and frozen in
 * {@code sample.json}. It is a job of its own and needs no model, so it is not a method of {@link PanelRunner}.
 */
@Slf4j
@SuppressWarnings("checkstyle:HideUtilityClassConstructor")
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PanelDraw {

    static final long SEED = 20261114L;
    static final int MIN_WORDS = 12;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * Draws the sample.
     *
     * @param book the opened source book
     * @param languageTag the source language, which selects the quote marks that count as speech
     * @param seed the shuffle seed
     * @param perKind how many paragraphs to take with speech and how many without
     * @return the ids in reading order
     * @throws IllegalStateException when a kind has fewer qualifying paragraphs than {@code perKind}
     */
    static PanelSample draw(final Document book, final String languageTag, final long seed, final int perKind) {
        Objects.requireNonNull(book, "book");
        Objects.requireNonNull(languageTag, "languageTag");
        final List<String> order = new ArrayList<>();
        final List<String> speech = new ArrayList<>();
        final List<String> plain = new ArrayList<>();
        book.units()
                .forEach(unit -> unit.segments().forEach(segment -> {
                    order.add(segment.id());
                    if (qualifies(segment)) {
                        (isSpeech(DisplayText.of(segment.masked()), languageTag) ? speech : plain).add(segment.id());
                    }
                }));
        log.info(
                "panel draw candidates speech={} plain={} seed={} perKind={}",
                speech.size(),
                plain.size(),
                seed,
                perKind);
        requireEnough("speech", speech, perKind);
        requireEnough("plain", plain, perKind);
        final Random random = new Random(seed);
        Collections.shuffle(speech, random);
        Collections.shuffle(plain, random);
        final List<String> picked = new ArrayList<>(speech.subList(0, perKind));
        picked.addAll(plain.subList(0, perKind));
        picked.sort(Comparator.comparingInt(order::indexOf));
        return new PanelSample(seed, picked);
    }

    static boolean isSpeech(final String text, final String languageTag) {
        // QuotedSpans reads a dash followed by a plain space only; the owner's Russian text uses no-break spaces there.
        final String plainSpaces = text.replace('\u00A0', ' ').replace('\u202F', ' ');
        return !QuotedSpans.speeches(plainSpaces, languageTag).isEmpty();
    }

    /**
     * Writes the sample as JSON with LF line ends.
     *
     * @param sample the drawn sample
     * @param file the target; must not exist
     * @throws IllegalStateException when the file exists or cannot be written
     */
    static void write(final PanelSample sample, final Path file) {
        Objects.requireNonNull(sample, "sample");
        Objects.requireNonNull(file, "file");
        if (Files.exists(file)) {
            throw new IllegalStateException(file.getFileName() + " exists; delete it by hand to redraw");
        }
        final StringBuilder json = new StringBuilder("{\n  \"seed\": ").append(sample.seed());
        json.append(",\n  \"segmentIds\": [\n");
        final List<String> ids = sample.segmentIds();
        for (int i = 0; i < ids.size(); i++) {
            json.append("    ").append(quoted(ids.get(i))).append(i < ids.size() - 1 ? ",\n" : "\n");
        }
        json.append("  ]\n}\n");
        try {
            Files.writeString(file, json, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new IllegalStateException("cannot write " + file.getFileName(), e);
        }
        log.info("panel sample written ids={}", ids.size());
    }

    private static boolean qualifies(final Segment segment) {
        return segment.kind() == SegmentKind.PARAGRAPH
                && DisplayText.of(segment.masked()).trim().split("\\s+").length >= MIN_WORDS;
    }

    private static void requireEnough(final String kind, final List<String> pool, final int perKind) {
        if (pool.size() < perKind) {
            throw new IllegalStateException(
                    "panel draw: " + kind + " paragraphs " + pool.size() + " but " + perKind + " needed");
        }
    }

    private static String quoted(final String id) {
        try {
            return MAPPER.writeValueAsString(id);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("id not writable", e);
        }
    }
}
