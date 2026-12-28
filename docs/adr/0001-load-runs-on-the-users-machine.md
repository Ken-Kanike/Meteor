# 1. Load runs on the user's machine

## Status

Accepted

## Context

Sending load costs CPU and bandwidth, which free hosting tiers don't allow. A hosted service that sends load
can also be pointed at sites the user doesn't own.

## Decision

The hosted service plans, signs, watches and explains runs. A runner the user starts with Docker on their own
machine sends the load. The runner makes outgoing requests only, so nobody needs to open a port.

## Consequences

- Hosting stays on free tiers however many tests people run.
- Abuse is limited to what one person's machine and network can send, and every run still needs a verified host
  and a signed manifest.
- Users must install Docker and keep the runner running during a test.
