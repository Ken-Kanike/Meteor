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

The server holds no AI key. Each person adds a key from one or more providers on the Settings page. Keys stay in
their browser, locked with their passphrase, and the web app sends them with their AI requests only. They spend their
own provider quota.

| Provider | Cost to the person | Default model | Setting to change it |
| --- | --- | --- | --- |
| Google Gemini | Free tier | `gemini-3.8-flash` | `GEMINI_MODEL` |
| Groq | Free tier | `openai/gpt-oss-120b` | `GROQ_MODEL` |
| OpenRouter | Free models | `openrouter/free`, which picks a free model each time | `OPENROUTER_MODEL` |
| Mistral | Paid | `mistral-small-latest` | `MISTRAL_MODEL` |
| OpenAI | Paid | `gpt-6-luna` | `OPENAI_MODEL` |
| Anthropic Claude | Paid | `claude-haiku-5-5` | `ANTHROPIC_MODEL` |
| DeepSeek | Paid | `deepseek-flash` | `DEEPSEEK_MODEL` |

They are tried in that order, so a paid key is spent only when no free one answers. Someone with several keys can
choose which is tried first in Settings; the web app names it in the `X-Meteor-AI-First` header.

All seven speak the OpenAI chat API, so one client covers them. `AiVendor` holds the differences: Anthropic's address
refuses the JSON-object setting, so Meteor relies on the prompt there. No temperature is sent, because current Claude
models refuse one and reasoning models may too. To add another provider, add it to `AiVendor`, `AiProperties` and `application.yml` in
the api and to `ai-providers.ts` in the web app.

With no key, the AI buttons point to Settings and reports use Meteor's written template; a plain
report is written again with AI once the person brings a key. How keys are handled is in
[security.md](security.md#ai-keys).

| Setting | Default | Meaning |
| --- | --- | --- |
| `AI_DAILY_CALLS_PER_USER` | 50 | Per person per UTC day, a guard against a stuck page using up their quota |

Providers retire models. When that happens Meteor says so instead of blaming the key; set that provider's
model setting on the api to the replacement named on the provider's deprecations page.

A circuit breaker per person, provider and key skips one that fails half of its last six calls, for two minutes. Answers are stored
by a hash of their input, so asking again is free.
