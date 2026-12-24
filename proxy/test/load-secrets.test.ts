import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { secretsFrom } from "../scripts/load-secrets.ts";

test("the four proxy secrets are read from local.properties, trimmed, comments and other keys ignored", () => {
  const text = [
    "# comment",
    "sdk.dir=C\\:\\\\Android",
    "gs1ar.baseUrl = https://wst.gs1.org.ar ",
    "gs1ar.user=someone",
    "gs1ar.password=p=ss word",
    "gs1ar.proxyKey=abc123",
    "gs1ar.proxyUrl=https://x.workers.dev",
  ].join("\r\n");

  // The app key goes first: each secret redeploys the worker, and a worker with the GS1 login but
  // no key yet would answer anyone.
  assert.deepEqual(secretsFrom(text), [
    ["PROXY_APP_KEY", "abc123"],
    ["GS1AR_BASE_URL", "https://wst.gs1.org.ar"],
    ["GS1AR_USER", "someone"],
    ["GS1AR_PASSWORD", "p=ss word"],
  ]);
});

test("a missing entry stops before anything is sent, naming the entry and never a value", () => {
  assert.throws(() => secretsFrom("gs1ar.baseUrl=https://wst.gs1.org.ar\ngs1ar.user=someone\ngs1ar.password=secret-value"), (error: Error) => {
    assert.match(error.message, /gs1ar\.proxyKey/);
    assert.doesNotMatch(error.message, /secret-value|someone/);
    return true;
  });
});

test("the script runs when started directly, without relying on import.meta.main", () => {
  const source = readFileSync(new URL("../scripts/load-secrets.ts", import.meta.url), "utf8");

  assert.doesNotMatch(source, /import\.meta\.main/);
  assert.match(source, /stdin\.on\("error"/);
});
