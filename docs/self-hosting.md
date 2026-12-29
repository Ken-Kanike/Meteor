<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/meteor-logo-dark.svg" />
    <img src="assets/meteor-logo-light.svg" alt="Meteor" height="56" />
  </picture>
</p>

# Hosting Meteor for free

This guide puts the database on Neon, sign-in on Clerk, the api on Render and the web app on Vercel, all on free
plans. Do the steps in order: each one gives you a value that a later step needs.

Nobody needs a shared AI key. Each person adds their own key, such as a free Gemini or Groq one, on Meteor's Settings
page; it stays in their browser, locked with their passphrase, and is sent only with their own AI requests. Secrets go into
each host's settings, never into the repository.

| Where | What you set |
| --- | --- |
| Neon | A Postgres database |
| Clerk | An application with Email and Google sign-in |
| Render (api) | `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`, `CLERK_ISSUER`, `METEOR_WEB_ORIGIN`, and the secret file `meteor-manifest-key.pem` |
| Vercel (web) | `CLERK_PUBLISHABLE_KEY` |

## 1. Neon: the database

1. Create a project and open **Connect**. Pick the direct connection (not the pooled one) and copy the host,
   database name, user and password.
2. Write the URL in JDBC form, with the user and password left out:
   `jdbc:postgresql://<host>/<database>?sslmode=require`

Keep the three values for step 4. Liquibase creates the tables on the api's first start.

## 2. Clerk: sign-in

1. In the [Clerk dashboard](https://dashboard.clerk.com), create an application. Under sign-in options, turn on
   **Email** and **Google**. A development instance works on any address, including `*.vercel.app`, and uses
   Clerk's shared Google credentials, so there is nothing to set up at Google.
2. Open **Configure > API keys** and copy two values:
   - the **Publishable key** (`pk_test_...`), for Vercel in step 5;
   - the **Frontend API URL** (such as `https://your-app-12.clerk.accounts.dev`), for Render in step 4.
   Meteor does not use the secret key; leave it where it is.
3. Recommended: open **Configure > Sessions > Customize session token** and add these claims, so Meteor can show
   people by their email address. Without them Meteor still works and shows the Clerk user id instead.

   ```json
   {
     "email": "{{user.primary_email_address}}",
     "name": "{{user.full_name}}"
   }
   ```

Clerk's production instances need a domain you own. When you move to one, add its Frontend API host (such as
`clerk.example.com`) to `script-src` and `connect-src` in `meteor-web/vercel.json`, next to `*.clerk.accounts.dev`,
and use the production keys in steps 4 and 5.

## 3. The manifest signing key

Runs are signed so a runner only does what the api allowed. Make the key on your own machine:

```bash
openssl genpkey -algorithm ed25519 -out meteor-manifest-key.pem
```

Keep this file private. It goes to Render as a secret file in step 4.

## 4. Render: the api

1. Choose **New > Blueprint** and pick your copy of this repository. Render reads `render.yaml` and creates the
   `meteor-api` web service on the free plan.
2. Fill in the values it asks for:

   | Variable | Value |
   | --- | --- |
   | `SPRING_DATASOURCE_URL` | The JDBC URL from step 1 |
   | `SPRING_DATASOURCE_USERNAME` | The Neon user |
   | `SPRING_DATASOURCE_PASSWORD` | The Neon password |
   | `CLERK_ISSUER` | The Clerk Frontend API URL from step 2 |
   | `METEOR_WEB_ORIGIN` | Your Vercel address, such as `https://meteorjs.vercel.app`, with no trailing slash |

   The first deploy fails, because the signing key isn't there yet. That is expected; step 3 fixes it.
3. Open the service's **Environment > Secret Files**, add a file named `meteor-manifest-key.pem` and paste the
   contents of the file from step 3. Save, and let Render deploy.
4. Note the service's address at the top of its page. If it isn't `https://meteor-api.onrender.com` (Render adds
   a suffix when the name is taken), change every `meteor-api.onrender.com` in `meteor-web/vercel.json` to your
   address and push that change.
5. Open `<your Render address>/actuator/health/readiness`. It should answer `{"status":"UP"}`. The first start
   takes a few minutes while the image builds.

The free plan sleeps after 15 minutes without traffic; the first request after that waits about a minute.

## 5. Vercel: the web app

1. If the project isn't there yet, import the repository and set the root directory to `meteor-web`.
   `vercel.json` sets the build.
2. Open **Settings > Environment Variables** and add `CLERK_PUBLISHABLE_KEY` with the publishable key from step 2,
   for the Production environment. It is public by design; the build writes it into `config.json`.
3. Open **Deployments**, pick the latest one and choose **Redeploy**, so the build picks up the new variable and any
   change to `vercel.json` from step 4.

Vercel forwards `/api` and `/.well-known` to the api, so the browser only ever talks to one address. Sign-in works
on the production address; preview addresses have other origins, which the api refuses unless you list them in
`CLERK_AUTHORIZED_PARTIES` on Render (comma-separated, next to the production address).

## 6. Check it

1. Open your Vercel address, choose **Get started**, and sign up with your email or Google. You should land on the
   dashboard with your name at the top right.
2. Open **Settings**, choose a passphrase, add a Gemini key from [Google AI Studio](https://aistudio.google.com/apikey)
   or a Groq key from the [Groq console](https://console.groq.com/keys), and press **Test key**.
3. On **Hosts**, verify a host you own; on the dashboard, pair a runner and start it with the Docker command shown;
   then start a small run from a plan. The web app only tests public hosts you have proved. To practise on the demo
   shop on your own machine, run it [offline](runner.md#offline-run-a-file).

If sign-in loads but every page says the session ended, check that `CLERK_ISSUER` is the Frontend API URL of the
same Clerk instance as the publishable key, and that `METEOR_WEB_ORIGIN` matches the address in the browser exactly.

## On Kubernetes

The Helm chart runs the gateway, api and web app as non-root users with read-only filesystems. Secrets come only
from the Secret you create:

```bash
kubectl create secret generic meteor-secrets \
  --from-literal=SPRING_DATASOURCE_PASSWORD=... \
  --from-literal=CLERK_ISSUER=https://your-app.clerk.accounts.dev
helm install meteor deploy/helm/meteor
kubectl port-forward svc/meteor-gateway 8000:8000
```

The chart includes a single Postgres for trying it out. Set `postgres.enabled=false` and `postgres.url` to use your
own. Every setting is explained in [values.yaml](../deploy/helm/meteor/values.yaml).
