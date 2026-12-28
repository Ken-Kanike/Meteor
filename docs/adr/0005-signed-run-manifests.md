# 5. Signed run manifests

## Status

Accepted

## Context

A runner trusts the api to say what to run. If the api, the network or a stored plan were tampered with, a runner
could be told to send load somewhere else.

## Decision

Each job carries a manifest signed with Ed25519: run id, owner, allowed hosts, caps, the SHA-256 of the test and an
expiry one hour out. The runner fetches the public key from `/.well-known/meteor-keys`, and refuses a job whose
manifest doesn't verify, has expired, names another run or doesn't match the test. A host guard then checks every
request's final URL against the manifest.

## Consequences

- The private key must be kept as a host secret; without one, the api makes a temporary key and runners must
  refetch the key after each restart.
- The JDK's own Ed25519 support is enough, so no extra crypto library is needed.
