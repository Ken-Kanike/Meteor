# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Changed

- Sign-in moves from GitHub OAuth to Clerk, with email and Google. The api checks Clerk session tokens as an
  OAuth 2 resource server and keeps no session cookie, so writes no longer need CSRF tokens.
- AI features use each person's own Gemini or Groq key instead of keys held by the server. `GEMINI_API_KEY`,
  `GROQ_API_KEY` and `AI_DAILY_CALLS_TOTAL` are gone; the per-person daily guard now defaults to 50.
- The web app has a new design built around Meteor's logo: a landing page in front of a 3D space scene, one bar of
  navigation across the top, and matching light and dark themes for the signed-in app.
- The signed-in app is black by default, with a light theme one press away. Colour is kept for results that passed,
  need attention or failed.
- The landing page explains Meteor with a chart visitors can drag, real examples of each step and a real screen.
- AI requests use `gemini-3.8-flash` and `openai/gpt-oss-120b`, because Groq retired Llama 3.3 70B and Google closed
  Gemini 2.5 to new users.
- The landing page no longer waits for the sign-in service before it shows.

### Fixed

- A failed AI request says whether the key, its limit or the model is the problem, and a replaced key works at once.
- A summary or report that AI didn't write says so.
- A missing host proof no longer looks like a success.
- Problems with a plan show beside the button that was pressed, and limits a run would break show before saving.
- AI drafts that leave the load out, as the prompt asks, are accepted, and a rejected draft says which rule it broke.
- Lists say they are loading instead of claiming to be empty while the server answers.
- The still picture behind the landing page lines up with the 3D scene that replaces it.
- The "waking the server" notice stays away when the server is only slow.

### Added

- AI keys from OpenAI, Anthropic Claude, OpenRouter, Mistral and DeepSeek, beside Gemini and Groq, and a choice of
  which one is tried first.
- A live server status on the landing page, and a notice when the free server is waking up.
- A Settings page where each person adds, tests, replaces and removes their own AI keys. Keys stay in their
  browser, sealed with AES-256-GCM under a passphrase, and are sent only with their own AI requests; the server
  never stores them.
- CI saves screenshots of every screen in light and dark mode as a build artifact.

## [0.1.0] - 2026-12-28

### Added

- Meteor plan format with JSON schema, conversion to JMeter test trees, and `.jmx` import, checks and export.
- Headless runner with per-second metrics, auto-stop, offline runs and a connected mode that verifies
  Ed25519-signed manifests and guards every request's host.
- Api with GitHub sign-in, runner pairing, DNS and file ownership proofs, plans, a run queue, live results over
  server-sent events, rate limits and scheduled clean-up.
- Kafka transport for results in the local and Kubernetes stacks, Docker Compose stack and Spring Cloud Gateway.
- AI plan drafting from OpenAPI specs, plain-language run reports with number checks, `.jmx` explanations,
  secret redaction, daily allowances and circuit breakers, with Gemini first and Groq as fallback.
- Angular web app with dashboard, host verification, plan builder, live charts and reports, tested with Vitest and
  Playwright.
- Micrometer metrics, Prometheus and Grafana, OpenTelemetry traces and JSON logs with request ids.
- Helm chart with a kind smoke test, Trivy and ZAP scans, a Jenkinsfile, a demo target, and Render and Vercel
  configuration for free hosting.

[0.1.0]: https://github.com/Ken-Kanike/Meteor/releases/tag/v0.1.0
