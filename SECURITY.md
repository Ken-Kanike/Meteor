# Security policy

## Reporting a vulnerability

Please report security problems privately through GitHub's **Report a vulnerability** button on the repository's Security tab. If you don't see that button, open an issue that only asks for a private contact. Never put the details in a public issue.

Include what you found, how to reproduce it and what an attacker could do with it. You'll get a reply as soon as possible, and fixes are released before details are made public.

## Reporting abuse

If Meteor traffic is reaching a system you own without your permission, report it the same way. Every Meteor request carries a `User-Agent` of the form `Meteor/<version> (run <id>)`; include that run id so the run can be traced and the account suspended.

## Supported versions

Meteor is in early development. Security fixes go to the latest release on `main`.

## Scope

In scope: the api, the runner, the web app, the ownership-check and manifest-signing logic, and the container images.

Out of scope: Apache JMeter itself (report those to the Apache JMeter project) and the free hosting providers.
