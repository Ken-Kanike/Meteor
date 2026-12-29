# Hosting Meteor for free

This guide puts the api on Render, the database on Neon, sign-in on Clerk and the web app on Vercel, all on free
plans. Nobody needs a shared AI key: each person saves their own free Gemini or Groq key on Meteor's Settings page.
Secrets go into each host's settings, never into the repository.

| Where | What you set |
| --- | --- |
| Neon | A Postgres database |
| Clerk | An application with email and Google sign-in |
| Render (api) | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `CLERK_ISSUER`, `METEOR_WEB_ORIGIN`, `METEOR_SECRETS_KEY`, and the secret file `meteor-manifest-key.pem` |
| Vercel (web) | `CLERK_PUBLISHABLE_KEY` |

## 1. Database on Neon

1. Create a project and copy its connection details.
2. Write the URL in JDBC form: `jdbc:postgresql://<host>/<database>?sslmode=require`. The user and password go in
   their own settings, not in the URL.

Liquibase creates the tables on the api's first start.

## 2. Sign-in on Clerk

1. Create an application in the [Clerk dashboard](https://dashboard.clerk.com). Turn on **Email** and **Google**
   as sign-in options. A development instance works on any address, including `*.vercel.app`, and uses Clerk's
   shared Google credentials, so there is nothing to set up at Google.
2. Under **API keys**, copy the **Publishable key** (`pk_test_...`) for Vercel, and the **Frontend API URL**
   (such as `https://your-app.clerk.accounts.dev`) for Render. Meteor does not need the secret key.
3. Optional but recommended: under **Sessions > Customize session token**, add
   `{"email": "{{user.primary_email_address}}", "name": "{{user.full_name}}"}` so the api can show people by their
   email address. Without it, Meteor still works and shows the Clerk user id.

Clerk's production instances need a domain you own. When you move to one, add its Frontend API host (such as
`clerk.example.com`) to `script-src` and `connect-src` in `meteor-web/vercel.json`, next to `*.clerk.accounts.dev`.

## 3. Keys you make yourself

The manifest signing key, uploaded to Render as a secret file:

```bash
openssl genpkey -algorithm ed25519 -out meteor-manifest-key.pem
```

The key that encrypts people's saved AI keys, pasted into Render as `METEOR_SECRETS_KEY`:

```bash
openssl rand -base64 32
```

Keep both private and keep `METEOR_SECRETS_KEY` stable. If it changes, saved AI keys can no longer be read and
people save them again.

## 4. Api on Render

1. New > Blueprint, and pick your copy of this repository. Render reads `render.yaml`.
2. Fill in the values it asks for: the Neon URL, user and password, `CLERK_ISSUER` (the Frontend API URL from
   step 2), your Vercel address as `METEOR_WEB_ORIGIN` (such as `https://meteorjs.vercel.app`, with no trailing
   slash) and `METEOR_SECRETS_KEY` from step 3.
3. Under the service's Environment, add a secret file named `meteor-manifest-key.pem` with the key from step 3.

The free plan sleeps after 15 minutes without traffic; the first request after that waits about a minute.

## 5. Web app on Vercel

1. Import the repository and set the root directory to `meteor-web`. `vercel.json` sets the build.
2. Under Settings > Environment Variables, add `CLERK_PUBLISHABLE_KEY` with the publishable key from step 2, then
   redeploy. The build writes it into `config.json`; it is public by design.
3. If your Render service isn't called `meteor-api`, change the `meteor-api.onrender.com` addresses in
   `meteor-web/vercel.json` to yours.

Vercel forwards `/api` and `/.well-known` to the api, so the browser only ever talks to one address.

## 6. Check it

Open the Vercel address, sign in with your email or Google, and open **Settings** to save a Gemini key from
[Google AI Studio](https://aistudio.google.com/apikey) or a Groq key from the [Groq console](https://console.groq.com/keys).
Then verify a host you own, pair a runner and start a small run. The demo shop
(`docker compose --profile demo up`) is a safe first target on your own machine.
