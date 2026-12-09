---
name: create-mermaid-diagrams
description: >-
  Use when authoring or validating a mermaid diagram for the BookLoom
  docs — flowchart label quoting rules and avoiding `<`, `>`, and `->` inside
  labels so the diagram renders. Covers the safe-label conventions and validating a
  diagram. Note the pipeline diagrams already in `docs/pipeline/translation-pipeline.md` —
  reference them, do not duplicate them.
allowed-tools: Read, Write, Bash, Glob, Grep
---

# Create Mermaid Diagrams

Diagrams live as fenced `mermaid` blocks inside the `docs/` pages, the pipeline ones in
`docs/pipeline/translation-pipeline.md`. They must render in a standard mermaid renderer without escaping
errors. The pipeline diagrams already exist — reference them, never invent parallel copies.

## When to use

- Adding a new diagram to a `docs/` page — it should accompany the change that needs it; diagrams
  elsewhere (e.g. in a note) follow the same syntax rules.
- Fixing a diagram that fails to render (parse/escaping error).
- Validating a diagram's syntax before committing.

## When NOT to use

- Do NOT create a new pipeline or chunk-loop diagram — the ones in
  `docs/pipeline/translation-pipeline.md` already exist. Reference them from prose instead.
- Do NOT embed a diagram's meaning only in the diagram — the page text is authoritative;
  the diagram illustrates it.
- Do NOT edit page prose merely to fit a diagram.

## Workflow

1. **Check for an existing diagram** in `docs/` before authoring; if
   the concept is the pipeline or the chunk loop, cite `docs/pipeline/translation-pipeline.md` rather than
   redraw it.
2. **Choose the diagram type** (`flowchart TD`/`LR`, `stateDiagram-v2`, `sequenceDiagram`)
   that matches the page section (e.g. the segment status state machine -> `stateDiagram-v2`).
3. **Write node labels safely** (see quoting rules) — this is where diagrams break most.
4. **Keep it self-contained** — no references to any out-of-repo project or history; labels
   name only in-repo concepts (modules, ports, states, `⟦gN⟧`, `Result`/`AppError`).
5. **Validate** the file renders (mermaid CLI if available: `mkdir -p build/diagrams`, then `mmdc -i <file>.mermaid -o
   build/diagrams/out.svg`; otherwise review against the quoting rules) and that arrows/edges parse.

## Flowchart label quoting rules

- Wrap ANY label containing spaces, punctuation, or special characters in double quotes:
  `A["Assemble context package"]`.
- NEVER put a bare `<`, `>`, or `->` inside a label — the parser treats them as markup or
  edge syntax and the diagram fails. Rephrase:
  - draft `->` QA  becomes  `"draft then QA"` or `"draft to QA"`.
  - `target/source < band`  becomes  `"ratio below band"`.
  - `A > B`  becomes  `"A over B"` or `"A greater than B"`.
- Avoid raw parentheses/brackets/braces/pipe/backtick/`#`/`;` inside an UNquoted label;
  quote the label if you need them, and prefer plain words.
- Use `<br/>` only inside a quoted label for a line break; never a literal newline.
- Edge labels follow the same rule: `A -->|"pass QA"| B`, not `A -->|pass->QA| B`.
- Keep node ids simple (`ascii` letters/digits/underscore); put the human text in the label.
- NEVER use a Mermaid reserved word as a node id — `end`, `class`, `subgraph`, `graph`,
  `default` — rename it (`end` -> `endNode`, `class` -> `classNode`). This is a distinct
  failure from the label-quoting rules above: it's the id itself, not the label text, that
  breaks the parse.
- A node id MUST NOT start with a digit (`step1`, not `1stStep`).
- A `%%` comment MUST be on its own line. `A --> B %% comment` breaks the parse — Mermaid
  has no trailing-comment syntax.

## Reference index

- Existing in-repo diagrams (reference, do not duplicate): `docs/pipeline/translation-pipeline.md`.
- In-repo authorities: `docs/pipeline/translation-pipeline.md`, `docs/pipeline/quality-gates.md`.

## Mandatory validation checklist

- [ ] No bare `<`, `>`, or `->` inside any node or edge label.
- [ ] Every label with spaces/punctuation is double-quoted.
- [ ] The file renders without a parse error (CLI or careful review).
- [ ] Node ids are simple ascii; human text lives in labels.
- [ ] No node id is a Mermaid reserved word (`end`, `class`, `subgraph`, `graph`, `default`)
      or starts with a digit.
- [ ] Every `%%` comment sits on its own line, never trailing an edge/node statement.
- [ ] The diagram is self-contained — no out-of-repo names or decision history.
- [ ] No duplicate of the existing pipeline diagrams was created.

## Gotchas

- The single most common failure is a `->` or a comparison operator inside a label — always
  rephrase to words.
- An unquoted label with a comma or colon can silently truncate; quote defensively.
- `stateDiagram-v2` uses `-->` for transitions; a transition LABEL still must not contain a
  bare `>` — write `A --> B : "ratio below band"`.
- Reintroducing a parallel pipeline diagram fragments the source of truth — cite the
  canonical files instead.
- A node id that happens to be a Mermaid keyword (`end` is the classic one) or starts with
  a digit fails the parse with no useful error pointing at the real cause — rename the id,
  not the label.
- A `%%` comment appended after an edge/node statement on the same line breaks the parse;
  Mermaid comments are line-only.
