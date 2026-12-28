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

## Providers and limits

| Setting | Default | Meaning |
| --- | --- | --- |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | unset, `gemini-2.5-flash` | First choice |
| `GROQ_API_KEY`, `GROQ_MODEL` | unset, `llama-3.3-70b-versatile` | Used when Gemini fails |
| `AI_DAILY_CALLS_PER_USER` | 20 | Per user per UTC day |
| `AI_DAILY_CALLS_TOTAL` | 200 | Per server per UTC day |

A circuit breaker per provider skips one that fails half of its last six calls, for two minutes. Answers are stored
by a hash of their input, so asking again is free.
