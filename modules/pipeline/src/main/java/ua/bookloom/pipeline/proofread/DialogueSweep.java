package ua.bookloom.pipeline.proofread;

import static ua.bookloom.util.contract.ArgNames.ERROR;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ua.bookloom.api.Result;
import ua.bookloom.api.document.Document;
import ua.bookloom.api.document.Segment;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.persistence.SegmentRepository;
import ua.bookloom.api.project.SegmentRecord;
import ua.bookloom.pipeline.WhitespaceRestoration;
import ua.bookloom.pipeline.checks.QuoteConventions;
import ua.bookloom.pipeline.heal.GateFunction;
import ua.bookloom.pipeline.heal.GateResult;
import ua.bookloom.pipeline.typography.DialogueStyle;
import ua.bookloom.pipeline.typography.DialogueStyle.Style;

/**
 * Gives the book one dialogue style by code (design D18): the style most paragraphs use wins, the language's default
 * on a tie or under {@value #MIN_SPEECH} speech paragraphs, and every paragraph of the other style is rewritten and
 * stored through the revision writer. A paragraph is left as it is when the person edited or reviewed it, when its
 * shape is not one the converter knows, or when the rewrite would change a word or unbalance the quotes. No model call
 * is made.
 */
@Slf4j
@RequiredArgsConstructor
final class DialogueSweep {

    private static final int MIN_SPEECH = 10;

    private final SegmentRepository segments;
    private final RevisionWriter writer;

    /**
     * What one sweep found and did.
     *
     * @param style the style the book was given
     * @param dashParagraphs the paragraphs in dash style before the sweep
     * @param quoteParagraphs the paragraphs in quote style (hybrids included) before the sweep
     * @param rewritten the paragraphs stored in the book's style
     * @param left the paragraphs of the other style that were not rewritten
     */
    record Unified(Style style, int dashParagraphs, int quoteParagraphs, int rewritten, int left) {}

    private record Paragraph(Segment source, SegmentRecord record, String text, Style style) {}

    /**
     * Unifies the dialogue style of the decided body paragraphs.
     *
     * @param projectId the project whose stored texts are read afresh
     * @param document the run's own book, whose sources the gate restores against
     * @param kept the auxiliary kinds the brief keeps in the source language
     * @param gate the document gate a rewritten target is restored through
     * @param targetLanguage the BCP 47 tag of the target language
     * @return the counts, or the first storage or gate error
     */
    Result<Unified> unify(
            final String projectId,
            final Document document,
            final Set<SegmentKind> kept,
            final GateFunction gate,
            final String targetLanguage) {
        Objects.requireNonNull(projectId, "projectId");
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(kept, "kept");
        Objects.requireNonNull(gate, "gate");
        Objects.requireNonNull(targetLanguage, "targetLanguage");
        final Result<List<SegmentRecord>> all = segments.all(projectId);
        if (all.isErr()) {
            return Result.err(Objects.requireNonNull(all.error(), ERROR));
        }
        final List<Paragraph> paragraphs =
                paragraphs(document, Objects.requireNonNull(all.data(), "records"), kept, targetLanguage);
        final int dash = count(paragraphs, Style.DASH);
        final int quotes = count(paragraphs, Style.QUOTES);
        final Style style = bookStyle(dash, quotes, targetLanguage);
        log.debug(
                "Dialogue sweep project={} language={} dash={} quotes={} style={}",
                projectId,
                targetLanguage,
                dash,
                quotes,
                style);
        return rewrite(paragraphs, style, gate, targetLanguage)
                .map(done -> new Unified(style, dash, quotes, done[0], done[1]));
    }

    private static Style bookStyle(final int dash, final int quotes, final String language) {
        if (dash + quotes < MIN_SPEECH || dash == quotes) {
            return DialogueStyle.languageDefault(language);
        }
        return dash > quotes ? Style.DASH : Style.QUOTES;
    }

    private static int count(final List<Paragraph> paragraphs, final Style style) {
        return (int) paragraphs.stream()
                .filter(paragraph -> paragraph.style() == style)
                .count();
    }

    private static List<Paragraph> paragraphs(
            final Document document,
            final List<SegmentRecord> records,
            final Set<SegmentKind> kept,
            final String language) {
        final Map<String, SegmentRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.segmentId(), record));
        final List<Paragraph> paragraphs = new ArrayList<>();
        for (final Segment source : MarkList.storySegments(document)) {
            final SegmentRecord record = byId.get(source.id());
            if (record != null && MarkList.isListed(record, kept)) {
                final String text = Objects.requireNonNull(MarkList.maskedTarget(record), "target");
                paragraphs.add(
                        new Paragraph(source, record, text, DialogueStyle.styleOf(text, source.masked(), language)));
            }
        }
        return paragraphs;
    }

    // Returns {rewritten, left}.
    private Result<int[]> rewrite(
            final List<Paragraph> paragraphs, final Style style, final GateFunction gate, final String language) {
        final int[] done = new int[2];
        for (final Paragraph paragraph : paragraphs) {
            if (paragraph.style() == Style.NONE || (paragraph.style() == style && style == Style.DASH)) {
                continue;
            }
            final Result<Optional<Boolean>> outcome = convertOne(paragraph, style, gate, language);
            if (outcome.isErr()) {
                return Result.err(Objects.requireNonNull(outcome.error(), ERROR));
            }
            Objects.requireNonNull(outcome.data(), "outcome").ifPresent(isStored -> done[isStored ? 0 : 1]++);
        }
        log.debug("Dialogue sweep rewritten={} left={}", done[0], done[1]);
        return Result.ok(done);
    }

    // Empty: nothing to do (a plain quoted paragraph in a quote book); true: stored; false: left.
    private Result<Optional<Boolean>> convertOne(
            final Paragraph paragraph, final Style style, final GateFunction gate, final String language) {
        final String segmentId = paragraph.source().id();
        final boolean isOwnStyle = paragraph.style() == style;
        final Optional<String> converted = style == Style.DASH
                ? DialogueStyle.toDash(paragraph.text(), language)
                : DialogueStyle.toQuotes(paragraph.text(), language);
        if (isOwnStyle && converted.isEmpty()) {
            log.debug("Dialogue sweep segmentId={}: already in the book's style", segmentId);
            return Result.ok(Optional.empty());
        }
        if (RevisionBase.isPersons(paragraph.record())) {
            log.debug(
                    "Dialogue sweep left segmentId={}: the person's text edited={} reviewed={}",
                    segmentId,
                    paragraph.record().userTarget() != null,
                    paragraph.record().reviewed());
            return Result.ok(Optional.of(false));
        }
        if (converted.isEmpty() || !DialogueStyle.sameWords(paragraph.text(), converted.get())) {
            log.debug("Dialogue sweep left segmentId={}: no safe rewrite of its shape", segmentId);
            return Result.ok(Optional.of(false));
        }
        return restoreAndStore(paragraph, converted.get(), style, gate, language);
    }

    private Result<Optional<Boolean>> restoreAndStore(
            final Paragraph paragraph,
            final String converted,
            final Style style,
            final GateFunction gate,
            final String language) {
        final Segment source = paragraph.source();
        final String candidate = WhitespaceRestoration.restore(source.masked(), converted.strip());
        return switch (gate.restore(source, candidate)) {
            case GateResult.Restored restored ->
                isSafe(paragraph, restored, style, language)
                        ? store(paragraph, restored)
                        : Result.ok(Optional.of(false));
            case GateResult.GateFailed failed -> {
                log.warn(
                        "Dialogue rewrite kept unstored segmentId={}: the gate refused it raisedBy={}",
                        source.id(),
                        failed.finding().raisedBy());
                yield Result.ok(Optional.of(false));
            }
            case GateResult.StepError(var error) -> Result.err(error);
        };
    }

    private static boolean isSafe(
            final Paragraph paragraph, final GateResult.Restored restored, final Style style, final String language) {
        final String before = paragraph.text();
        final String after = restored.maskedForm();
        final boolean isUnbalanced =
                QuoteConventions.isBalanced(before, language) && !QuoteConventions.isBalanced(after, language);
        final String source = paragraph.source().masked();
        // Only a rewrite to quotes can swallow the source's closing narration into the speech.
        final boolean isNarrationKept =
                style != Style.QUOTES || DialogueStyle.keepsNarrationEnd(source, after, language);
        final boolean isSafe = DialogueStyle.sameWords(before, after)
                && !isUnbalanced
                && isNarrationKept
                && DialogueStyle.styleOf(after, source, language) == style;
        log.debug(
                "Dialogue sweep segmentId={} safe={} unbalanced={} narrationKept={}",
                paragraph.source().id(),
                isSafe,
                isUnbalanced,
                isNarrationKept);
        return isSafe;
    }

    private Result<Optional<Boolean>> store(final Paragraph paragraph, final GateResult.Restored restored) {
        final Result<RevisionWriter.Stored> stored =
                writer.store(paragraph.record(), restored, List.of(), RevisionWriter.Change.DIALOGUE_STYLE);
        if (stored.isErr()) {
            return Result.err(Objects.requireNonNull(stored.error(), ERROR));
        }
        final RevisionWriter.Stored how = Objects.requireNonNull(stored.data(), "stored");
        log.debug("Dialogue rewrite segmentId={} stored={}", paragraph.source().id(), how);
        log.trace("Dialogue rewrite before={} after={}", paragraph.text(), restored.maskedForm());
        return Result.ok(Optional.of(how == RevisionWriter.Stored.MACHINE_TARGET));
    }
}
