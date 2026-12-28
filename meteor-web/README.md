# Meteor web app

Angular front end for Meteor. It talks only to the Meteor api, under `/api`.

```bash
npm ci
npm start        # http://localhost:4200, with /api and sign-in sent to the api on :8080
npm test         # unit tests with Vitest
npm run build    # production build in dist/meteor-web/browser
```

On the hosted service, the web host rewrites `/api`, `/oauth2`, `/login` and `/.well-known` to the api, so the session cookie stays first-party.
