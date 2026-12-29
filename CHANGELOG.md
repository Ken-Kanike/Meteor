# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-29

The first release.

### Plans

- A JSON plan format with users, ramp-up, hold time, think times and pass rules.
- AI drafts from an OpenAPI or Swagger file and a goal, checked against the plan rules before anyone sees them.
- `.jmx` import with scripts and changing hosts flagged, plain-language explanations, and `.jmx` export.

### Runs

- A runner for your own machine that embeds Apache JMeter 5.6.3, connected to the web app or offline from a terminal.
- Live response times, throughput and errors, second by second.
- Reports built from measured facts: the point where the service starts to struggle, error spikes and slow requests.
- The runner waits for a server that is asleep, and stops when its token is revoked.

### Safety

- Host ownership proofs by DNS record or file, valid for 30 days.
- Ed25519-signed permission for each run, checked by the runner, with limits of 500 users and 30 minutes.
- An automatic stop when more than half of the requests fail for 30 seconds.

### AI

- Gemini, Groq, OpenRouter, Mistral, OpenAI, Anthropic Claude and DeepSeek, on each person's own key, with a choice
  of which is tried first.
- Keys stay in the person's browser, sealed with AES-256-GCM under a passphrase. The server never stores them.
- Secrets are masked before any prompt, every number in a report is checked against the measured facts, and failures
  say whether the key, its limit or the model is the problem.

### Web app

- Sign-in with email or Google through Clerk.
- A landing page in front of a 3D space scene, and a black app with a light theme one press away.

### Operations

- Docker images, a Compose stack with Kafka, a Helm chart, and free hosting on Render, Neon and Vercel.
- Metrics, traces, JSON logs and a Grafana dashboard.
- Tests of every layer, including one that runs the real images together from proof to report.

[Unreleased]: https://github.com/Ken-Kanike/Meteor/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/Ken-Kanike/Meteor/releases/tag/v0.1.0
