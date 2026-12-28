# Hosting Meteor for free

This guide puts the api on Render, the database on Neon and the web app on Vercel, all on free plans, with AI
from Google Gemini and Groq's free tiers. Secrets go into each host's settings, never into the repository.

## 1. Database on Neon

1. Create a project and copy its connection details.
2. Write the URL in JDBC form: `jdbc:postgresql://<host>/<database>?sslmode=require`.

Liquibase creates the tables on the api's first start.

## 2. GitHub sign-in

1. In GitHub, go to Settings > Developer settings > OAuth Apps > New OAuth App.
2. Homepage URL: your Vercel address. Callback URL: `<your Vercel address>/login/oauth2/code/github`.
3. Copy the client id and create a client secret.

## 3. Manifest signing key

```bash
openssl genpkey -algorithm ed25519 -out meteor-manifest-key.pem
```

Keep this file private. You'll upload it to Render as a secret file.

## 4. AI keys (optional)

Create a free Gemini API key in Google AI Studio and a free Groq API key. Either one is enough; with neither, the
AI buttons say AI is off and reports use Meteor's written template.

## 5. Api on Render

1. New > Blueprint, and pick your copy of this repository. Render reads `render.yaml`.
2. Fill in the values it asks for: the Neon URL, user and password, the GitHub client id and secret, your Vercel
   address as `METEOR_WEB_ORIGIN` and `METEOR_PUBLIC_URL`, and the AI keys.
3. Under the service's Environment, add a secret file named `meteor-manifest-key.pem` with the key from step 3.

The free plan sleeps after 15 minutes without traffic; the first request after that waits about a minute.

## 6. Web app on Vercel

1. Import the repository and set the root directory to `meteor-web`. `vercel.json` sets the build.
2. If your Render service isn't called `meteor-api`, change the `meteor-api.onrender.com` addresses in
   `meteor-web/vercel.json` to yours.

Vercel forwards `/api`, `/oauth2` and `/login` to the api, so the browser only ever talks to one address.

## 7. Check it

Open the Vercel address, sign in with GitHub, verify a host you own, pair a runner and start a small run. The demo
shop (`docker compose --profile demo up`) is a safe first target on your own machine.
