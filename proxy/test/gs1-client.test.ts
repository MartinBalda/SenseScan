import { test } from "node:test";
import assert from "node:assert/strict";
import {
  Gs1Client,
  GS1_TIMEOUT_MILLIS,
  LOOKUP_BUDGET_MILLIS,
  MAX_TOKEN_LIFETIME_SECONDS,
  MIN_GAP_MILLIS,
  MIN_REQUEST_MILLIS,
} from "../src/gs1-client.ts";

const CONFIG = { baseUrl: "https://gs1.example/", user: "user", password: "p&ss word" };
const PRODUCT = '{"Descripcion":"GALLETITAS"}';

interface Call {
  url: string;
  init: RequestInit;
  at: number;
}

/** An answer GS1 never sends: the request only ends when its signal aborts it. */
const HANG = Symbol("hang");

/** An answer whose headers arrive but whose body never ends, until its signal aborts it. */
const HANG_BODY = Symbol("hang-body");

/** An answer GS1 sends after [millis] of the fake clock. */
class Slow {
  readonly response: Response;
  readonly millis: number;

  constructor(response: Response, millis: number) {
    this.response = response;
    this.millis = millis;
  }
}

/** A fake GS1 server: answers are taken in order; time only moves through `sleep`. */
function fakeGs1(answers: Array<Response | Error | Slow | typeof HANG | typeof HANG_BODY>, timeoutMillis = 1_000) {
  let clock = 1_000_000;
  const calls: Call[] = [];
  const sleeps: number[] = [];
  const limits: number[] = [];
  const fetchFn = async (url: string | URL | Request, init: RequestInit = {}) => {
    calls.push({ url: String(url), init, at: clock });
    const next = answers.shift();
    if (next === undefined) throw new Error("unexpected request");
    if (next instanceof Error) throw next;
    if (next === HANG) {
      return new Promise<Response>((_, reject) => {
        init.signal?.addEventListener("abort", () => reject(init.signal?.reason));
      });
    }
    if (next === HANG_BODY) {
      const body = new ReadableStream({
        start(controller) {
          init.signal?.addEventListener("abort", () => controller.error(init.signal?.reason));
        },
      });
      return new Response(body, { status: 200 });
    }
    if (next instanceof Slow) {
      clock += next.millis;
      return next.response;
    }
    return next;
  };
  return {
    calls,
    sleeps,
    limits,
    advance: (millis: number) => {
      clock += millis;
    },
    client: new Gs1Client(CONFIG, {
      fetch: fetchFn as typeof fetch,
      now: () => clock,
      sleep: async (millis: number) => {
        sleeps.push(millis);
        clock += millis;
      },
      timeoutMillis,
      timeoutSignal: (millis: number) => {
        limits.push(millis);
        return AbortSignal.timeout(millis);
      },
    }),
  };
}

const token = (value = "tok", expiresIn = 3600) =>
  new Response(JSON.stringify({ access_token: value, expires_in: expiresIn }), { status: 200 });

test("signs in with the form, then returns GS1's status and body unchanged", async () => {
  const gs1 = fakeGs1([token("abc"), new Response(PRODUCT, { status: 200 })]);

  const answer = await gs1.client.lookup("7790040719804");

  assert.deepEqual(answer, { status: 200, body: PRODUCT });
  assert.equal(gs1.calls[0].url, "https://gs1.example/token");
  assert.equal(gs1.calls[0].init.method, "POST");
  assert.equal(gs1.calls[0].init.body, "username=user&password=p%26ss%20word&grant_type=password");
  assert.equal(gs1.calls[1].url, "https://gs1.example/v2/api/Producto/ConsultaGTIN?GTIN=7790040719804");
  assert.equal(gs1.calls[1].init.method, "POST");
  assert.equal((gs1.calls[1].init.headers as Record<string, string>).Authorization, "Bearer abc");
});

test("passes a GS1 Message answer through as it came", async () => {
  const message = '{"Message":"El GTIN14 no existe."}';
  const gs1 = fakeGs1([token(), new Response(message, { status: 200 })]);

  assert.deepEqual(await gs1.client.lookup("7791111111111"), { status: 200, body: message });
});

test("keeps the token until a minute before it expires", async () => {
  const gs1 = fakeGs1([
    token("first", 120),
    new Response(PRODUCT),
    new Response(PRODUCT),
    token("second", 120),
    new Response(PRODUCT),
  ]);

  await gs1.client.lookup("7790040719804");
  gs1.advance(59_000);
  await gs1.client.lookup("7790040719804");
  gs1.advance(1_000);
  await gs1.client.lookup("7790040719804");

  const urls = gs1.calls.map((call) => new URL(call.url).pathname);
  assert.deepEqual(urls, ["/token", "/v2/api/Producto/ConsultaGTIN", "/v2/api/Producto/ConsultaGTIN", "/token", "/v2/api/Producto/ConsultaGTIN"]);
  assert.equal((gs1.calls[4].init.headers as Record<string, string>).Authorization, "Bearer second");
});

test("a 401 gets one new token and one retry", async () => {
  const gs1 = fakeGs1([token("old"), new Response("", { status: 401 }), token("new"), new Response(PRODUCT)]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 200, body: PRODUCT });
  assert.equal((gs1.calls[3].init.headers as Record<string, string>).Authorization, "Bearer new");
});

test("a second 401 is a 502 with no body", async () => {
  const gs1 = fakeGs1([token(), new Response("", { status: 401 }), token(), new Response("denied", { status: 401 })]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
  assert.equal(gs1.calls.length, 4);
});

test("a refused or unreadable login is a 502 with no body, and no lookup is sent", async () => {
  for (const refusal of [
    new Response('{"error":"invalid_grant"}', { status: 400 }),
    new Response("not json", { status: 200 }),
    new Response('{"access_token":"","expires_in":3600}', { status: 200 }),
    new Response('{"access_token":"tok","expires_in":0}', { status: 200 }),
  ]) {
    const gs1 = fakeGs1([refusal]);
    assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
    assert.equal(gs1.calls.length, 1);
  }
});

test("GS1 out of reach is a 502 with no body", async () => {
  const gs1 = fakeGs1([new Error("connect ECONNREFUSED")]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
});

test("a GS1 server error keeps its status and loses its body", async () => {
  const gs1 = fakeGs1([token(), new Response("<html>stack trace</html>", { status: 500 })]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 500, body: "" });
});

test("waits the minimum gap between requests, also for concurrent lookups", async () => {
  const gs1 = fakeGs1([token(), new Response(PRODUCT), new Response(PRODUCT), new Response(PRODUCT)]);

  await Promise.all([
    gs1.client.lookup("7790040719804"),
    gs1.client.lookup("7790040719804"),
    gs1.client.lookup("7790040719804"),
  ]);

  const gaps = gs1.calls.slice(1).map((call, index) => call.at - gs1.calls[index].at);
  assert.deepEqual(gaps, [MIN_GAP_MILLIS, MIN_GAP_MILLIS, MIN_GAP_MILLIS]);
  assert.equal(MIN_GAP_MILLIS, 300);
});

test("does not wait when the gap has already passed", async () => {
  const gs1 = fakeGs1([token(), new Response(PRODUCT), new Response(PRODUCT)]);

  await gs1.client.lookup("7790040719804");
  gs1.advance(1_000);
  await gs1.client.lookup("7790040719804");

  assert.deepEqual(gs1.sleeps, [MIN_GAP_MILLIS]);
});

test("its text form shows no credential", () => {
  const gs1 = fakeGs1([]);

  assert.equal(String(gs1.client), "Gs1Client(redacted)");
  assert.doesNotMatch(JSON.stringify(gs1.client), /p&ss word|user|gs1\.example/);
});

test("a GS1 request that never answers is a 502, and the next lookup still runs", async () => {
  const gs1 = fakeGs1([token(), HANG, new Response(PRODUCT)], 50);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 200, body: PRODUCT });
});

test("a login that never answers is a 502", async () => {
  const gs1 = fakeGs1([HANG], 50);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
});

test("every GS1 request has a time limit under the app's own 5 seconds, and follows no redirect", async () => {
  const gs1 = fakeGs1([token(), new Response(PRODUCT)]);

  await gs1.client.lookup("7790040719804");

  assert.ok(GS1_TIMEOUT_MILLIS > 0 && GS1_TIMEOUT_MILLIS < 5_000);
  for (const call of gs1.calls) {
    assert.ok(call.init.signal instanceof AbortSignal);
    // Cloudflare Workers refuse "error"; "manual" hands the redirect back, and the client refuses it.
    assert.equal(call.init.redirect, "manual");
  }
});

test("a product body that never ends is a 502, and the next lookup still runs", async () => {
  const gs1 = fakeGs1([token(), HANG_BODY, new Response(PRODUCT)], 50);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 200, body: PRODUCT });
});

test("a login body that never ends is a 502", async () => {
  const gs1 = fakeGs1([HANG_BODY], 50);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 502, body: "" });
});

test("a lookup that waited in the queue past its budget is a 503, and GS1 is not asked", async () => {
  const gs1 = fakeGs1([token(), new Slow(new Response(PRODUCT), LOOKUP_BUDGET_MILLIS)]);

  const [first, second] = await Promise.all([gs1.client.lookup("7790040719804"), gs1.client.lookup("7790040719804")]);

  assert.deepEqual(first, { status: 200, body: PRODUCT });
  assert.deepEqual(second, { status: 503, body: "" });
  assert.equal(gs1.calls.length, 2);
});

test("the budget covers the whole lookup: no retry starts once it is spent", async () => {
  const gs1 = fakeGs1([token(), new Slow(new Response("", { status: 401 }), LOOKUP_BUDGET_MILLIS - 100)]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 503, body: "" });
  assert.equal(gs1.calls.length, 2);
});

test("the lookup budget is under the apps' own 5 seconds", () => {
  assert.ok(LOOKUP_BUDGET_MILLIS > GS1_TIMEOUT_MILLIS && LOOKUP_BUDGET_MILLIS < 5_000);
});

test("a token lifetime sent as a numeric string is read; any other text is a refused login", async () => {
  const numeric = fakeGs1([
    new Response('{"access_token":"tok","expires_in":"3600"}'),
    new Response(PRODUCT),
  ]);
  assert.deepEqual(await numeric.client.lookup("7790040719804"), { status: 200, body: PRODUCT });

  for (const lifetime of ['"soon"', '""', '"-5"', "null"]) {
    const refused = fakeGs1([new Response(`{"access_token":"tok","expires_in":${lifetime}}`)]);
    assert.deepEqual(await refused.client.lookup("7790040719804"), { status: 502, body: "" }, lifetime);
  }
});

test("each request's time limit is the shorter of the limit and what is left of the budget", async () => {
  const gs1 = fakeGs1([token(), new Slow(new Response("", { status: 401 }), 3_000), token(), new Response(PRODUCT)], GS1_TIMEOUT_MILLIS);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 200, body: PRODUCT });
  assert.deepEqual(gs1.limits, [4_000, 4_000, 900, 600]);
});

test("a lookup with less than the minimum request time left is a 503, and GS1 is not asked", async () => {
  const left = MIN_REQUEST_MILLIS - 50;
  const slow = LOOKUP_BUDGET_MILLIS - 2 * MIN_GAP_MILLIS - left;
  const gs1 = fakeGs1([token(), new Slow(new Response("", { status: 401 }), slow)]);

  assert.deepEqual(await gs1.client.lookup("7790040719804"), { status: 503, body: "" });
  assert.equal(gs1.calls.length, 2);
  assert.ok(MIN_REQUEST_MILLIS >= 100 && MIN_REQUEST_MILLIS < LOOKUP_BUDGET_MILLIS);
});

test("a token is kept for one day at most, whatever lifetime GS1 sends", async () => {
  for (const lifetime of ['"999999999999"', "1e309"]) {
    const gs1 = fakeGs1([
      new Response(`{"access_token":"tok","expires_in":${lifetime}}`),
      new Response(PRODUCT),
      token("next"),
      new Response(PRODUCT),
    ]);

    await gs1.client.lookup("7790040719804");
    gs1.advance(MAX_TOKEN_LIFETIME_SECONDS * 1_000);
    await gs1.client.lookup("7790040719804");

    assert.equal(new URL(gs1.calls[2].url).pathname, "/token", lifetime);
    assert.equal(MAX_TOKEN_LIFETIME_SECONDS, 86_400);
  }
});

test("a redirect from GS1, on the login or on the lookup, is a 502 and is not followed", async () => {
  const moved = () => new Response(null, { status: 302, headers: { location: "https://elsewhere.example/" } });

  const atLogin = fakeGs1([moved()]);
  assert.deepEqual(await atLogin.client.lookup("7790040719804"), { status: 502, body: "" });
  assert.equal(atLogin.calls.length, 1);

  const atLookup = fakeGs1([token(), moved()]);
  assert.deepEqual(await atLookup.client.lookup("7790040719804"), { status: 502, body: "" });
  assert.equal(atLookup.calls.length, 2);
});
