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

Meteor's server never stores anyone's AI key. Each person adds their own Gemini or Groq key on the Settings page,
and it stays in their browser:

- The browser derives an AES-256-GCM key from the person's passphrase with PBKDF2-SHA256 (600,000 rounds and a
  random salt) and seals the AI keys with it in local storage, one record per Clerk user. The passphrase itself is
  never stored or sent anywhere.
- Unlocked keys live only in the page's memory, until the tab closes or the person presses Lock now.
- The web app adds them, as `X-Meteor-Gemini-Key` and `X-Meteor-Groq-Key`, only to calls that use AI: plan drafts,
  run reports, `.jmx` explanations, the AI status and the key check. Every call goes over HTTPS.
- The api uses a key for that one request. It never writes it to the database, the audit log or the logs, never
  returns it, and logs a provider failure by its exception type only.

The trade-off: keys must be added again on each browser or device, and a forgotten passphrase means removing the
keys from that browser and adding them again. Anyone with access to the unlocked browser tab can use the keys, as
with any saved credential; revoke a key in the provider's console if a device is lost.

## Secrets

Server secrets live only in the host's environment settings or secret files. `.env.example` holds placeholders, gitleaks
scans every push and the full history, and Trivy scans for secrets, vulnerable dependencies and config mistakes.
Prompts to AI providers go through a redactor first, and AI-written text is rendered through Angular's sanitizer.

## Reporting a problem

See [SECURITY.md](../SECURITY.md) for reporting vulnerabilities privately and for reporting abuse with a run id
from the `User-Agent` header.
