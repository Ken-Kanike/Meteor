<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/meteor-logo-dark.svg" />
    <img src="assets/meteor-logo-light.svg" alt="Meteor" height="56" />
  </picture>
</p>

# Architecture

Meteor turns an OpenAPI spec or a `.jmx` file into a load test, runs it from the user's own machine, streams the
results back and explains them. This page shows how the parts fit together.

## Context

```mermaid
flowchart LR
    dev(["Developer"]) -->|browser| web["Web app<br/>Angular"]
    web -->|/api, same origin| api["Meteor api<br/>Spring Boot"]
    api --> db[("PostgreSQL")]
    api -->|prompts with redacted data| ai["The person's AI provider"]
    runner["Runner<br/>on the developer's machine"] -->|outgoing HTTPS only| api
    runner -->|load| target["Developer's own service"]
    api -->|ownership check| target
```

The hosted service never sends load. Load always comes from a runner the user starts, so hosting stays on free
tiers and a hosted instance can't be turned against someone else's site.

## Modules

| Module | Role | Depends on |
| --- | --- | --- |
| `meteor-core` | Plan model, JMeter conversion, `.jmx` checks, safety caps, manifests, run analysis, redaction | JMeter, Jackson |
| `meteor-runner` | Headless JMeter engine, metrics collection, offline and connected modes | core |
| `meteor-api` | Sign-in, hosts, plans, runs, live results, AI features, observability | core, Spring |
| `meteor-gateway` | Routing, request ids and secure headers for the local and Kubernetes stacks | Spring Cloud Gateway |
| `meteor-web` | Angular app | the api's HTTP interface |
| `meteor-demo-target` | Practice api that slows down under load | Spring Boot |

`meteor-core` has no Spring dependency; ArchUnit tests enforce that and keep the plan and safety packages free of
JMeter types.

## A run, step by step

```mermaid
sequenceDiagram
    participant W as Web app
    participant A as api
    participant R as Runner
    participant T as Target
    W->>A: POST /runs (plan)
    A->>A: hosts verified? load within caps? one active run?
    R->>A: GET /runner/jobs/next (long poll)
    A->>R: job + Ed25519-signed manifest
    R->>R: verify signature, expiry, run id, content hash, hosts
    R->>A: status RUNNING
    loop every second
        R->>T: requests (host guard on every URL)
        R->>A: per-second rows (HTTPS or Kafka)
        A-->>W: server-sent events
    end
    R->>A: status FINISHED
    W->>A: POST /runs/{id}/report
    A->>A: RunAnalysis facts, AI words, number check
```

## Data

| Table | Holds |
| --- | --- |
| `app_user` | Clerk user id and email |
| `runner` | Paired runners, token hash only |
| `target` | Hosts, proof method, status, expiry |
| `test_plan` | Plan JSON or `.jmx` XML, with an optimistic-lock version |
| `run` | Load shape, status, timestamps, stop reason |
| `run_manifest` | The signed manifest each run was given |
| `run_metric` | One row per second per request label; raw samples stay on the runner |
| `ai_report` | Reports and explanations, keyed by a hash of their input |
| `audit_event` | Who did what; never secrets |

Liquibase owns the schema; Hibernate only validates it.

## Two ways to carry results

The runner sends per-second rows through a `MetricsTransport`. On the hosted service it posts them over HTTPS and
reads the stop flag from the reply. In the local and Kubernetes stacks it can publish them to Kafka, keyed by run
id, and the api consumes them through the same checks. See [ADR 3](adr/0003-kafka-as-optional-transport.md).

## Watching the api

- **Metrics:** Micrometer records request times, the JVM, the connection pool and Meteor's own counters, such as
  `meteor_runs_status_total` and `meteor_ai_calls_total`. `METRICS_ENDPOINTS=health,prometheus` opens
  `/actuator/prometheus`. The Compose and Helm stacks set it; the hosted service shows health only.
- **Dashboard:** `docker compose --profile observability up` adds Prometheus and Grafana on http://localhost:3000.
- **Traces:** OpenTelemetry traces are sampled at 10% (`TRACING_SAMPLE_RATE`) and sent when
  `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` points at a collector.
- **Logs:** the images log JSON in the Elastic Common Schema. Every line carries the request id (`X-Request-Id`).
