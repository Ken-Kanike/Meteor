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

Each person saves their own Gemini or Groq key on a Settings page. The api encrypts keys with AES-256-GCM under a
key from the host's environment, never returns them, and uses them only for that person's own AI requests. The
server holds no AI key. One database stays: per-person databases would add setup for every user and give little
in return.

## Consequences

- No OAuth app to register; a Clerk development instance works on any address, including `*.vercel.app`.
- Clerk's production instances need a domain of one's own, and that domain must be added to the web app's CSP.
- A lost or changed `METEOR_SECRETS_KEY` makes saved AI keys unreadable; people then save them again.
- Each person spends only their own AI quota, and AI is off for anyone who hasn't saved a key.
