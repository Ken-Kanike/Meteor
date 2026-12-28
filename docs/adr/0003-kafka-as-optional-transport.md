# 3. Kafka is an optional transport

## Status

Accepted

## Context

Kafka fits the stream of per-second results well, but no lasting free hosted Kafka exists: the best-known free
tier powers off and deletes services on January 16, 2027.

## Decision

Results travel through a `MetricsTransport` interface. The hosted service uses HTTPS. The local Docker stack and
the Helm chart can use Kafka, with batches keyed by run id so each run stays ordered on one partition. The api
stores batches from either path through the same checks.

## Consequences

- The hosted service stays free and simple.
- The Kafka path is covered by Testcontainers tests against a real broker, so it stays working.
- Kafka gives no reply, so Kafka runners ask the api whether to stop at most every five seconds.
