# LLM providers

*How a model call leaves BookLoom and comes back: the two clients, how the server behind an address is recognised,
how a provider is tested, how a call is made, retried and timed out, the model's settings, keys, and the network rules.
For anyone setting up a model, and for the developer who changes the `:llm` module.*

Classes are under `modules/llm/src/main/java/ua/bookloom/llm/` unless stated. Only `:llm` holds network code (ArchUnit
`no-http-in-core-except-llm`).

BookLoom is **private when used with local models**: the book stays on this computer when the model runs on it. With a
provider outside this computer, the text being translated is sent to that provider's host, which is the person's own
choice (ADR-0010, ADR-0047).

## The interface

The rest of the app sees one small contract in `:api`, never a client:

| Type | Module | Role |
|---|---|---|
| `ChatModel` | `:api` `llm/ChatModel` | `chat(request)` returns the whole reply or a typed error; also gives the model's profile and the person's window setting |
| `ChatModelFactory` | `:api` `llm/ChatModelFactory` | builds a `ChatModel` for a chosen provider and model |
| `GatedChatModel` | `:llm` | binds one model to a client, applies the model's settings and profile on each call, retries outside the one-call permit, records each call |
| `ProviderClient` | `:llm` `provider/` | the client behind it; never seen outside `:llm` |
| `InferenceGate` | `:llm` `gate/` | one permit: one model call at a time in the whole app |

Every method returns a `Result` with a typed `AppError`; no exception leaves the module. Why one call at a time: a local
model serves one request at a time, and two at once only make both slower.

The **pseudo model** (`pseudo/PseudoChatModel`, provider id `pseudo`) needs no server: it upper-cases the text to
translate and answers every other call kind with a valid shape (`{"edits":[]}` for Proofread). The command-line
fixture run and many tests use it.

## Clients and server engines

Two clients speak the two kinds of API (ADR-0005):

- `client/ollama/OllamaClient` — Ollama's own `/api/chat`. The reply is read as a stream that must keep arriving: 60 s
  of silence is a stall (`OllamaReplyReader`). The window size is sent with each request as `num_ctx`, together with
  `truncate:false`, so a prompt too long for the window is refused instead of silently cut from the front. A run's
  own calls also send `keep_alive` of 30 minutes, so a pause for review does not unload the model (`OllamaWindow`).
- `client/openai/OpenAiCompatibleClient` — `/v1/chat/completions` and `/v1/models` for every other server. It never
  sends a window size, since that API has no field for one.

Both clients share JDK HTTP clients kept per connect timeout (`http/HttpClients`), so one provider's timeout never
changes another's. They speak HTTP/1.1, since local servers can stall on the JDK's offer to upgrade.

The **server engine** (`:api` `llm/ServerEngine`) names the program behind an address. It chooses request fields, error
rows and routes inside the two clients; it is never a third client (ADR-0047).

| Engine | Recognised by (`engine/EngineDetector`) | What it changes |
|---|---|---|
| Ollama | `/api/version`, `/api/tags`, a model list whose rows all carry `owned_by` | native API, or its OpenAI routes |
| llama-server | `/health`, `/props` | waits while it loads its model |
| Unsloth | `/api/health` | its own thinking switch and key variable |
| LM Studio | `/api/v0/models` | its own chat route with a fallback |
| OpenRouter | its known host | its limits; errors read inside a 200 reply |
| any other OpenAI-compatible server | anything else | no answer schema and no thinking control until a check shows it honours them |

Detection reads the shape of reply bodies, never a port number or a status alone. Why: LM Studio answers 200 to every
path, and other programs copy Ollama's routes. It sends at most 7 GETs of 2 s each, with no book text. It runs only
when the person saves a provider, tests it or presses Detect again; the person's "Treat this server as…" wins without a
request. `engine/EngineTraits` then turns the engine into request fields with no network call.

## Testing a provider

`verify/ProviderVerifierImpl` tests a provider in order:

1. **Connection** — the server answers, and its engine is recognised. A key variable that is not set fails here,
   before any request.
2. **Models** — the server lists its models; chat models only (embedding models are left out). A model id the person
   typed is always allowed.
3. **Inference** — one tiny chat call. It also finds whether the server keeps to an answer schema.

An optional fourth stage, **Advanced checks**, runs only when the person asks: a few short calls that find what the
model honours. Settings › Providers tests the form as typed, before it is saved. A test is refused while a run
translates. The command line checks its provider and model before any job.

Where a server answers any model id with whatever model it has loaded (LM Studio, Unsloth, a llama-server router), the
id is also checked against the server's own list at the first call of a session (`engine/ModelIdCheck`). Why: a
misspelt id must never be translated by the wrong model.

## How a call is made

1. **Shape** — the model's settings and profile are applied: thinking switch, temperature and samplers, the answer
   cap, the window, and where the system text goes.
2. **Wait for the permit** — `InferenceGate` lets one call through at a time.
3. **Send and read** (`OllamaReplyReader`, `OpenAiReplyReader`): the text, the finish reason (`stop`, `length`) and
   the token counts. A separate thinking field is read only to notice a reply that spent its cap thinking; it never
   becomes book text. A blank reply is `emptyCompletion`.
4. **Clean** (`response/ReasoningScrubber`): thinking blocks and chat-template tokens are removed (`<think>`, Gemma's
   thought channel, stray end-of-turn tokens), then one outer code fence. A reply that held only thinking is asked
   once more.
5. **Parse** (in `:pipeline`): the batch parser accepts wrapping and unknown fields but wants every expected id exactly
   once. Prose around the JSON never becomes book text.
6. **Check** — the pipeline's checks ([quality-gates.md](quality-gates.md)).

### Reply pipeline

A structured answer is asked with a JSON schema or, one step down, with the shape described in the prompt only
(`StructuredRungs`). A schema the server cannot use, a schema not kept twice in a row, or a reply cut at a quote moves
that call kind one step down. A setting the server refuses with 400 or 422 is dropped once and remembered for that
model and call kind (`provider/RefusalMemory`); the person can send it again from Settings › Models. No schema is sent
while a call thinks.

## Errors, retries and timeouts

- **Errors** (`http/HttpErrorMapper`, `http/ErrorRows`, with rows per engine): interruption, timeout and connection
  failures first; then rows matched on the words of the error body, so the same words mean the same thing on every
  engine; only then the status (401/403 `auth`, 404 `modelNotFound`, 429 `rateLimited`, 5xx `upstream`, other 400
  `validation`). Each failure names a reason in the log. The error's details hold only safe values (status, host,
  model name, timeout, attempt count), never a key or book text.
- **A reply that arrived but cannot be read** (`http/UnreadableReply`) is `upstream` and retried like a 5xx. The reader
  names what was wrong from the reply's shape alone, never its text, as one reason from a fixed list: `empty-reply`,
  `not-json` (often a proxy's or gateway's HTML page), `no-choices` (Ollama: no message), `no-message`, `tool-call`,
  `refusal` (OpenAI dialect only) or `unexpected-form` (the text is not a string, for example a list of parts). The
  reason is in the WARN line and the details; the person reads, for example, "The AI program answered, but its reply
  could not be read: the model answered with a tool call instead of text. Try again, or choose another model in
  Settings › Providers." A blank text is still `emptyCompletion`, even beside a tool call.
- **Retries** (`retry/RetryPolicy`): at most 3 requests per call, at most 2 of them timeouts. Waits grow from 0.5 s to
  at most 8 s with some randomness, or follow a valid `Retry-After`. A timed-out call is retried once with a new seed
  and three quarters of the cap; a reply caught repeating is retried once with a new seed. The permit is released
  during a wait, so a sleeping call never blocks another.
- **Timeouts** (`http/RequestTimeouts`): helper calls (names, brief, file name) 2 min; every other call the larger of
  the provider timeout (3 min by default) and 0.5 s per expected token, that part at most 10 min. Every attempt gets a
  fresh timeout.
- A reply cut by its length cap is not a failed call: the pipeline asks a single draft once more with a larger cap.
  The pipeline's stall watchdog sits above all of this
  ([translation-pipeline.md](translation-pipeline.md#bounded-calls-pauses-and-recovery)).

## Model profiles

A model profile (`:api` `ModelProfile`) says how requests to one model are built. It is worked out afresh on every
call and never stored (`profile/ModelProfiles`), later sources winning:

1. the engine: whether any thinking control can be sent at all;
2. a built-in row picked from the model's name (`profile/BuiltInRows`; rows per family such as `GemmaRows`, each with
   the evidence for it);
3. the server's facts about the model (`capability/ModelFactsReader`) — read only when the person acts (choosing a
   model, Test, Start, Continue), kept for the session, never stored; a fact that cannot be read is "unknown";
4. the person's settings on Settings › Models.

What a profile sets, and an example from the Gemma rows:

| Field | Effect | Example |
|---|---|---|
| thinking control | how thinking is switched off, in the engine's own field | Gemma 4: Ollama gets `think:false` |
| system role | a system message, or folded into the first user message | Gemma 3 has no system role, so it is folded |
| template work-arounds | e.g. start on the prompt-only step, check a short reply again | Gemma 3 on Ollama can cut a reply at a quote |
| window and answer cap | the window every call is sized by | at most 16,384 tokens unless the person sets one |
| batch size, size class | draft batch size and the context budgets ([context-glossary-memory.md](context-glossary-memory.md#window-and-budgets)) | an unknown model gets 2 |
| reply filters | extra markup some models write | a "note to self" block, a boxed answer |

An unknown model gets the safe defaults: no thinking control, answers asked through the prompt, BookLoom's own
temperatures, batch 2. A fine-tune takes its base model's row. A profile only changes how a request is switched and
sized: every model gets the same prompt, reply format and checks.

The model's facts (window, size, quantisation, the languages its maker declares) stand under the provider form's model
picker. Advice from them is shown and never blocks Start; a model recommendation and an Ollama pull command are text
only, and BookLoom never runs the command.

## Model settings

Settings › Models edits the current model's settings (`:api` `ModelSettings`):

| Setting | Choices | Default |
|---|---|---|
| Temperature | BookLoom's per-task value; one value 0.0–2.0 on every request; none sent | BookLoom's per-task value (low for drafting) |
| Thinking | off for every call kind; allowed for proofread and names only; always on | off for every call kind |
| Samplers | the profile's; the person's own values | the profile's |
| Context window | the detected window, or a number the person sets | detected, at most 16,384 tokens |
| Answer cap | computed per call, or a number; sent as `max_tokens` or another field | computed |

Why these defaults: low temperature and thinking off measured right for drafting, and thinking costs reply time on
every call. A changed window applies from the next chunk.

## Credentials

A key is never stored. The provider holds the **name** of an environment variable, for example `OPENROUTER_API_KEY`;
a header may also use `${env:NAME}`. `http/RequestHeaders` reads the variable just before sending and refuses the call
with `missingCredential` when it is not set, so nothing is sent unsigned. The value is never stored, logged or put in
an error. `:api` `EnvironmentVariables` checks that a variable is set without returning its value. An OS keychain
reference is allowed by the rules but not built.

`TraceRedactionTest` (`:app`) runs a whole translation through each real client at the most detailed log level and
checks that book text appears only on TRACE lines and nothing that looks like a key reaches the log, even when the
server answers with key-like headers.

## Network rules and the first-launch listing

Opening, translating with a local model and exporting need no network. Every provider request is started by the
person: a run, a model list, a test, engine detection on Save, Test or Detect again (ADR-0010, ADR-0047). There are no
update checks, telemetry or background calls.

The one exception (ADR-0044) is `modules/ui/src/main/java/ua/bookloom/ui/state/LocalModelProbe.java`: on the very
first launch only (a fresh database counts), after the window is shown, one silent model listing of exactly
`http://127.0.0.1:11434` (Ollama `/api/tags`) and `http://127.0.0.1:1234/v1` (LM Studio `/models`). It sends no book
text and asks for no translation; nothing answering is not an error; it never repeats by itself (the person's "Try
again" repeats it); desktop window only. A program that answers with at least one model is stored as a provider with
the engine its listing shows. Why: a new user with Ollama running finds it set up, without a single setting.

## Timings and the call ledger

Each call is recorded (`CallLedgerImpl`, `CallRecorder`) with its kind, attempts, tokens and times. Time to first token
and prompt-reading time come from the engine where it reports them (Ollama's stream, LM Studio's `stats`,
llama-server's `timings`) and are **missing, never 0**, where it does not. The window shows a missing figure as an en
dash (–), and it stays out of averages. Measured seconds per call kind feed the next run's estimate.

## Tests

- The HTTP side is tested with **WireMock** against both APIs (`/v1/chat/completions`, `/v1/models`, `/api/chat`,
  `/api/tags`, `/api/show`): request fields, reply reading, cleaning, retries, `Retry-After`, and every
  status-to-error row. `ChatModel` and `ProviderClient` are never mocked.
- Engine detection is tested against recorded reply bodies in `modules/llm/src/test/resources/ua/bookloom/llm/engine/`,
  including look-alike servers that must not be taken for the engine they copy.
- Real servers are checked by the `liveLocal` set (`EngineDetectionLiveTest`, `OllamaLiveTest`, `LmStudioLiveTest`,
  `LlamaCppLiveTest`, `UnslothLiveTest`), which skips when no address is configured and never runs in `check`.

## See also

- [translation-pipeline.md](translation-pipeline.md)
- [context-glossary-memory.md](context-glossary-memory.md)
- [quality-gates.md](quality-gates.md)
- [../architecture/overview.md](../architecture/overview.md)
