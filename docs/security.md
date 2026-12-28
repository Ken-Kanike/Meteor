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

Users sign in with GitHub; Meteor asks only for `read:user`. Sessions use HttpOnly, SameSite=Lax cookies and CSRF
tokens. Runner tokens are shown once and stored only as SHA-256 hashes; users can revoke them.

## Secrets

Keys live only in the host's environment settings or secret files. `.env.example` holds placeholders, gitleaks
scans every push and the full history, and Trivy scans for secrets, vulnerable dependencies and config mistakes.
Prompts to AI providers go through a redactor first, and AI-written text is rendered through Angular's sanitizer.

## Reporting a problem

See [SECURITY.md](../SECURITY.md) for reporting vulnerabilities privately and for reporting abuse with a run id
from the `User-Agent` header.
