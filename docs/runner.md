<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/meteor-logo-dark.svg" />
    <img src="assets/meteor-logo-light.svg" alt="Meteor" height="56" />
  </picture>
</p>

# The runner

The runner is the part of Meteor that sends load. It runs on your machine, in Docker or as a jar.

## Offline: run a file

```bash
docker run --rm -v "$PWD:/work" ghcr.io/ken-kanike/meteor-runner \
  run --plan=/work/plan.json --confirm-ownership
```

`--confirm-ownership` states that you own, or may test, every host the file calls. Try it with
[the demo shop's plan](examples/demo-shop.json); the [README](../README.md#test-a-local-app-offline) has the commands.
Offline mode is also the way to test an app on localhost, which the web app won't do. The runner prints a table per
request and exits with `0` when every pass rule held, `1` when a rule failed or the run stopped for errors, and `2`
when the run could not start. Add `--allow-scripts` to run a `.jmx` file with JSR223, BeanShell or OS Process
elements.

## Connected: take runs from the web app

1. Pair a runner on the dashboard and copy the command it shows. The token is shown once.
2. Run it:

```bash
docker run --rm -e METEOR_RUNNER_TOKEN=<token> ghcr.io/ken-kanike/meteor-runner connect --api=https://meteorjs.vercel.app
```

Use your own web app's address if you host Meteor yourself. The runner long-polls for jobs over HTTPS. Use `--token-file` instead of the environment variable if you prefer.
Inside Docker Compose or a cluster, add `--private-network` to allow a plain `http://` api address, and
`--metrics=kafka --kafka-bootstrap=<host:port>` to send results through Kafka.

## What the runner refuses

- A job whose manifest doesn't verify, has expired, names another run or doesn't match the test.
- A plan or `.jmx` file that calls a host the manifest doesn't list, or builds hosts from variables.
- Scripts in a `.jmx` file, unless the runner itself was started with `--allow-scripts`.

Uploaded tests are scaled to the run caps (500 users, 30 minutes), never follow redirects, and stop by themselves
when more than half of requests fail for 30 seconds. Every request carries `User-Agent: Meteor/<version> (run <id>)`
so the owner of the target can see where it came from.

## When something goes wrong

| You see | What to do |
| --- | --- |
| `Could not reach the api ...; retrying in 2 s` | Usually the free server is waking up, which takes about a minute. Leave it running; it connects by itself. |
| `the api refused this runner's token; pair the runner again` | The token was mistyped or the runner was revoked. Pair a new one on the dashboard. |
| `set METEOR_RUNNER_TOKEN or pass --token-file` | The token didn't reach the container. Keep `-e METEOR_RUNNER_TOKEN=...` before the image name. |
| `Refused run ...` | The signed permission doesn't cover this test. The rest of the line says why. |
| The run stays queued | No runner is connected. A queued run is cancelled after an hour. |
| `stopped` early with many errors | More than half of the requests failed for 30 seconds. The site is likely past its limit; try fewer users. |
