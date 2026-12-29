<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/meteor-logo-dark.svg" />
    <img src="docs/assets/meteor-logo-light.svg" alt="Meteor" height="88" />
  </picture>
</p>

<p align="center"><strong>Free, open-source load testing for Apache JMeter, with AI that writes the test and explains the result.</strong></p>

<p align="center">
  <a href="https://github.com/Ken-Kanike/Meteor/actions/workflows/ci.yml"><img src="https://github.com/Ken-Kanike/Meteor/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
  <a href="https://github.com/Ken-Kanike/Meteor/actions/workflows/e2e.yml"><img src="https://github.com/Ken-Kanike/Meteor/actions/workflows/e2e.yml/badge.svg" alt="End to end" /></a>
  <a href="https://github.com/Ken-Kanike/Meteor/actions/workflows/security.yml"><img src="https://github.com/Ken-Kanike/Meteor/actions/workflows/security.yml/badge.svg" alt="Security scans" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-blue" alt="MIT licence" /></a>
</p>

**Try it:** [meteorjs.vercel.app](https://meteorjs.vercel.app). The server is on a free plan and sleeps when idle, so the first visit can take about a minute.

![Meteor's landing page](docs/assets/landing.jpg)

Meteor tells you whether your API will hold up when many people use it at once. Give it your OpenAPI file and a goal in plain words. AI drafts the test, a small runner on your own machine sends the load through [Apache JMeter](https://jmeter.apache.org/), and you get live charts and a report that names what slowed down.

![A run in Meteor, with sample data](docs/assets/run.jpg)

## Contents

- [Your first load test](#your-first-load-test)
- [Features](#features)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [Safety](#safety)
- [AI and your keys](#ai-and-your-keys)
- [Run it yourself](#run-it-yourself)
- [Testing](#testing)
- [Documentation](#documentation)
- [Limits worth knowing](#limits-worth-knowing)
- [Licence](#licence)

## Your first load test

You need [Docker](https://docs.docker.com/get-docker/) and a site you control.

1. **Sign in** at [meteorjs.vercel.app](https://meteorjs.vercel.app) with email or Google.
2. **Prove the site is yours.** On **Hosts**, add its name and publish the value Meteor shows, as a DNS TXT record or a small file.
3. **Pair a runner.** On the dashboard, press **Pair a runner** and run the command it shows. It looks like this:

   ```bash
   docker run --rm -e METEOR_RUNNER_TOKEN=<your token> \
     ghcr.io/ken-kanike/meteor-runner connect --api=https://meteorjs.vercel.app
   ```

4. **Make a plan.** On **Plans**, draft one with AI from an OpenAPI file, upload a `.jmx` file, or write the JSON yourself.
5. **Start the run**, watch it live, then open the report.

AI is optional. To use it, add your own key in **Settings**; Gemini and Groq have free ones.

**Testing something on localhost?** The web app only tests public hosts you have proved you own. For a local app, run the same plan [offline](#test-a-local-app-offline).

## Features

- **AI plan drafting** from an OpenAPI or Swagger file and a goal such as "shoppers browsing during a sale".
- **JMeter files both ways:** import a `.jmx`, get it explained in plain words, and export any plan as `.jmx`.
- **Live results:** p50, p95 and p99 response times, requests per second and errors, second by second.
- **Reports that measure first:** Java code finds the point where the API starts to struggle, error spikes and the slowest requests. AI only puts those facts into words, and every number it writes is checked against them.
- **Seven AI providers:** Gemini, Groq, OpenRouter, Mistral, OpenAI, Claude and DeepSeek, using your own key.
- **Pass rules:** fail a run when p95, p99 or the error rate goes over your limit.
- **Offline mode:** run a plan from a terminal or a CI job, with an exit code for pass or fail.
- **Works without AI:** every AI feature has a written fallback or a manual way.

## Architecture

The hosted part plans, stores and explains. It never sends load; that always comes from a runner you start.

```mermaid
flowchart LR
    subgraph hosted["Hosted on free plans"]
        web["Web app<br/>Angular on Vercel"]
        api["API<br/>Spring Boot on Render<br/>signs every run"]
        db[("PostgreSQL<br/>on Neon")]
    end
    subgraph machine["Your machine"]
        runner["Runner in Docker<br/>embedded JMeter"]
    end
    ai["Your AI provider"]
    site["Your verified site"]
    web <-->|REST, live events| api
    api --> db
    api -->|redacted facts| ai
    runner <-->|signed jobs, results| api
    runner -->|load| site
```

```mermaid
sequenceDiagram
    actor You
    participant Web as Web app
    participant API
    participant Runner as Runner (your machine)
    participant Site as Your site
    You->>Web: Start run
    Web->>API: POST /runs
    API->>API: Host proved? Load within limits?
    Runner->>API: Any work? (long poll)
    API-->>Runner: Test + signed permission
    Runner->>Runner: Check signature, hosts and limits
    loop Every second
        Runner->>Site: Requests
        Runner->>API: Response times and errors
        API-->>Web: Live numbers
    end
    You->>Web: Read the report
    API->>API: Find the slowdown, then ask AI for words
```

| Module | What it does |
| --- | --- |
| `meteor-core` | Plan format, JMeter conversion, `.jmx` checks, safety limits, signed permissions, run analysis, redaction |
| `meteor-api` | Accounts, host proofs, plans, runs, live results, AI |
| `meteor-runner` | Runs JMeter without its GUI, connected or offline |
| `meteor-web` | The Angular app |
| `meteor-gateway` | One entry point for the local and Kubernetes stacks |
| `meteor-demo-target` | A practice shop that slows down under load |

In the local and Kubernetes stacks, results travel through Kafka. The hosted site uses HTTPS for the same job. [docs/architecture.md](docs/architecture.md) goes deeper, and [docs/adr](docs/adr) records why each big choice was made.

## Tech stack

| Area | Used |
| --- | --- |
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA, Spring AI 2, Spring Cloud Gateway |
| Load engine | Apache JMeter 5.6.3 through its Java API, HdrHistogram |
| Frontend | Angular 22 with signals, Angular Material, Chart.js, Three.js |
| Data and messaging | PostgreSQL, Liquibase, Apache Kafka, Server-Sent Events |
| Sign-in | Clerk, checked by the api as an OAuth 2 resource server |
| Resilience | Resilience4j circuit breakers, Bucket4j rate limits, Caffeine caches |
| Security | Ed25519-signed run permissions, AES-256-GCM key vault in the browser, CodeQL, Trivy, gitleaks, OWASP ZAP |
| Operations | Docker, Docker Compose, Helm, GitHub Actions, Jenkinsfile, Prometheus, Grafana, OpenTelemetry |
| Tests | JUnit 5, AssertJ, Mockito, Testcontainers, ArchUnit, PIT mutation testing, Vitest, Playwright |

## Safety

A load test aimed at someone else is an attack, so Meteor makes that hard:

- **Proof of ownership.** A run starts only when every host it calls has been proved with a DNS record or a file. A proof lasts 30 days and covers one exact host.
- **Signed permission.** The api signs each run's hosts, limits and expiry. The runner checks the signature before it sends anything, and checks the final address of every request.
- **Limits, checked twice:** 500 users, 30 minutes and one run at a time per person.
- **It stops itself** when more than half of the requests fail for 30 seconds.
- **It says who it is.** Every request carries `User-Agent: Meteor/<version> (run <id>)`.
- **No surprise code.** Scripts inside a `.jmx` file run only if you start the runner with `--allow-scripts`.

The full model is in [docs/security.md](docs/security.md). To report a problem or abuse, see [SECURITY.md](SECURITY.md).

## AI and your keys

Meteor holds no AI key of its own, and never stores yours:

- Your keys stay in your browser, encrypted under a passphrase only you know.
- They travel only with your own AI requests, and the server uses them for that request and forgets them.
- Specs, `.jmx` outlines and run facts go through a redactor that masks tokens, passwords and other secrets before any AI sees them.

AI never writes JMeter XML. It writes a small JSON plan, which Java code checks against the rules: only your base URL, and only the load you asked for. [docs/ai.md](docs/ai.md) lists exactly what is sent and which models are used.

## Run it yourself

### Test a local app offline

No account needed. The demo shop makes a good first target:

```bash
git clone https://github.com/Ken-Kanike/Meteor.git && cd Meteor
docker compose --profile demo up -d --build demo-target      # http://localhost:9000

docker run --rm --network host -v "$PWD/docs/examples:/work" \
  ghcr.io/ken-kanike/meteor-runner run --plan=/work/demo-shop.json --confirm-ownership
```

On Docker Desktop for Windows or macOS, drop `--network host` and use `host.docker.internal` in place of `localhost` in the plan. The command prints a table per request. It exits with `0` when every pass rule held, `1` when one failed, and `2` when the run couldn't start. More in [docs/runner.md](docs/runner.md).

### Host your own copy for free

[docs/self-hosting.md](docs/self-hosting.md) walks through Neon, Clerk, Render and Vercel, click by click.

### Run the whole stack locally

You need Docker and a free Clerk application for sign-in.

```bash
cp .env.example .env              # set CLERK_ISSUER
docker compose up -d --build      # gateway, api, Postgres and Kafka

cd meteor-web && npm ci
CLERK_PUBLISHABLE_KEY=pk_test_... npm run config
npm start
```

Then open http://localhost:4200. Useful extras:

| Command | Adds |
| --- | --- |
| `docker compose --profile runner up runner` | A runner, once its token is in `.env` as `METEOR_RUNNER_TOKEN` |
| `docker compose --profile demo up demo-target` | The demo shop on http://localhost:9000 |
| `docker compose --profile observability up` | Prometheus and a Grafana dashboard on http://localhost:3000 |

For Kubernetes, see [the Helm chart](docs/self-hosting.md#on-kubernetes).

### Build from source

```bash
./mvnw verify                             # Java 21 and Docker; Maven downloads itself
cd meteor-web && npm ci && npm test       # Node 22
```

With an api running, its OpenAPI documents are at `/v3/api-docs/web` and `/v3/api-docs/runner`, and Swagger UI is at `/swagger-ui.html`. [CONTRIBUTING.md](CONTRIBUTING.md) covers the rest.

## Testing

Every push to `main` runs these:

| Check | What it proves |
| --- | --- |
| Unit and integration tests | Rules, conversions and the api against real PostgreSQL and Kafka in containers |
| [End to end](ops/e2e/run.py) | The real images together: proof refused, run over HTTP and over Kafka, `.jmx` round trip, live events, report, stop, offline mode, revoked runner |
| Browser tests | Sign-in, key vault, hosts, AI draft, run and report in Chromium |
| Mutation tests | At least 70% of deliberate bugs in `meteor-core` are caught |
| Security | CodeQL, Trivy, gitleaks over the full history, and an OWASP ZAP scan of the api |
| Kubernetes | The Helm chart installs on a real kind cluster (when the chart or images change) |

## Documentation

| File | For |
| --- | --- |
| [docs/runner.md](docs/runner.md) | Runner commands, flags, what it refuses, fixing common problems |
| [docs/ai.md](docs/ai.md) | What AI sees, how answers are checked, providers and models |
| [docs/security.md](docs/security.md) | Ownership, limits, accounts, keys and secrets |
| [docs/self-hosting.md](docs/self-hosting.md) | Hosting your own copy for free |
| [docs/architecture.md](docs/architecture.md) | Parts, data and how a run flows |
| [docs/adr](docs/adr) | Why the main decisions were made |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each release |

## Limits worth knowing

- **Early release.** The hosted site runs on free plans with no uptime promise.
- **Your machine is the load generator.** Results depend on its CPU and network, so compare runs made from the same place.
- **One machine, 500 users.** Meteor is for finding your limit before a launch, not for simulating millions of people.
- **AI can be wrong about causes.** The numbers are measured; treat the suggested fix as a lead to check.

## Licence

Meteor is released under the [MIT License](LICENSE). It drives Apache JMeter, a project of the Apache Software Foundation under the Apache License 2.0; see [NOTICE](NOTICE). Meteor is independent and not endorsed by the Foundation.
