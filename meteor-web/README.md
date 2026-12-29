# Meteor web app

Angular front end for Meteor. It talks only to the Meteor api, under `/api`, and signs people in with
[Clerk](https://clerk.com) (email or Google).

```bash
npm ci
CLERK_PUBLISHABLE_KEY=pk_test_... npm run config   # writes public/config.json; skip it to run without sign-in
npm start        # http://localhost:4200, with /api sent to the api on :8080
npm test         # unit tests with Vitest
npx playwright test   # end-to-end tests against a fake api and a fake Clerk; also saves screenshots/
npm run build    # production build in dist/meteor-web/browser
```

How sign-in works:

- `scripts/write-config.mjs` copies `CLERK_PUBLISHABLE_KEY` from the build environment into `public/config.json`.
  The publishable key is public by design; nothing secret is ever built into the app.
- At start-up the app loads Clerk's browser SDK from the Clerk instance's own Frontend API and shows Clerk's
  sign-in form on `/sign-in` and `/sign-up`.
- Every api call carries the Clerk session token as `Authorization: Bearer ...`. The live results stream is read
  with `fetch` for the same reason, because the browser's `EventSource` can't send that header.

On the hosted service, the web host rewrites `/api` and `/.well-known` to the api.

Design: one set of colour tokens in `src/styles.scss` drives light and dark mode, Angular Material is tuned to
those tokens, and icons are inline SVGs in `src/app/shared/icon.ts`, so the app loads no icon or font files from
other sites. Text is set in Inter, bundled from `@fontsource-variable/inter` (SIL Open Font License).
