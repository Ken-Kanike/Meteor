# Security model

Meteor sends real load, so most of its design is about making sure that load only reaches services the user is
allowed to test.

## Ownership

A host must be proved before any plan that calls it can run: a DNS TXT record at `_meteor-challenge.<host>` or a
file at `https://<host>/.well-known/meteor-challenge.txt`. Proofs last 30 days and cover one exact host. File checks
refuse private, loopback and link-local addresses, follow no redirects and read at most 1 KB.

## Limits, enforced twice

The api checks hosts and caps when a run starts and signs them into the manifest. The runner checks them again
before sending a request, and its host guard checks every final URL. Hosted caps are 500 users, 30 minutes, one
active run per user, and an automatic stop when more than half of requests fail for 30 seconds.

## Accounts and tokens

People sign in with Clerk, by email or Google; Meteor stores no passwords. The web app sends Clerk's short-lived
session token as a bearer token on each call, and the api checks its RS256 signature against the instance's
published keys, its issuer, expiry and the `azp` claim, which must be the web app's own origin. Because no cookie
carries the sign-in, a form on another site can't act for the user, so the api needs no CSRF tokens. Runner
tokens are shown once and stored only as SHA-256 hashes; users can revoke them.

## AI keys

Each person saves their own Gemini or Groq key on the Settings page. The api encrypts it with AES-256-GCM under
`METEOR_SECRETS_KEY` before it is stored, with a fresh nonce per key and the user id and provider bound in as
associated data, so a copied database reveals nothing and a stored key can't be moved to another account. Keys
are never sent back to the browser, never logged and never written to the audit log; the page only learns which
providers have one. A key is decrypted only for the length of that person's own AI request. Removing a key deletes
its row, and deleting an account deletes its keys.

## Secrets

Server keys live only in the host's environment settings or secret files. `.env.example` holds placeholders, gitleaks
scans every push and the full history, and Trivy scans for secrets, vulnerable dependencies and config mistakes.
Prompts to AI providers go through a redactor first, and AI-written text is rendered through Angular's sanitizer.

## Reporting a problem

See [SECURITY.md](../SECURITY.md) for reporting vulnerabilities privately and for reporting abuse with a run id
from the `User-Agent` header.
