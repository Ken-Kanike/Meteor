# 6. Clerk sign-in and personal AI keys

## Status

Accepted. Replaces the GitHub sign-in and server-held AI keys of the first release.

## Context

GitHub sign-in shut out people without a GitHub account, needed an OAuth app per deployment and tied the api to a
session cookie behind the web host's rewrites. The AI features ran on keys held by the server, so one operator's
free quota was shared by every user and ran out quickly.

## Decision

People sign in with Clerk, by email or Google. The web app loads Clerk's browser SDK and sends the Clerk session
token as a bearer token; the api is an OAuth 2 resource server that checks the token's signature, issuer, expiry
and authorized party, and keeps users by their Clerk user id. The api keeps no session, so it needs no CSRF tokens.

Each person adds their own key, first from Gemini or Groq and later from five more
providers, on a Settings page. The key stays in their browser, sealed with
AES-256-GCM under a key derived from their passphrase, and the web app sends it with their AI requests only. The api
uses it for that request and never stores it, so the server holds no AI key and nobody has to trust it with one.
Calling the providers straight from the browser would hide keys from the api too, but it would move the redaction
and the number checks out of the Java service, so the api stays the only caller. One database stays: per-person
databases would add setup for every user and give little in return.

## Consequences

- No OAuth app to register; a Clerk development instance works on any address, including `*.vercel.app`.
- Clerk's production instances need a domain of one's own, and that domain must be added to the web app's CSP.
- Keys must be added again on each browser or device, and a forgotten passphrase means adding them again.
- Each person spends only their own AI quota, and AI is off for anyone who hasn't saved a key.
