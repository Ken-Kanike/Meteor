# 4. One hosted service

## Status

Accepted. The cookie part no longer applies: the web app now sends a bearer token (see 0006).

## Context

Free hosting gives one small instance (512 MB) that sleeps when idle. A gateway, a config server and several
services would not fit, and each would wake up separately.

## Decision

The hosted service is one Spring Boot api. The web host's rewrites play the gateway's part, which also keeps the
session cookie first-party. The Spring Cloud Gateway runs in the local and Kubernetes stacks, where it adds request
ids and secure headers in front of the api and web app.

## Consequences

- The first request after a quiet spell waits about a minute while the api wakes up.
- In-memory limits (the AI allowance and rate limits) are per instance, which is correct for one instance.
