import { test } from "node:test";
import assert from "node:assert/strict";
import { createHandler } from "../src/handler.ts";
import { FixedWindowLimiter } from "../src/rate-limit.ts";

const PRODUCT = '{"Descripcion":"GALLETITAS"}';
const ADDRESS = "203.0.113.7";

function setup(options: { appKey?: string; limit?: number; lookup?: (digits: string) => Promise<{ status: number; body: string }> } = {}) {
  let clock = 0;
  const asked: string[] = [];
  const handle = createHandler({
    lookup: options.lookup ?? (async (digits) => {
      asked.push(digits);
      return { status: 200, body: PRODUCT };
    }),
    appKey: options.appKey,
    limiter: new FixedWindowLimiter(options.limit ?? 30, 60_000, () => clock),
  });
  return {
    asked,
    advance: (millis: number) => {
      clock += millis;
    },
    get: (path: string, headers: Record<string, string> = {}, address = ADDRESS) =>
      handle(new Request(`https://proxy.example${path}`, { headers }), address),
    handle,
  };
}

test("a lookup returns GS1's status and body unchanged, as JSON", async () => {
  const proxy = setup();

  const response = await proxy.get("/v1/gtin/7790040719804");

  assert.equal(response.status, 200);
  assert.equal(await response.text(), PRODUCT);
  assert.equal(response.headers.get("content-type"), "application/json; charset=utf-8");
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(proxy.asked, ["7790040719804"]);
});

test("accepts 8, 12, 13 and 14 digits", async () => {
  const proxy = setup();

  for (const digits of ["77900407", "779004071980", "7790040719804", "17790040719801"]) {
    assert.equal((await proxy.get(`/v1/gtin/${digits}`)).status, 200);
  }
  assert.equal(proxy.asked.length, 4);
});

test("a malformed number is a 400 with no body, and GS1 is not asked", async () => {
  const proxy = setup();

  for (const digits of ["7790040", "779004071980412", "77900407198O4", "7790040719804%20", ""]) {
    const response = await proxy.get(`/v1/gtin/${digits}`);
    assert.equal(response.status, 400, digits);
    assert.equal(await response.text(), "");
  }
  assert.deepEqual(proxy.asked, []);
});

test("another path is a 404 and another method a 405, with no body", async () => {
  const proxy = setup();

  const missing = await proxy.get("/v2/gtin/7790040719804");
  assert.equal(missing.status, 404);
  assert.equal(await missing.text(), "");

  const posted = await proxy.handle(new Request("https://proxy.example/v1/gtin/7790040719804", { method: "POST" }), ADDRESS);
  assert.equal(posted.status, 405);
  assert.equal(posted.headers.get("allow"), "GET");
  assert.equal(await posted.text(), "");
  assert.deepEqual(proxy.asked, []);
});

test("with an app key set, a request without the same key is a 401", async () => {
  const proxy = setup({ appKey: "secret-key" });

  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 401);
  assert.equal((await proxy.get("/v1/gtin/7790040719804", { "X-SenseScan-Key": "wrong" })).status, 401);
  assert.deepEqual(proxy.asked, []);

  assert.equal((await proxy.get("/v1/gtin/7790040719804", { "X-SenseScan-Key": "secret-key" })).status, 200);
});

test("without an app key set, no key is needed", async () => {
  const proxy = setup();

  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 200);
});

test("over the limit an address gets a 429 until the next window; other addresses do not", async () => {
  const proxy = setup({ limit: 2 });

  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 200);
  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 200);
  const limited = await proxy.get("/v1/gtin/7790040719804");
  assert.equal(limited.status, 429);
  assert.equal(limited.headers.get("retry-after"), "60");
  assert.equal(await limited.text(), "");
  assert.equal((await proxy.get("/v1/gtin/7790040719804", {}, "198.51.100.1")).status, 200);

  proxy.advance(60_000);
  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 200);
  assert.equal(proxy.asked.length, 4);
});

test("a malformed number still counts against the limit", async () => {
  const proxy = setup({ limit: 1 });

  assert.equal((await proxy.get("/v1/gtin/abc")).status, 400);
  assert.equal((await proxy.get("/v1/gtin/7790040719804")).status, 429);
});

test("a failing lookup is a 502 with no body", async () => {
  const proxy = setup({
    lookup: async () => {
      throw new Error("boom");
    },
  });

  const response = await proxy.get("/v1/gtin/7790040719804");
  assert.equal(response.status, 502);
  assert.equal(await response.text(), "");
});

test("an answer with no body carries no content type", async () => {
  const proxy = setup({ lookup: async () => ({ status: 502, body: "" }) });

  const response = await proxy.get("/v1/gtin/7790040719804");
  assert.equal(response.status, 502);
  assert.equal(response.headers.get("content-type"), null);
});

test("past the tracked addresses, new ones share one quota instead of being locked out", () => {
  let clock = 0;
  const limiter = new FixedWindowLimiter(2, 60_000, () => clock, 2);

  assert.equal(limiter.allow("a"), true);
  assert.equal(limiter.allow("b"), true);
  assert.equal(limiter.allow("c"), true);
  assert.equal(limiter.allow("d"), true);
  assert.equal(limiter.allow("c"), false);
  assert.equal(limiter.allow("e"), false);
  assert.equal(limiter.allow("a"), true);
  assert.equal(limiter.allow("a"), false);

  clock += 60_000;
  assert.equal(limiter.allow("c"), true);
  assert.equal(limiter.allow("c"), true);
  assert.equal(limiter.allow("c"), false);
});

test("a shed lookup's 503 goes back with no body", async () => {
  const proxy = setup({ lookup: async () => ({ status: 503, body: "" }) });

  const response = await proxy.get("/v1/gtin/7790040719804");
  assert.equal(response.status, 503);
  assert.equal(await response.text(), "");
});
