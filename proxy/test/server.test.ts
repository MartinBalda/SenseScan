import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { request as httpRequest } from "node:http";
import type { AddressInfo } from "node:net";
import { readConfig, startServer } from "../src/server.ts";

const ENV = {
  GS1AR_BASE_URL: "https://gs1.example",
  GS1AR_USER: "user",
  GS1AR_PASSWORD: "very-secret",
};

test("reads the GS1 login, the optional app key and the limit from the environment", () => {
  const config = readConfig({ ...ENV, PROXY_APP_KEY: "key", PROXY_RATE_LIMIT_PER_MINUTE: "12", PORT: "9000" });

  assert.equal(config.appKey, "key");
  assert.equal(config.ratePerMinute, 12);
  assert.equal(config.port, 9000);
});

test("defaults: no app key, 30 lookups a minute, port 8787", () => {
  const config = readConfig(ENV);

  assert.equal(config.appKey, undefined);
  assert.equal(config.ratePerMinute, 30);
  assert.equal(config.port, 8787);
});

test("a missing GS1 entry stops the start, naming the entry and never a value", () => {
  for (const name of Object.keys(ENV)) {
    const env: Record<string, string | undefined> = { ...ENV, [name]: " " };
    assert.throws(() => readConfig(env), (error: Error) => {
      assert.match(error.message, new RegExp(name));
      assert.doesNotMatch(error.message, /very-secret/);
      return true;
    });
  }
});

test("a GS1 address that is not an http or https URL stops the start, naming the entry and never the value", () => {
  for (const value of [
    "wst.gs1.org.ar",
    "ftp://very-secret.example",
    "https//very-secret",
    "https://user:very-secret@gs1.example",
    "https://gs1.example/?key=very-secret",
    "https://gs1.example/#very-secret",
  ]) {
    assert.throws(() => readConfig({ ...ENV, GS1AR_BASE_URL: value }), (error: Error) => {
      assert.match(error.message, /GS1AR_BASE_URL/);
      assert.doesNotMatch(error.message, /very-secret|wst\.gs1/);
      return true;
    });
  }
  assert.equal(readConfig({ ...ENV, GS1AR_BASE_URL: "http://localhost:9000/api/" }).baseUrl, "http://localhost:9000/api/");
});

test("a port above 65535 stops the start", () => {
  assert.throws(() => readConfig({ ...ENV, PORT: "65536" }), /PORT/);
  assert.equal(readConfig({ ...ENV, PORT: "65535" }).port, 65535);
});

test("a method the web Request refuses, such as TRACE, is a 405 through the Node server", async () => {
  const server = await startServer(async () => new Response(null, { status: 200 }), 0);
  try {
    const { port } = server.address() as AddressInfo;
    const answer = await new Promise<{ status: number; allow: string | undefined }>((resolve, reject) => {
      const outgoing = httpRequest({ host: "127.0.0.1", port, method: "TRACE", path: "/v1/gtin/7790040719804" }, (incoming) => {
        incoming.resume();
        incoming.on("end", () => resolve({ status: incoming.statusCode ?? 0, allow: incoming.headers.allow }));
      });
      outgoing.on("error", reject);
      outgoing.end();
    });
    assert.deepEqual(answer, { status: 405, allow: "GET" });
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("a limit that is not a positive whole number stops the start", () => {
  for (const value of ["0", "-1", "ten", "2.5"]) {
    assert.throws(() => readConfig({ ...ENV, PROXY_RATE_LIMIT_PER_MINUTE: value }), /PROXY_RATE_LIMIT_PER_MINUTE/);
  }
});

test("the Node server serves the handler over HTTP", async () => {
  const seen: string[] = [];
  const server = await startServer(async (request, address) => {
    seen.push(`${request.method} ${new URL(request.url).pathname} ${address !== "" ? "with-address" : "no-address"}`);
    return new Response('{"ok":true}', { status: 200, headers: { "content-type": "application/json" } });
  }, 0);
  try {
    const { port } = server.address() as AddressInfo;
    const response = await fetch(`http://127.0.0.1:${port}/v1/gtin/7790040719804`);
    assert.equal(response.status, 200);
    assert.equal(await response.text(), '{"ok":true}');
    assert.deepEqual(seen, ["GET /v1/gtin/7790040719804 with-address"]);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("no source file writes to a log", () => {
  const sources = readdirSync(new URL("../src/", import.meta.url)).filter((name) => name.endsWith(".ts"));
  assert.ok(sources.length > 0);
  for (const name of sources) {
    const text = readFileSync(new URL(`../src/${name}`, import.meta.url), "utf8");
    assert.doesNotMatch(text, /console\.|process\.stdout|process\.stderr/, name);
  }
});

test("git ignores the local files that may hold credentials", () => {
  const ignored = readFileSync(new URL("../.gitignore", import.meta.url), "utf8").split(/\r?\n/);
  for (const entry of [".env", ".env.*", ".dev.vars"]) {
    assert.ok(ignored.includes(entry), entry);
  }
});
