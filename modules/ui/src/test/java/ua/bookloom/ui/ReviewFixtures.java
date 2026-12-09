package ua.bookloom.ui;

import java.util.List;
import org.jspecify.annotations.Nullable;
import ua.bookloom.api.document.SegmentKind;
import ua.bookloom.api.document.SegmentStatus;
import ua.bookloom.api.pipeline.PromptSection;
import ua.bookloom.api.pipeline.SegmentView;
import ua.bookloom.api.project.AppliedEdit;
import ua.bookloom.api.project.ContextSnapshot;
import ua.bookloom.api.project.ProofreadOutcome;
import ua.bookloom.api.project.ProofreadVerdict;
import ua.bookloom.api.project.QaFinding;
import ua.bookloom.api.project.SegmentPath;
import ua.bookloom.api.project.Severity;

/** The segments the review panel tests list, as the desk would describe them. */
public final class ReviewFixtures {

    public static final String MASKED_TARGET = "Гейл відчинив ⟦g0⟧старі⟦g1⟧ двері.";

    private ReviewFixtures() {}

    public static SegmentView view(
            final String id,
            final String locator,
            final SegmentStatus status,
            final List<QaFinding> findings,
            final @Nullable Double judgeScore,
            final @Nullable ContextSnapshot context) {
        return new SegmentView(
                id,
                locator,
                SegmentKind.PARAGRAPH,
                status,
                "Gale opened the ⟦g0⟧old⟦g1⟧ door.",
                "Gale opened the old door.",
                MASKED_TARGET,
                null,
                null,
                findings,
                judgeScore,
                SegmentPath.DRAFT,
                false,
                context,
                null);
    }

    public static SegmentView metadata(
            final String id, final SegmentStatus status, final String source, final String target) {
        return new SegmentView(
                id,
                "title",
                SegmentKind.METADATA_TITLE,
                status,
                source,
                source,
                target,
                null,
                null,
                List.of(),
                null,
                SegmentPath.DRAFT,
                false,
                null,
                null);
    }

    /** The run's fixed frame a draft was sent with, as the desk joins it from the stored copy. */
    public static final List<PromptSection> FRAME = List.of(
            new PromptSection("role", "", PromptSection.Origin.SYSTEM, List.of("You translate a book.")),
            new PromptSection("styleSheet", "[Style]", PromptSection.Origin.SYSTEM, List.of("Formal, past tense.")));

    /** The sections of one draft's own call: a name of the map and a previous pair. */
    public static ContextSnapshot fullContext() {
        return new ContextSnapshot(
                "f00d",
                List.of(
                        new PromptSection("mapItems", "[Names]", PromptSection.Origin.USER, List.of("Gale → Гейл")),
                        new PromptSection(
                                "previousPairs",
                                "[Previous]",
                                PromptSection.Origin.USER,
                                List.of("Earlier in the text. → Раніше в тексті."))),
                false);
    }

    /** {@code view} with the stored frame its snapshot names joined to it. */
    public static SegmentView withFrame(final SegmentView view, final List<PromptSection> frame) {
        return new SegmentView(
                view.segmentId(),
                view.locator(),
                view.kind(),
                view.status(),
                view.maskedSource(),
                view.displaySource(),
                view.maskedMachineTarget(),
                view.userTarget(),
                view.maskedUserTarget(),
                view.findings(),
                view.judgeScore(),
                view.path(),
                view.reviewed(),
                view.context(),
                view.proposal(),
                view.rejectedTarget(),
                frame);
    }

    public static SegmentView lowScore() {
        return view("ch05.xhtml:11", "ch5 · p12", SegmentStatus.FLAGGED, List.of(), 0.58, fullContext());
    }

    /** The low-scoring segment with the judge's finding on it, as the findings list shows it. */
    public static SegmentView lowScoreWithFinding() {
        return view(
                "ch05.xhtml:11",
                "ch5 · p12",
                SegmentStatus.FLAGGED,
                List.of(new QaFinding("judge", Severity.MEDIUM, "Reads stiffly", "judge")),
                0.58,
                fullContext());
    }

    /** A flagged segment whose finding quotes the word of the target it is about. */
    public static SegmentView withEvidence() {
        return view(
                "ch12.xhtml:3",
                "ch12 · p04",
                SegmentStatus.FLAGGED,
                List.of(new QaFinding(
                        "glossary",
                        Severity.MEDIUM,
                        "\"відчинив\" — the name is not the locked rendering",
                        "reviewer")),
                null,
                null);
    }

    public static SegmentView nameIssue() {
        return view(
                "ch07.xhtml:39",
                "ch7 · p40",
                SegmentStatus.FLAGGED,
                List.of(new QaFinding("glossary", Severity.MEDIUM, "Name changed", "glossary")),
                null,
                null);
    }

    public static SegmentView wrongLanguage() {
        return view(
                "ch09.xhtml:2",
                "ch9 · p03",
                SegmentStatus.FLAGGED,
                List.of(new QaFinding("language", Severity.MEDIUM, "Looks Russian", "script")),
                null,
                null);
    }

    /** A flagged segment the reviewer fixed in place with one gender edit and could not fix in another place. */
    public static SegmentView withAppliedEdit() {
        return view(
                "ch11.xhtml:8",
                "ch11 · p09",
                SegmentStatus.FLAGGED,
                List.of(
                        storedEdit("gender", "Вона втомився", "Вона втомилася"),
                        storedEdit("invented-word", "абракадабра ", "")),
                null,
                null);
    }

    public static SegmentView machineTargetOnly() {
        return view("ch03.xhtml:2", "ch3 · p02", SegmentStatus.FLAGGED, List.of(), null, null);
    }

    /** A flagged segment holding a backward-revision proposal beside the machine target. */
    public static SegmentView withProposal() {
        final SegmentView base = machineTargetOnly();
        return new SegmentView(
                base.segmentId(),
                base.locator(),
                base.kind(),
                base.status(),
                base.maskedSource(),
                base.displaySource(),
                base.maskedMachineTarget(),
                null,
                null,
                base.findings(),
                base.judgeScore(),
                base.path(),
                base.reviewed(),
                null,
                "Він пішов.");
    }

    /** A flagged segment holding the person's own edit beside the machine target. */
    public static SegmentView withUserEdit() {
        final SegmentView base = nameIssue();
        return new SegmentView(
                base.segmentId(),
                base.locator(),
                base.kind(),
                base.status(),
                base.maskedSource(),
                base.displaySource(),
                base.maskedMachineTarget(),
                "Гейл відчинив старі двері.",
                "Гейл відчинив ⟦g0⟧старі⟦g1⟧ двері.",
                base.findings(),
                base.judgeScore(),
                base.path(),
                base.reviewed(),
                null,
                null);
    }

    /**
     * {@code ch4 · p07}, REVISED by a kept proofread rewrite {@code Ліна сказала} of {@code Ліна сказав}, made while
     * it was accepted.
     */
    public static SegmentView keptRewrite() {
        final SegmentView base = view("ch04.xhtml:7", "ch4 · p07", SegmentStatus.REVISED, List.of(), null, null);
        return new SegmentView(
                base.segmentId(),
                base.locator(),
                base.kind(),
                base.status(),
                base.maskedSource(),
                base.displaySource(),
                "Ліна сказала.",
                null,
                null,
                List.of(),
                null,
                base.path(),
                false,
                null,
                null,
                null,
                List.of(),
                new ProofreadVerdict(
                        "r1:fp",
                        ProofreadOutcome.KEPT,
                        "gender now known: Ліна — female",
                        "Ліна сказав.",
                        SegmentStatus.ACCEPTED,
                        "Ліна сказав.",
                        List.of()));
    }

    /**
     * {@code ch4 · p08}, REVISED by a kept proofread rewrite of an emphasised name: the stored texts hold the marks
     * {@code ⟦g0⟧…⟦g1⟧}, and the plain text before keeps the book's own emphasis markup.
     */
    public static SegmentView keptRewriteWithMarks() {
        final SegmentView base = keptRewrite();
        return new SegmentView(
                "ch04.xhtml:8",
                "ch4 · p08",
                base.kind(),
                base.status(),
                base.maskedSource(),
                base.displaySource(),
                "⟦g0⟧Ліна⟦g1⟧ сказала.",
                null,
                null,
                List.of(),
                null,
                base.path(),
                false,
                null,
                null,
                null,
                List.of(),
                new ProofreadVerdict(
                        "r1:fp",
                        ProofreadOutcome.KEPT,
                        "gender now known: Ліна — female",
                        "*Ліна* сказав.",
                        SegmentStatus.ACCEPTED,
                        "⟦g0⟧Ліна⟦g1⟧ сказав.",
                        List.of()));
    }

    public static SegmentView accepted() {
        return view("ch02.xhtml:4", "ch2 · p04", SegmentStatus.ACCEPTED, List.of(), null, null);
    }

    /** A flagged segment whose texts and findings are long enough to wrap in every pane. */
    public static SegmentView longSegment() {
        final String text = "She had lost her mother, and the poor girl wept as she followed the coffin. ".repeat(6);
        return new SegmentView(
                "ch11.xhtml:7",
                "ch11 · p08",
                SegmentKind.PARAGRAPH,
                SegmentStatus.FLAGGED,
                text,
                text,
                text,
                null,
                null,
                List.of(new QaFinding("omission", Severity.HIGH, text, "judge")),
                0.41,
                SegmentPath.DRAFT,
                false,
                fullContext(),
                null);
    }

    /** What {@link #longSegment()} reads after a retry: the same segment, still flagged, with one short finding. */
    public static SegmentView longSegmentRetried() {
        final SegmentView before = longSegment();
        return new SegmentView(
                before.segmentId(),
                before.locator(),
                before.kind(),
                before.status(),
                before.maskedSource(),
                before.maskedSource(),
                "Коротко.",
                null,
                null,
                List.of(new QaFinding("omission", Severity.HIGH, "short", "judge")),
                0.5,
                SegmentPath.DRAFT,
                false,
                before.context(),
                null);
    }
    /**
     * A flagged segment whose source and target are {@code count} short lines, the first opening with a formatting mark
     * so the readable view is shown.
     */
    public static SegmentView ofLines(final int count) {
        final StringBuilder text = new StringBuilder("⟦g0⟧line 1");
        for (int line = 2; line <= count; line++) {
            text.append("\nline ").append(line);
        }
        final String masked = text.toString();
        return new SegmentView(
                "ch09.xhtml:" + count,
                "ch9 · p0" + count,
                SegmentKind.PARAGRAPH,
                SegmentStatus.FLAGGED,
                masked,
                masked.replace("⟦g0⟧", ""),
                masked,
                null,
                null,
                List.of(),
                null,
                SegmentPath.DRAFT,
                false,
                null,
                null);
    }

    /** An applied edit in the form the review desk stores it: a low finding with the quote and its replacement joined. */
    public static QaFinding storedEdit(final String criterion, final String quote, final String replacement) {
        return new QaFinding(
                criterion, Severity.LOW, quote + AppliedEdit.SEPARATOR + replacement, AppliedEdit.RAISED_BY);
    }
}
