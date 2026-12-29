"""Runs Meteor's whole loop for real: api, Postgres, Kafka, both runner modes and the demo shop, in Docker.

    python3 ops/e2e/run.py

Needs Docker with Compose, Python 3 and openssl. Sign-in uses throwaway keys served from this script in place of Clerk.
The only shortcut is the ownership proof: the demo shop has no public address, so its host is marked verified in the
database after the test has checked that an unproved host is refused.
"""
import base64
import http.server
import json
import os
import subprocess
import tempfile
import threading
import time
import urllib.error
import urllib.request
import uuid

API = "http://127.0.0.1:8080"
WEB_ORIGIN = "http://localhost:8000"
SHOP = "http://shop.example.com:9000"
COMPOSE = ["docker", "compose", "-f", "compose.yaml", "-f", "ops/e2e/compose.yaml"]


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


class FakeClerk:
    """Signs session tokens and serves the matching public key."""

    def __init__(self):
        self.key = os.path.join(tempfile.mkdtemp(), "clerk.pem")
        subprocess.run(["openssl", "genpkey", "-algorithm", "RSA", "-pkeyopt", "rsa_keygen_bits:2048", "-out", self.key],
                       check=True, capture_output=True)
        modulus = subprocess.run(["openssl", "rsa", "-in", self.key, "-noout", "-modulus"], check=True,
                                 capture_output=True, text=True).stdout.strip().split("=")[1]
        jwks = json.dumps({"keys": [{"kty": "RSA", "use": "sig", "alg": "RS256", "kid": "e2e",
                                     "n": b64(bytes.fromhex(modulus)), "e": "AQAB"}]}).encode()

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(jwks)))
                self.end_headers()
                self.wfile.write(jwks)

            def log_message(self, *args):
                pass

        server = http.server.ThreadingHTTPServer(("0.0.0.0", 9999), Handler)
        threading.Thread(target=server.serve_forever, daemon=True).start()

    def token(self, user):
        now = int(time.time())
        claims = {"iss": "http://clerk.test", "sub": user, "azp": WEB_ORIGIN, "iat": now, "nbf": now - 5,
                  "exp": now + 3600, "email": user + "@example.com"}
        head = b64(json.dumps({"alg": "RS256", "typ": "JWT", "kid": "e2e"}).encode())
        text = head + "." + b64(json.dumps(claims).encode())
        signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", self.key], input=text.encode(), check=True,
                                   capture_output=True).stdout
        return text + "." + b64(signature)


class Client:
    def __init__(self, token):
        self.token = token

    def call(self, method, path, body=None, expect=None, headers=None, raw=False):
        data = body if isinstance(body, bytes) else None if body is None else json.dumps(body).encode()
        request = urllib.request.Request(API + path, data=data, method=method)
        if data is not None:
            request.add_header("Content-Type", "application/json")
        if self.token:
            request.add_header("Authorization", "Bearer " + self.token)
        for name, value in (headers or {}).items():
            request.add_header(name, value)
        try:
            with urllib.request.urlopen(request, timeout=60) as response:
                status, content = response.status, response.read()
        except urllib.error.HTTPError as error:
            status, content = error.code, error.read()
        wanted = expect if expect is not None else range(200, 300)
        assert status in wanted, f"{method} {path} answered {status}: {content[:400]!r}"
        return content if raw else json.loads(content) if content else None


def compose(*args, env=None, check=True, **kwargs):
    return subprocess.run([*COMPOSE, *args], check=check, env={**os.environ, **(env or {})}, **kwargs)


def wait_for(what, ready, seconds):
    deadline = time.time() + seconds
    while time.time() < deadline:
        try:
            value = ready()
        except (OSError, AssertionError):
            value = None
        if value:
            return value
        time.sleep(1)
    raise AssertionError(f"timed out waiting for {what}")


def healthy():
    return b"UP" in Client(None).call("GET", "/actuator/health/readiness", raw=True)


def logs(service):
    return compose("logs", "--no-color", service, capture_output=True, text=True).stdout


def plan(name, users, ramp, hold):
    def step(label, path):
        return {"name": label, "method": "GET", "url": SHOP + path, "headers": {}, "body": None, "thinkTimeMs": 200}
    return {"name": name, "load": {"users": users, "rampUpSeconds": ramp, "holdSeconds": hold},
            "scenarios": [{"name": "browse", "weight": 100,
                           "steps": [step("List", "/products"), step("One", "/products/7")]}],
            "criteria": [{"metric": "P95_MS", "max": 5000}, {"metric": "ERROR_RATE_PERCENT", "max": 1}]}


def finish(me, run_id, seconds):
    def done():
        run = me.call("GET", f"/api/v1/runs/{run_id}")
        assert run["status"] not in ("FAILED", "CANCELLED") or run["stopReason"] == "stopped by the user", run
        return run if run["status"] in ("DONE", "FAILED", "CANCELLED") else None
    deadline = time.time() + seconds
    while time.time() < deadline:
        run = done()
        if run:
            return run
        time.sleep(1)
    raise AssertionError(f"run {run_id} did not finish")


def check_numbers(me, run_id, users):
    rows = me.call("GET", f"/api/v1/runs/{run_id}/metrics")
    samples, errors = sum(r["samples"] for r in rows), sum(r["errors"] for r in rows)
    assert samples > 20 and errors == 0, f"{samples} samples, {errors} errors in {len(rows)} rows"
    assert len(rows) >= 5, rows
    return f"{samples} requests over {len(rows)} seconds, no errors"


def live_events(me, run_id):
    request = urllib.request.Request(f"{API}/api/v1/runs/{run_id}/live",
                                     headers={"Authorization": "Bearer " + me.token, "Accept": "text/event-stream"})
    found = 0
    with urllib.request.urlopen(request, timeout=30) as stream:
        for line in stream:
            if line.startswith(b"data:"):
                found += 1
                if found == 3:
                    return found
    return found


def main():
    clerk = FakeClerk()
    me, other, nobody = Client(clerk.token("user_e2e")), Client(clerk.token("user_other")), Client(None)

    compose("--profile", "demo", "--profile", "runner", "build", "--quiet")
    compose("--profile", "demo", "up", "-d", "postgres", "kafka", "api", "demo-target")
    wait_for("the api", healthy, 180)
    print("ok  the api starts on an empty database")

    nobody.call("GET", "/api/v1/me", expect=[401])
    me.call("GET", "/api/v1/me")
    print("ok  signed-in people get in, others don't")

    me.call("POST", "/api/v1/targets", {"host": "localhost", "method": "FILE"}, expect=[400])
    me.call("POST", "/api/v1/targets", {"host": "shop.example.com", "method": "FILE"})
    saved = me.call("POST", "/api/v1/plans", plan("Browse", 5, 2, 10))
    kafka_runner = me.call("POST", "/api/v1/runners", {"name": "kafka"})
    http_runner = me.call("POST", "/api/v1/runners", {"name": "http"})
    me.call("POST", "/api/v1/runs", {"planId": saved["id"]}, expect=range(400, 500))
    print("ok  a run against an unproved host is refused")

    compose("exec", "-T", "postgres", "psql", "-q", "-U", "meteor", "-d", "meteor", "-c",
            "update target set status = 'VERIFIED', verified_at = now(), expires_at = now() + interval '1 day' "
            "where host = 'shop.example.com'")

    tokens = {"METEOR_RUNNER_TOKEN": kafka_runner["token"], "HTTP_RUNNER_TOKEN": http_runner["token"]}
    compose("stop", "api")
    compose("--profile", "runner", "up", "-d", "--no-deps", "runner-http", env=tokens)
    wait_for("the runner to notice the api is down", lambda: "retrying in" in logs("runner-http"), 60)
    compose("start", "api")
    wait_for("the api", healthy, 180)
    wait_for("the runner", lambda: "Connected as runner" in logs("runner-http"), 90)
    print("ok  a runner started while the api sleeps waits for it")

    run = me.call("POST", "/api/v1/runs", {"planId": saved["id"], "runnerId": http_runner["runner"]["id"]})
    me.call("POST", "/api/v1/runs", {"planId": saved["id"]}, expect=range(400, 500))
    other.call("GET", f"/api/v1/runs/{run['id']}", expect=[404])
    assert live_events(me, run["id"]) == 3
    done = finish(me, run["id"], 90)
    assert done["status"] == "DONE" and not done["stopReason"], done
    print("ok  a plan runs over HTTP:", check_numbers(me, run["id"], 5))

    report = me.call("POST", f"/api/v1/runs/{run['id']}/report")
    assert "##" in report["markdown"] and json.loads(report["facts"]), report
    print("ok  the run gets a report without an AI key, from", report["model"])

    jmx = me.call("GET", f"/api/v1/plans/{saved['id']}/export.jmx", raw=True)
    edge = uuid.uuid4().hex
    form = (f"--{edge}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"browse.jmx\"\r\n"
            "Content-Type: application/xml\r\n\r\n").encode() + jmx + f"\r\n--{edge}--\r\n".encode()
    imported = me.call("POST", "/api/v1/plans/import", form,
                       headers={"Content-Type": f"multipart/form-data; boundary={edge}"})
    assert imported["inspection"]["hosts"] == ["shop.example.com"], imported
    compose("--profile", "runner", "up", "-d", "--no-deps", "runner", env=tokens)
    run = me.call("POST", "/api/v1/runs",
                  {"planId": imported["plan"]["id"], "runnerId": kafka_runner["runner"]["id"]})
    assert finish(me, run["id"], 150)["status"] == "DONE"
    print("ok  a JMeter file runs over Kafka:", check_numbers(me, run["id"], 5))

    long = me.call("POST", "/api/v1/plans", plan("Long", 3, 0, 300))
    run = me.call("POST", "/api/v1/runs", {"planId": long["id"], "runnerId": http_runner["runner"]["id"]})
    wait_for("the run", lambda: me.call("GET", f"/api/v1/runs/{run['id']}")["status"] == "RUNNING", 60)
    time.sleep(3)
    me.call("POST", f"/api/v1/runs/{run['id']}/stop")
    stopped = finish(me, run["id"], 40)
    print("ok  Stop ends a five-minute run early:", stopped["stopReason"])

    folder = tempfile.mkdtemp()
    os.chmod(folder, 0o755)
    with open(os.path.join(folder, "plan.json"), "w", encoding="utf-8") as file:
        json.dump(plan("Offline", 3, 0, 5), file)
    offline = compose("--profile", "runner", "run", "--rm", "--no-deps", "-T", "-v", f"{folder}:/plans:ro", "runner",
                      "run", "--plan=/plans/plan.json", "--confirm-ownership", check=False, capture_output=True, text=True)
    assert offline.returncode == 0 and "List" in offline.stdout, offline.stdout + offline.stderr
    print("ok  the runner image runs a plan offline")

    me.call("DELETE", f"/api/v1/runners/{http_runner['runner']['id']}")
    wait_for("the revoked runner to stop", lambda: "pair the runner again" in logs("runner-http"), 60)
    print("ok  a revoked runner stops")
    print("Everything works.")


if __name__ == "__main__":
    main()
