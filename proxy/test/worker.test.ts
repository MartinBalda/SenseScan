import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { createWorker } from "../src/worker.ts";
import type { ProxyConfig } from "../src/server.ts";

const ENV = {
  GS1AR_BASE_URL: "https://gs1.example",
  GS1AR_USER: "user",
  GS1AR_PASSWORD: "very-secret",
};
const PRODUCT = '{"Descripcion":"GALLETITAS"}';

function setup() {
  const configs: ProxyConfig[] = [];
  const asked: string[] = [];
  const worker = createWorker((config) => {
    configs.push(config);
    return async (digits) => {
      asked.push(digits);
      return { status: 200, body: PRODUCT };
    };
  });
  const get = (env: Record<string, string>, headers: Record<string, string> = {}) =>
    worker.fetch(new Request("https://proxy.example.workers.dev/v1/gtin/7790040719804", { headers }), env);
  return { configs, asked, get };
}

test("a lookup on the Workers host answers with GS1's body", async () => {
  const proxy = setup();

  const response = await proxy.get(ENV, { "CF-Connecting-IP": "203.0.113.7" });

  assert.equal(response.status, 200);
  assert.equal(await response.text(), PRODUCT);
  assert.deepEqual(proxy.asked, ["7790040719804"]);
});

test("the GS1 client is made once per configuration, not once per request", async () => {
  const proxy = setup();

  await proxy.get(ENV);
  await proxy.get(ENV);
  await proxy.get({ ...ENV, GS1AR_USER: "other" });

  assert.equal(proxy.configs.length, 2);
  assert.equal(proxy.configs[1].user, "other");
});

test("the limit counts the address Cloudflare reports, per address", async () => {
  const proxy = setup();
  const env = { ...ENV, PROXY_RATE_LIMIT_PER_MINUTE: "1" };

  assert.equal((await proxy.get(env, { "CF-Connecting-IP": "203.0.113.7" })).status, 200);
  assert.equal((await proxy.get(env, { "CF-Connecting-IP": "203.0.113.7" })).status, 429);
  assert.equal((await proxy.get(env, { "CF-Connecting-IP": "198.51.100.1" })).status, 200);
});

test("the app key is required when it is set", async () => {
  const proxy = setup();
  const env = { ...ENV, PROXY_APP_KEY: "app-key" };

  assert.equal((await proxy.get(env)).status, 401);
  assert.equal((await proxy.get(env, { "X-SenseScan-Key": "app-key" })).status, 200);
});

test("a missing or wrong setting is a 500 with no body, and names nothing", async () => {
  const proxy = setup();

  for (const env of [{ ...ENV, GS1AR_PASSWORD: "" }, { ...ENV, GS1AR_BASE_URL: "ftp://very-secret" }]) {
    const response = await proxy.get(env);
    assert.equal(response.status, 500);
    assert.equal(await response.text(), "");
  }
  assert.deepEqual(proxy.asked, []);
});

test("the Workers settings point at the worker, keep the login out and name no secret", () => {
  const settings = readFileSync(new URL("../wrangler.toml", import.meta.url), "utf8");

  assert.match(settings, /^main = "src\/worker\.ts"$/m);
  assert.match(settings, /^name = "sensescan-proxy"$/m);
  assert.doesNotMatch(settings, /GS1AR_USER|GS1AR_PASSWORD|PROXY_APP_KEY/);
});
