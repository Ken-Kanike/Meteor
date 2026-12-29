<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/meteor-logo-dark.svg" />
    <img src="docs/assets/meteor-logo-light.svg" alt="Meteor" height="88" />
  </picture>
</p>

# Meteor

**Free, open-source, AI-assisted load testing for Apache JMeter.**

Meteor tells developers whether their app or API will hold up when many people use it at once. It drives [Apache JMeter](https://jmeter.apache.org/), the long-standing open-source load-testing engine, and hides its hard parts behind a simple web app and AI.

**Live:** [meteorjs.vercel.app](https://meteorjs.vercel.app)

![Meteor's landing page](docs/assets/landing.jpg)

![A run in Meteor, with sample data](docs/assets/run.jpg)

> Status: early development. The roadmap below shows what is built and what comes next.

## Contents

- [What Meteor does](#what-meteor-does)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [How Meteor drives JMeter](#how-meteor-drives-jmeter)
- [Data model](#data-model)
- [API](#api)
- [AI features](#ai-features)
- [Ownership checks and abuse safety](#ownership-checks-and-abuse-safety)
- [Security and secrets](#security-and-secrets)
- [Free-tier deployment](#free-tier-deployment)
- [Testing](#testing)
- [Roadmap](#roadmap)
- [Documentation](#documentation)
- [Risks and trade-offs](#risks-and-trade-offs)
- [Building from source](#building-from-source)
- [Licence](#licence)

## What Meteor does

**Who it is for:** backend developers, students and small teams who want a load test before a launch, but find JMeter's desktop tool hard to learn and can't pay for hosted runners.

**How it works for a user:**

1. Sign in with email or Google and prove ownership of the site to test.
2. Paste an OpenAPI spec and a goal ("checkout flow, 300 users at peak"), or upload an existing `.jmx` file.
3. AI drafts the load test; the user reviews and adjusts it.
4. Start the Meteor runner, a small Docker container, on your own machine. All load comes from there, so hosting costs nothing.
5. Watch live charts of response times and errors, then read an AI report in plain words with fixes to try.

**Key design choices:**

- Java 21 and Spring Boot 4 for every backend part, Angular for the web app.
- Heavy load never runs on Meteor's servers: the runner runs on the user's machine and only makes outgoing calls.
- AI never writes JMeter XML. It writes a small JSON plan that Java code validates and converts, so a bad answer can't produce a broken or dangerous test.
- Kafka carries live results in the full local stack. The hosted site uses plain HTTPS for the same job, because no reliable free hosted Kafka exists today.
- Every hosted part runs on a free tier: Render, Neon, Vercel, Clerk and GitHub. Each person brings their own AI key; Gemini and Groq have free ones.

## Architecture

Meteor has one hosted service, one program on the user's machine and one shared library. The hosted part only plans, stores and explains; the user's machine does the load.

```mermaid
flowchart LR
    subgraph hosted["Hosted on free tiers"]
        web["Web app<br/>Angular on Vercel<br/>Plans, live charts"]
        api["API<br/>Spring Boot on Render<br/>Queue, checks, AI<br/>Signs run manifests"]
        db[("PostgreSQL<br/>Neon free tier")]
        ai["AI models<br/>Their own AI provider"]
    end
    subgraph machine["User's machine"]
        runner["Runner (Docker)<br/>Embedded JMeter<br/>Outbound calls only<br/>Enforces caps"]
        site["Verified site<br/>Only hosts the user owns"]
    end
    web <-->|REST, SSE| api
    api --> db
    api -->|redacted facts| ai
    runner <-->|signed jobs, live metrics| api
    runner -->|HTTP load| site
```

| Part | Runs on | Job | Why it is separate |
| --- | --- | --- | --- |
| `meteor-web` (Angular) | Vercel Hobby | Sign-in, targets, plan builder, live charts, reports | Static files on a CDN cost nothing and never sleep |
| `meteor-api` (Spring Boot) | Render free web service | Accounts, ownership checks, plans, run queue, metrics intake, live stream, AI calls | One service stays inside Render's 750 free hours a month |
| `meteor-runner` (Spring Boot CLI in Docker) | The user's own machine | Pulls a signed job, runs JMeter, sends per-second results | Load generation needs CPU and bandwidth that free hosting can't give |
| `meteor-core` (Java library) | Inside api and runner | Plan model, plan to JMeter conversion, safe `.jmx` parsing, safety caps | One source of truth for rules both sides enforce |
| PostgreSQL | Neon free tier | Users, targets, plans, runs, rolled-up metrics, reports | Render's free Postgres is deleted after 30 days; Neon's isn't |
| Kafka | Local Docker stack and Kubernetes | Carries live metrics from runner to api | Event-driven path; hosted mode uses HTTPS instead |
| `meteor-gateway` (Spring Cloud Gateway) | Local Docker stack and Kubernetes | Single entry point, routing, rate limits | Keeps the hosted setup to one service |
| The person's own AI provider | Gemini, Groq, OpenRouter, Mistral, OpenAI, Claude or DeepSeek | Plan drafting, report writing, `.jmx` explaining | Free tiers go first, and one running out doesn't stop the feature |

### How a run flows

```mermaid
sequenceDiagram
    autonumber
    actor Dev as Developer
    participant Web as Web app
    participant API as API
    participant Runner as Runner (user's machine)
    participant Site as Verified site
    participant AI as AI model

    Dev->>Web: Save plan, press Start
    Web->>API: POST /runs
    API->>API: Check hosts are verified, sign run manifest
    Runner->>API: GET /runner/jobs/next (long poll)
    API-->>Runner: Signed job
    Runner->>Runner: Verify signature, build JMeter test
    loop Every second
        Runner->>Site: HTTP load
        Runner->>API: Per-second rollups
        API-->>Web: Live numbers over SSE
    end
    Runner->>API: Run finished
    API->>API: Compute facts (knee point, error spikes, slowest endpoints)
    API->>AI: Facts only, secrets redacted
    AI-->>API: Plain-language report
    API-->>Web: Report ready
```

1. The user saves a plan in the web app. The api stores it and checks every target host is verified.
2. The user presses Start. The api queues a run and signs a run manifest (plan, verified hosts, caps, expiry).
3. The runner, already paired with a token, asks the api for work every few seconds. It only makes outgoing calls, so the user opens no ports.
4. The runner checks the signature, converts the plan to a JMeter test, and starts it.
5. Every second the runner sends a small batch of numbers (count, errors, p50, p90, p95, p99 per request type). In the local stack these go through Kafka; on the hosted site they go over HTTPS.
6. The api saves rolled-up numbers and pushes them to the browser over Server-Sent Events.
7. When the run ends, Java code finds the warning signs (where latency bends upward, error spikes, slowest endpoints). The AI turns those facts into a plain-language report.

### Two ways to run Meteor

- **Hosted:** the public site (web on Vercel, api on Render, data on Neon) plus the runner on the user's machine.
- **Full local stack:** one `docker compose up` brings up gateway, api, Postgres, Kafka, runner, Prometheus and Grafana. A Helm chart runs the same on Kubernetes.

```mermaid
flowchart LR
    browser["Browser"] --> gateway["Spring Cloud Gateway"]
    gateway --> api["meteor-api"]
    api --> pg[("PostgreSQL")]
    runner["meteor-runner"] -->|run metrics| kafka[["Kafka"]]
    kafka -->|consume| api
    runner -->|HTTP load| target["Local app or demo target"]
    api --> prom["Prometheus"]
    prom --> grafana["Grafana"]
```

## Tech stack

| Area | Choice | Why |
| --- | --- | --- |
| Language | Java 21 LTS | Records, sealed types, virtual threads |
| Framework | Spring Boot 4, Spring Web MVC | Mature, well-known Java platform |
| Data | Spring Data JPA, Hibernate, PostgreSQL | Relational data with simple repositories |
| Schema changes | Liquibase | Versioned, reviewable database changes |
| Security | Spring Security resource server checking Clerk session tokens (email and Google sign-in), AI keys kept in each browser under a passphrase and sent per request | No passwords stored; standard flows |
| Messaging | Apache Kafka with Spring for Apache Kafka | Event-driven path for live metrics |
| Gateway | Spring Cloud Gateway | One entry point with routing and limits |
| Resilience | Resilience4j circuit breakers and retries, Bucket4j rate limits | Keeps free-tier providers from failing the whole app |
| AI | Spring AI 2.x with seven providers, on the person's own key | AI kept inside the Java codebase |
| Load engine | Apache JMeter 5.6.3 through its Java API | Proven engine; existing `.jmx` files keep working |
| API contracts | OpenAPI 3 (springdoc for Meteor's API, swagger-parser for user specs) | One spec drives docs and checks |
| Frontend | Angular (standalone components, signals), Angular Material, Chart.js, Three.js | Typed, structured frontend with fast live charts |
| Build | Maven multi-module with Maven wrapper | One build for every Java module |
| CI/CD | GitHub Actions, plus a Jenkinsfile running the same stages | Free for public repos; portable to Jenkins |
| Containers | Docker, Docker Compose, images on GitHub Container Registry | Same images locally and in hosting |
| Orchestration | Kubernetes Helm chart, tested on kind inside CI | Repeatable cluster deployment |
| Observability | Micrometer, Prometheus, Grafana, OpenTelemetry traces, JSON logs ready for ELK or Splunk | Metrics, traces and logs from day one |
| Testing | JUnit 5, Mockito, AssertJ, Testcontainers, WireMock, ArchUnit, PIT, JaCoCo, Playwright | Tests at every layer, checked by mutation testing |
| Code security | CodeQL, Dependabot, gitleaks, Trivy image scan, OWASP ZAP baseline | Security checks on every change |
| Caching | Caffeine in-process; Redis in the local stack | Fast lookups without extra hosted services |

Left out on purpose: Oracle (no free hosted tier), ActiveMQ (Kafka covers messaging), AWS ECS or EKS (no lasting free tier), paid APM tools (OpenTelemetry is the open standard they read).

## How Meteor drives JMeter

The runner embeds JMeter 5.6.3 as a Java library and runs it headless, with no JMeter install or GUI on the user's side.

- **Building a test:** `meteor-core` turns a Meteor plan into a JMeter `HashTree` of `TestPlan`, `ThreadGroup`, `LoopController` and `HTTPSamplerProxy` elements, then runs it with `StandardJMeterEngine`, using the `ApacheJMeter_core` and `ApacheJMeter_http` artifacts.
- **Existing `.jmx` files:** loaded with JMeter's own `SaveService.loadTree`, so anything JMeter opens, Meteor opens. Exports use `SaveService.saveTree`, so a Meteor plan can go back into the JMeter desktop app.
- **Live numbers:** a custom `SampleListener` collects every request result and rolls them up each second with HdrHistogram (exact percentiles, tiny memory). JMeter's `ResultCollector` also writes a standard `.jtl` file that stays on the user's machine.
- **JMeter home:** JMeter expects a home folder with `jmeter.properties`. The runner image ships a minimal one, set with `JMeterUtils.setJMeterHome` at start.

**Script safety in uploaded `.jmx` files:** `.jmx` files can hold Groovy, BeanShell or OS Process samplers, which run any code. The api parses uploads with a hardened XML parser (external entities off) and never executes them. The runner refuses those elements by default and runs them only when started with `--allow-scripts` on the user's own machine.

**Licence:** Apache JMeter is an Apache Software Foundation project under the Apache License 2.0, which allows use, bundling and redistribution in an MIT project. The runner image includes JMeter's LICENSE and NOTICE files, and Meteor describes itself as a tool "for Apache JMeter" without using JMeter in its own name or logo.

## Data model

Ten tables in PostgreSQL, created and changed only through Liquibase changesets. Raw request results stay on the user's machine; the database keeps per-second rollups.

```mermaid
erDiagram
    APP_USER ||--o{ RUNNER : pairs
    APP_USER ||--o{ TARGET : verifies
    APP_USER ||--o{ TEST_PLAN : owns
    TEST_PLAN ||--o{ RUN : starts
    RUNNER ||--o{ RUN : executes
    RUN ||--|| RUN_MANIFEST : "is allowed by"
    RUN ||--o{ RUN_METRIC : records
    RUN ||--o{ RUN_ERROR : groups
    RUN ||--o{ AI_REPORT : explains
    APP_USER ||--o{ AUDIT_EVENT : traces
```

| Table | Key columns | Notes |
| --- | --- | --- |
| `app_user` | id, clerk_user_id, login, display_name, created_at | No passwords stored; Clerk handles sign-in |
| `runner` | id, user_id, name, token_hash, last_seen_at, version | Pairing token shown once, stored as a SHA-256 hash |
| `target` | id, user_id, host, method (DNS or FILE), challenge_hash, status, verified_at, expires_at | One row per host; re-checked every 30 days |
| `test_plan` | id, user_id, name, source (AI, JMX, MANUAL), plan_json, jmx_xml, version, updated_at | `plan_json` follows the Meteor plan schema |
| `run` | id, plan_id, runner_id, status, load_profile, started_at, ended_at, stop_reason | QUEUED, CLAIMED, RUNNING, STOPPING, DONE, FAILED, CANCELLED |
| `run_manifest` | run_id, hosts, caps, signed_jws, expires_at | What the runner is allowed to do for this run |
| `run_metric` | run_id, second, label, samples, errors, p50_ms, p90_ms, p95_ms, p99_ms, max_ms, bytes | One row per second per request label |
| `run_error` | run_id, label, code, message_sample, count | Grouped error types, message trimmed |
| `ai_report` | id, run_id, kind (RUN_REPORT, JMX_EXPLAIN, PLAN_DRAFT), model, facts_json, body_md, created_at | `facts_json` holds the numbers the AI was given |
| `audit_event` | id, user_id, action, subject, at, ip_hash | Verifications, runs, token changes; no secrets |

A scheduled job deletes `run_metric` rows older than 30 days and keeps a summary row per run, so storage stays flat.

## API

REST over JSON under `/api/v1`, described by an OpenAPI 3 document that springdoc generates from the code. The browser sends the Clerk session token as a bearer token; the runner uses its bearer pairing token. Errors follow RFC 9457 problem details.

| Method and path | Caller | Does |
| --- | --- | --- |
| `GET /me` | Web | Current user |
| `POST /runners`, `DELETE /runners/{id}` | Web | Pair a runner (token shown once), revoke it |
| `POST /targets` | Web | Add a host and get its challenge |
| `POST /targets/{id}/verify` | Web | Check the DNS record or file now |
| `GET /targets` | Web | List hosts and their status |
| `POST /plans/draft` | Web | AI drafts a plan from an OpenAPI spec and a goal |
| `POST /plans`, `PUT /plans/{id}`, `GET /plans/{id}` | Web | Save, edit, read a plan |
| `POST /plans/import` | Web | Upload a `.jmx`; returns the plan and any blocked elements |
| `GET /plans/{id}/export.jmx` | Web | Download as JMeter `.jmx` |
| `POST /plans/{id}/explain` | Web | AI explains a `.jmx` in plain words |
| `POST /runs`, `POST /runs/{id}/stop` | Web | Start or stop a run |
| `GET /runs/{id}/live` | Web | Server-Sent Events stream of per-second numbers |
| `GET /runs/{id}`, `GET /runs/{id}/metrics` | Web | Run status and stored numbers |
| `POST /runs/{id}/report`, `GET /runs/{id}/report` | Web | Request or read the AI report |
| `GET /runner/jobs/next` | Runner | Long-poll up to 25 s for a signed job |
| `POST /runner/runs/{id}/metrics` | Runner | Batch of per-second rollups |
| `POST /runner/runs/{id}/status` | Runner | Running, finished, failed, stopped by a cap |
| `GET /.well-known/meteor-keys` | Runner | Public key that checks run manifests |

Breaking changes go to `/api/v2`. The runner sends its version on every call, and the api refuses runners too old to honour current safety rules.

## AI features

Three AI features, all through Spring AI. The rule throughout: Java code measures and decides, the model only drafts and explains.

| Feature | Endpoint | What the model sees | What Java checks |
| --- | --- | --- | --- |
| Plan drafting | `POST /api/v1/ai/plan-drafts` | A redacted outline of the OpenAPI spec (servers, methods, paths, summaries, required query names) and the goal | The reply parses as a Meteor plan, every URL starts with the base URL, and the load comes from the user's numbers, capped at 500 users |
| Run report | `POST /api/v1/runs/{id}/report` | Facts computed by `RunAnalysis`: totals, busiest requests, the latency knee, error spikes, pass rules | Every number in the reply appears in the facts; otherwise one retry, then a written template |
| Explain a `.jmx` | `POST /api/v1/plans/{id}/explanation` | A redacted outline of the file's elements and the safety findings, never the raw XML | Nothing from the reply is run or saved as a test |

**How a slowdown is found:** `RunAnalysis` smooths p95 over five seconds, takes the first fifth of the run as the baseline, and marks the knee where p95 stays above twice the baseline (and at least 200 ms higher) for five seconds. Error spikes are stretches of three seconds or more above 5% errors. Each finding carries the number of virtual users running at that moment.

**Prompts** live next to the code that uses them, with a version string that is part of the cache key. The system part sets the role, the output format and the limits ("use only numbers that appear in the facts"); the user part carries the outline or facts as data.

**Protecting user data before any prompt:** `Redactor` replaces values, never names: authorization schemes, JWTs, well-known key formats, JSON and YAML fields named like tokens, keys, secrets or passwords, matching query parameters, JMeter header and argument values, passwords in URLs, private key blocks and email addresses.

**Staying within free limits:**

- Seven providers work: Gemini, Groq, OpenRouter, Mistral, OpenAI, Claude and DeepSeek. All speak the OpenAI chat API, so one Spring AI client covers them. Free ones are tried first unless the person picks another, and a provider is used only when the person has saved a key for it.
- Each user gets 20 AI requests a day and the server 200, reset at midnight UTC. Reports and explanations are stored by a hash of their input, so asking again is free.
- A Resilience4j circuit breaker per provider skips a failing provider for two minutes. With AI off or used up, reports and explanations fall back to written templates and the rest of Meteor keeps working.

## Ownership checks and abuse safety

Meteor sends load only to hosts the user has proved they control, and every limit is enforced twice: by the api when it signs a job and by the runner before it sends a single request.

```mermaid
flowchart TD
    add["User adds a host"] --> challenge["API creates a 32-byte challenge<br/>(stored only as a hash)"]
    challenge --> choose{"Proof method"}
    choose -->|DNS| dns["TXT record at _meteor-challenge.host"]
    choose -->|File| file["https://host/.well-known/meteor-challenge.txt"]
    dns --> check["SSRF-safe check:<br/>public IPs only, no cross-host redirects,<br/>5 s timeout, 1 KB max"]
    file --> check
    check -->|match| verified["Host verified for 30 days"]
    check -->|no match| failed["Verification fails"]
    verified --> manifest["Each run gets an Ed25519-signed manifest:<br/>allowed hosts, caps, 1 hour expiry"]
    manifest --> runner["Runner verifies the signature and<br/>refuses any other host, redirects included"]
```

**Proving ownership (either way works):**

- **DNS:** a TXT record at `_meteor-challenge.<host>` holding the challenge string.
- **File:** the challenge served at `https://<host>/.well-known/meteor-challenge.txt`.

A verified host stays valid for 30 days, then is checked again. Verifying `api.example.com` covers only that host, not its parent or siblings.

**Making the check itself safe:** the api's fetcher resolves the host first and refuses private, loopback, link-local and cloud metadata addresses; it follows no redirects to another host, times out after 5 seconds and reads at most 1 KB. This stops anyone using Meteor to probe internal networks.

**Signed run manifests:** for each run the api signs (Ed25519, as a JWS) the list of allowed hosts, the caps and an expiry of 1 hour. The runner checks the signature with the public key from `/.well-known/meteor-keys` and refuses any request, including redirects, to a host not on the list.

**Caps on every run (starting values):**

- At most 500 virtual users and 30 minutes per run on the hosted service.
- Automatic stop when errors pass 50% for 30 seconds, so a struggling site isn't hammered.
- One active run per user, and a daily total of run minutes.
- Every request carries a `User-Agent` naming Meteor and the run id, so a site owner can identify and block it.

**Local testing:** `localhost` and private addresses can't be verified on the hosted service. In the full local stack, local apps can be tested without a check, because the load never leaves the machine.

**Abuse handling:** an abuse contact in [SECURITY.md](SECURITY.md), an admin switch to suspend a user or host, and the `audit_event` table to trace who ran what.

## Security and secrets

No key, password or token is ever committed. Every secret lives only in the host's environment settings.

**Repository guards:**

- `.gitignore` covers `.env*`, `application-local.*`, `*.pem`, `*.key`, `*.jks`, IDE folders and build output.
- [`.env.example`](.env.example) lists every variable with a placeholder only.
- gitleaks runs in CI on every push and pull request.
- GitHub secret scanning and push protection stay on.
- CodeQL scans the code, Dependabot watches dependencies, Trivy scans images, and an OWASP ZAP baseline scan runs against the local stack in CI.

**Where configuration lives:**

| Variable | Stored in |
| --- | --- |
| `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD` | Render environment settings |
| `CLERK_ISSUER`, `METEOR_WEB_ORIGIN` | Render environment settings (not secret) |
| `CLERK_PUBLISHABLE_KEY` | Vercel environment variables (public by design) |
| Each person's AI keys | Their own browser, locked with their passphrase; never on the server |
| `MANIFEST_SIGNING_KEY_PATH` | Render secret file |
| Runner pairing token | The user's own machine, as an environment variable |

**In the code:** Spring Security with stateless bearer tokens, strict CORS to the web app's domain, security headers (CSP, HSTS), input validation on every request, parameterised queries only through JPA, actuator endpoints closed except health, and secrets masked in logs. Sample data uses `example.com` hosts only.

## Free-tier deployment

Everything runs at $0. Limits below were read from each provider's own page in December 2026; providers change these, so check the linked pages.

| Service | Used for | Free limits that matter | How Meteor copes |
| --- | --- | --- | --- |
| [Render](https://render.com/docs/free) web service | `meteor-api` (Docker image) | 512 MB RAM, 0.1 CPU, 750 hours a month per workspace, sleeps after 15 min idle, about 1 min to wake | One service only; JVM tuned for 512 MB; a "waking the server" screen |
| [Neon](https://neon.com/docs/introduction/plans) Postgres | Database | 1 GB storage, 100 compute-hours a month, sleeps after 5 min, 5 GB transfer | Rollups only, 30-day cleanup, small connection pool |
| [Vercel](https://vercel.com/docs/plans/hobby) Hobby | `meteor-web` | 100 GB transfer, 1 million CDN requests a month | Static Angular build, no server functions |
| GitHub Actions and Container Registry | CI and images | Free for public repositories | Maven and npm caches keep builds short |
| [Google Gemini API](https://ai.google.dev/gemini-api/docs/rate-limits) | AI model | Limits shown per project in Google AI Studio | Daily allowance per user, caching |
| [Groq](https://console.groq.com/docs/rate-limits) | AI model | About 10 requests a minute, 100 a day per model | Tried when Gemini has no key or fails |
| [Grafana Cloud](https://grafana.com/products/cloud/free-tier) (optional) | Hosted dashboards | 14-day retention | The local stack has its own Grafana |

**Kafka on a free tier:** [Aiven's free Kafka](https://aiven.io/docs/products/kafka/free-tier/kafka-free-tier) powers off and deletes free services on January 16, 2027, so it is not used. The hosted site sends metrics over HTTPS behind the same transport interface, and Kafka runs in the local and Kubernetes setups.

**Release steps:**

1. CI builds and tests on every push to `main`.
2. On a version tag, CI publishes `meteor-api` and `meteor-runner` images to GitHub Container Registry.
3. Render pulls the new api image through a deploy hook, defined in a `render.yaml` blueprint.
4. Vercel builds the web app from the `web/` folder on every push to `main`.
5. Liquibase applies database changes when the api starts.

**Fitting Spring Boot in 512 MB:** `-XX:MaxRAMPercentage=70`, Class Data Sharing for faster start, lazy loading of the AI and JMeter export beans, virtual threads instead of a large thread pool, and no JMeter engine inside the api (only plan conversion).

## Testing

Every feature lands with its tests, and CI blocks a merge if any layer fails.

| Layer | Tools | What it proves |
| --- | --- | --- |
| Unit | JUnit 5, Mockito, AssertJ | Plan conversion, caps, percentile maths, redaction, signature checks |
| Slice | `@WebMvcTest`, `@DataJpaTest` | Controllers, validation, security rules, queries |
| Integration | Testcontainers (Postgres, Kafka), WireMock | Liquibase changes, the Kafka path, AI calls with recorded replies, ownership checks against a fake site |
| Architecture | ArchUnit | Module boundaries: core depends on nothing, web layer never touches repositories |
| Mutation | PIT | Tests catch real bugs; target 70% mutation score on `meteor-core` |
| Coverage | JaCoCo | 80% line coverage on core and api |
| Contract | OpenAPI document checked in CI | Runner and api agree on every endpoint |
| Frontend | Angular unit tests, Playwright end-to-end | Sign-in, plan builder, live view, report |
| Security | CodeQL, gitleaks, Trivy, OWASP ZAP baseline | No known holes, no leaked secrets |
| Real load | Meteor tests its own demo target | The whole loop works end to end |

**The demo target:** a small Spring Boot app, `meteor-demo-target`, with one fast endpoint, one that slows down past about 200 users (a deliberately unindexed query), and one that fails under load. It gives every test, screenshot and demo a site Meteor is allowed to load.

## Roadmap

Meteor is built feature by feature, one commit per feature, in ten phases.

```mermaid
flowchart LR
    p0["0 Foundation"] --> p1["1 Core library"] --> p2["2 Runner"] --> p3["3 API basics"] --> p4["4 Runs and live results"]
    p4 --> p5["5 Kafka and local stack"] --> p6["6 AI"] --> p7["7 Web app"] --> p8["8 Observability and ops"] --> p9["9 Demo and release"]
```

**Phase 0: foundation**

- [x] `chore: add gitignore, gitattributes and editorconfig`
- [x] `chore: add env example and gitleaks config`
- [x] `build: set up Maven multi-module project on Java 21 and Spring Boot 4`
- [x] `ci: add build and test workflow`
- [x] `ci: enable CodeQL, Dependabot and secret scanning checks`
- [x] `docs: add README, CONTRIBUTING and SECURITY policy`

**Phase 1: core library**

- [x] Meteor plan model and JSON schema
- [x] Convert Meteor plans to JMeter test trees
- [x] Load and validate `.jmx` files with scripting elements flagged
- [x] Run caps and host allow-list checks
- [x] PIT mutation testing and ArchUnit rules

**Phase 2: runner**

- [x] Run a plan headless with embedded JMeter
- [x] Per-second percentiles with a sample listener
- [x] Command line with offline mode and summary table
- [x] Automatic stop on high error rate
- [x] Runner Docker image on GHCR

**Phase 3: api basics**

- [x] PostgreSQL schema with Liquibase
- [x] Clerk sign-in (email and Google) checked by Spring Security
- [x] Runner pairing tokens
- [x] Host ownership checks by DNS and well-known file
- [x] SSRF-safe fetcher for ownership checks
- [x] Plan CRUD with `.jmx` import and export
- [x] OpenAPI docs with springdoc
- [x] Rate limits with Bucket4j

**Phase 4: runs and live results**

- [x] Run lifecycle and job queue
- [x] Ed25519-signed run manifests
- [x] Runner pulls jobs and verifies manifests
- [x] Ingest runner metrics and store rollups
- [x] Live results over Server-Sent Events
- [x] Scheduled cleanup of old metrics

**Phase 5: Kafka path and local stack**

- [x] Metrics transport interface with HTTP adapter
- [x] Kafka adapter for run metrics
- [x] Docker Compose stack with api, Postgres, Kafka and runner
- [x] Testcontainers tests for the Kafka path
- [x] Spring Cloud Gateway for local and Kubernetes setups

**Phase 6: AI**

- [x] Spring AI with seven providers and fallback
- [x] Redact secrets from specs and headers before prompts
- [x] Draft load plans from OpenAPI specs
- [x] Detect latency knee points and error spikes
- [x] Plain-language run reports with number checks
- [x] Explain uploaded `.jmx` files
- [x] Daily AI allowance and circuit breaker

**Phase 7: web app**

- [x] Angular app with routing and Material
- [x] Sign-in and dashboard
- [x] Host verification screens
- [x] Plan builder with AI draft and `.jmx` upload
- [x] Live run view with charts
- [x] Run report view
- [x] Playwright end-to-end tests

**Phase 8: observability and operations**

- [x] Micrometer metrics, Prometheus endpoint and OpenTelemetry traces
- [x] JSON logs with correlation ids
- [x] Prometheus and Grafana dashboards in Compose
- [x] Helm chart with kind smoke test in CI
- [x] Jenkinsfile, Trivy scan and ZAP baseline

**Phase 9: launch**

- [x] Demo target service with slow and failing endpoints
- [x] Render blueprint and Vercel config
- [ ] Release v0.1.0

## Documentation

Docs live next to the code, written for developers who have never used JMeter.

| File | Holds |
| --- | --- |
| `README.md` | Overview, architecture, stack and roadmap |
| `docs/architecture.md` | Context and container diagrams, the run flow, module boundaries |
| `docs/adr/` | Decision records: load runs on the user's machine; AI writes JSON, never XML; Kafka as an optional transport; one hosted service; signed run manifests; Clerk sign-in and personal AI keys |
| `docs/runner.md` | Offline and connected modes, flags, what the runner refuses, caps |
| `docs/self-hosting.md` | Hosting for free on Neon, Render and Vercel, step by step |
| `docs/security.md` | Ownership checks, limits enforced twice, accounts, secrets |
| `docs/ai.md` | What each AI feature sends, how answers are checked, providers and limits |
| [`SECURITY.md`](SECURITY.md) | How to report a vulnerability or abuse privately |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Build, test, commit style, pull request checklist |
| `CHANGELOG.md` | Per release, kept with Conventional Commits |
| `NOTICE` | Credits for Apache JMeter and other Apache 2.0 parts |

Diagrams are written in Mermaid, so GitHub draws them and they change with the code.

## Risks and trade-offs

| Risk | Effect | Mitigation |
| --- | --- | --- |
| Free limits change or shrink | A feature stops working | Each provider sits behind an interface, with a documented swap |
| Render cold start of about a minute | First visit feels slow | A "waking the server" screen; the runner retries quietly |
| 512 MB RAM for Spring Boot plus Spring AI | Out-of-memory restarts | Memory tuning, lazy beans, a load test of the api itself before launch |
| AI free quotas run out on busy days | Drafts and reports pause | Daily allowance, caching, second provider; Meteor works without AI |
| Misuse to flood a site | Harm to others | Ownership checks, signed manifests, caps, auto-stop, clear User-Agent, abuse contact |
| JMeter 5.6.3 is the newest release, from early 2024 | Slow upstream fixes | Pinned version; `meteor-core` hides JMeter behind Meteor's own model |
| AI states a wrong cause | Misleading advice | Facts computed in Java, numbers checked, every cause labelled "likely" with its evidence |
| Free AI tiers may use prompts to improve their models | User data exposure | Redaction before every prompt; `docs/ai.md` lists exactly what is sent |

## Deploying for free

[docs/self-hosting.md](docs/self-hosting.md) has every click. In order:

1. **Neon:** create a project and copy the direct connection's host, database, user and password. The JDBC URL is
   `jdbc:postgresql://<host>/<database>?sslmode=require`.
2. **Clerk:** create an application with **Email** and **Google** turned on. From **API keys**, copy the
   publishable key (`pk_test_...`) and the Frontend API URL. Optionally add the `email` and `name` session token
   claims shown in the guide.
3. **Signing key:** on your own machine, run `openssl genpkey -algorithm ed25519 -out meteor-manifest-key.pem`.
4. **Render:** **New > Blueprint** from this repo. Set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`,
   `SPRING_DATASOURCE_PASSWORD`, `CLERK_ISSUER` (the Frontend API URL) and `METEOR_WEB_ORIGIN` (your Vercel
   address, no trailing slash), then add the secret file `meteor-manifest-key.pem`. If the service's address isn't
   `meteor-api.onrender.com`, change it in `meteor-web/vercel.json`. Check `/actuator/health/readiness` answers UP.
5. **Vercel:** with root directory `meteor-web`, add `CLERK_PUBLISHABLE_KEY` under Environment Variables, then
   redeploy.
6. **Check:** sign up on your Vercel address, add an AI key in Settings, verify a host and start a run.

Every key goes into the host's settings, never into the repository. No AI key goes on any host: each person adds
their own on Meteor's Settings page, and it stays in their browser.

## Building from source

Requirements: Java 21. The Maven wrapper downloads Maven itself.

```bash
./mvnw verify
```

### Running the api locally

The api needs PostgreSQL. With Docker running:

```bash
docker run -d --name meteor-db -e POSTGRES_DB=meteor -e POSTGRES_USER=meteor -e POSTGRES_PASSWORD=meteor -p 5432:5432 postgres:17-alpine
SPRING_DATASOURCE_PASSWORD=meteor CLERK_ISSUER=https://your-app.clerk.accounts.dev ./mvnw -pl meteor-api -am spring-boot:run
```

Tests start their own PostgreSQL with Testcontainers, so `./mvnw verify` only needs Docker. The OpenAPI documents are served at `/v3/api-docs/web` and `/v3/api-docs/runner`, and the Swagger UI at `/swagger-ui.html`.

### Running a test offline

The runner can run a Meteor plan or a `.jmx` file straight from disk, with no hosted service:

```bash
./mvnw -pl meteor-runner -am -DskipTests package
java -jar meteor-runner/target/meteor-runner-*.jar run --plan=my-plan.json --confirm-ownership
```

Or with Docker:

```bash
docker build -f meteor-runner/Dockerfile -t meteor-runner .
docker run --rm -v "$PWD:/work" meteor-runner run --plan=/work/my-plan.json --confirm-ownership
```

`--confirm-ownership` states that you own, or have permission to test, every host the plan calls. Add `--allow-scripts` to run a `.jmx` file that contains script elements. The command prints a table per request and exits with `1` when a pass rule fails or the run is stopped for errors.

## Running the web app

```bash
cd meteor-web
npm ci
npm start          # http://localhost:4200, with api calls sent to the api on :8080
npm test           # unit tests (Vitest)
npm run e2e        # end-to-end tests in Chromium against a mocked api
```

## Trying it on the demo shop

```bash
docker compose --profile demo up demo-target     # http://localhost:9000, spec at /openapi.yaml
```

The demo shop is fast for `/products`, slows down past about eight requests at once on `/products/{id}` and
`/checkout`, and answers 503 at checkout when the queue grows, so a run shows a clear knee in the report.

## Running the full local stack

`compose.yaml` starts the gateway, api, Postgres and Kafka on your machine, with metrics flowing through Kafka.

```bash
cp .env.example .env        # add CLERK_ISSUER
docker compose up --build
```

Open http://localhost:8000. The Spring Cloud Gateway there sends api paths to the api, adds an `X-Request-Id` to every request, and serves the web app from `METEOR_WEB_URI` (by default an Angular dev server on port 4200). After pairing a runner, put its token in `.env` as `METEOR_RUNNER_TOKEN` and start it with `docker compose --profile runner up runner`. Postgres and Kafka listen on localhost only.

## Observability

- **Metrics:** Micrometer records HTTP latency histograms, JVM, connection pool and Meteor's own counters (`meteor_runs_status_total`, `meteor_metric_rows_total`, `meteor_ai_calls_total`). Set `METRICS_ENDPOINTS=health,prometheus` to expose `/actuator/prometheus`; Compose and the Helm chart do, the hosted service doesn't.
- **Dashboards:** `docker compose --profile observability up` adds Prometheus and Grafana on http://localhost:3000 with the Meteor api dashboard.
- **Traces:** OpenTelemetry traces are sampled at 10% (`TRACING_SAMPLE_RATE`) and sent when `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` points to a collector.
- **Logs:** container images log JSON in Elastic Common Schema. Every line carries the request id (`X-Request-Id`, set by the gateway or the api) and the trace and span ids.

## Running on Kubernetes

```bash
kubectl create secret generic meteor-secrets \
  --from-literal=SPRING_DATASOURCE_PASSWORD=... \
  --from-literal=CLERK_ISSUER=https://your-app.clerk.accounts.dev
helm install meteor deploy/helm/meteor
kubectl port-forward svc/meteor-gateway 8000:8000
```

The chart runs the gateway, api and web app as non-root with read-only filesystems, plus an optional single Postgres for trying it out (`postgres.enabled=false` and `postgres.url` to use your own). Secrets come only from the Secret you create. CI installs the chart on a kind cluster and checks it through the gateway on every chart change.

## Continuous integration

| Workflow | What it checks |
| --- | --- |
| CI | Maven build with unit and Testcontainers tests, PIT mutation tests on the core, web unit tests, production build and Playwright journeys |
| CodeQL | Static analysis of the Java code |
| Secret scan | gitleaks over the full history |
| Security scans | Trivy on dependencies, secrets, config and images; OWASP ZAP scan of the api from its OpenAPI document |
| Images | Builds all four images; pushes them to GitHub Container Registry on version tags |
| Kubernetes | Installs the Helm chart on kind and smoke tests it |

`Jenkinsfile` runs the same stages for teams that use Jenkins.

## Connecting a runner to the hosted service

Pair a runner in the web app to get its token, then start it on your own machine. It makes outgoing requests only, so no ports need opening.

```bash
export METEOR_RUNNER_TOKEN=...   # the token shown once when you pair the runner
docker run --rm -e METEOR_RUNNER_TOKEN meteor-runner connect --api=https://<your-api-host>
```

The runner refuses any job whose signed manifest does not verify, has expired, or does not match the test, and any test that calls a host the manifest does not list. A guard checks the final URL of every request, so variables can't send load elsewhere. Scripts in `.jmx` files run only when the runner itself was started with `--allow-scripts`.

Live results stream to the browser from `/api/v1/runs/{id}/live` as server-sent events.

## Licence

Meteor is released under the [MIT License](LICENSE). Apache JMeter is licensed under the Apache License 2.0; see its LICENSE and NOTICE files for details.
