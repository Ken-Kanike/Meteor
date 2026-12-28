# Contributing to Meteor

Thanks for helping. This guide covers how to build, test and send a change.

## Build and test

Requirements: Java 21. The Maven wrapper downloads Maven itself.

```bash
./mvnw verify
```

`verify` compiles every module and runs all tests. A pull request must pass it, along with the CodeQL and secret-scan checks.

## Project layout

| Module | Purpose |
| --- | --- |
| `meteor-core` | Plan model, JMeter conversion and safety rules shared by the api and the runner |
| `meteor-runner` | Runs load tests on the user's machine and streams results |
| `meteor-api` | Hosted control plane: accounts, ownership checks, plans, runs, live results and AI |

## Commit messages

Meteor uses [Conventional Commits](https://www.conventionalcommits.org/):

```
feat(core): convert Meteor plans to JMeter test trees
fix(runner): stop the run when the manifest expires
docs: explain runner pairing
```

Common types: `feat`, `fix`, `test`, `docs`, `build`, `ci`, `chore`, `refactor`. Keep each commit to one change that builds and passes its tests on its own.

## Pull request checklist

- [ ] One feature or fix per pull request.
- [ ] Tests added or updated for the change.
- [ ] `./mvnw verify` passes locally.
- [ ] No secrets, keys, tokens or real hostnames in code, tests or docs. Use `example.com` for sample hosts.
- [ ] Docs updated when behaviour or configuration changes.

## Secrets

Never commit a `.env` file, key, token or password. Copy `.env.example` to `.env` for local work; `.gitignore` keeps it out of git, and gitleaks checks every push.

## Load-testing etiquette

Only send load to systems you own or have written permission to test. Meteor enforces this with ownership checks; please don't add features that bypass them.
