package ua.bookloom.pipeline.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;

/**
 * The owner's panel sample, drawn once and frozen so every panel run reads the same paragraphs.
 *
 * @param seed the seed the sample was drawn with
 * @param segmentIds the sampled segment ids, in drawing order; never null
 */
@Slf4j
record PanelSample(long seed, List<String> segmentIds) {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    PanelSample {
        Objects.requireNonNull(segmentIds, "segmentIds");
        segmentIds = List.copyOf(segmentIds);
    }

    static PanelSample read(final Path file) {
        log.debug("reading panel sample file={}", file);
        try {
            final PanelSample sample = MAPPER.readValue(Files.readAllBytes(file), PanelSample.class);
            log.debug(
                    "panel sample seed={} ids={}",
                    sample.seed(),
                    sample.segmentIds().size());
            return sample;
        } catch (IOException e) {
            throw new IllegalStateException("panel sample unreadable: " + file, e);
        }
    }
}
