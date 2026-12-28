# Changelog

All notable changes are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and versions follow [Semantic Versioning](https://semver.org/).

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
