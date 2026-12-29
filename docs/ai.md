# AI in Meteor

The rule throughout: Java measures and decides; the model drafts and explains.

## Plan drafting

`PlanDraftService` reads the spec with `OpenApiOutline`, keeping servers, methods, paths, summaries and required
query names, then redacts it. The model must answer with plan JSON only. Java then:

1. parses it as a Meteor plan (unknown fields are refused);
2. replaces the load with the user's numbers, capped at 500 users;
3. checks that every URL starts with the base URL;
4. sends one retry with the reason when any of these fail.

## Run reports

`RunAnalysis` computes the facts from stored rows: traffic-weighted totals per request, the knee where smoothed
p95 doubles over its baseline for five seconds, error spikes above 5% for three seconds, and each pass rule. The
model writes four short sections from those facts. `NumberCheck` rejects any number the facts don't contain (small
counts and percentile names aside); after one retry, Meteor's written template is used instead.

## `.jmx` explanations

`JmxOutline` reads the XML without loading JMeter classes and keeps element types, names and the settings that
shape load. The model explains it in plain words, with the safety findings alongside.

## Providers, keys and limits

The server holds no AI key. Each person adds their own free Gemini or Groq key on the Settings page; it stays in
their browser, locked with their passphrase, and the web app sends it with their AI requests only. They spend their
own provider quota. Gemini is tried first and Groq takes over when Gemini has
no key or fails. With no key, the AI buttons point to Settings and reports use Meteor's written template; a plain
report is written again with AI once the person brings a key. How keys are handled is in
[security.md](security.md#ai-keys).

| Setting | Default | Meaning |
| --- | --- | --- |
| `GEMINI_MODEL` | `gemini-3.8-flash` | Model used with a person's Gemini key |
| `GROQ_MODEL` | `openai/gpt-oss-120b` | Model used with a person's Groq key |
| `AI_DAILY_CALLS_PER_USER` | 50 | Per person per UTC day, a guard against a stuck page using up their quota |

Providers retire models. When that happens Meteor says so instead of blaming the key; set `GEMINI_MODEL` or
`GROQ_MODEL` on the api to the replacement named on the provider's deprecations page.

A circuit breaker per person, provider and key skips one that fails half of its last six calls, for two minutes. Answers are stored
by a hash of their input, so asking again is free.
