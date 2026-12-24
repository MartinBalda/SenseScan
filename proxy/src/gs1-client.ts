/**
 * The GS1 Argentina product API (`POST /v2/api/Producto/ConsultaGTIN`), with the rules of the
 * Android client it replaces (`ui-android/.../lookup/Gs1ArgentinaApi.kt`):
 *
 * - **Token:** `POST /token` with the login as a form (`grant_type=password`), kept in memory until
 *   a minute before its `expires_in`, one day at most; it is never written anywhere. A lookup answered 401 gets one
 *   new token and one retry.
 * - **Throttle:** the manual asks for 300 to 500 ms between requests, so each request, the token one
 *   included, waits until [MIN_GAP_MILLIS] have passed since the previous one ended. Lookups are
 *   queued, so concurrent clients keep the gap too.
 * - **Time limit:** each GS1 request, its body included, gets [GS1_TIMEOUT_MILLIS], under the
 *   apps' own 5 seconds, so a GS1 that never answers gives a 502 and the queue moves on. Redirects
 *   are not followed (`redirect: "manual"`, since Cloudflare Workers refuse `"error"`): one is a
 *   502, so the login is never sent anywhere else.
 * - **Budget:** a whole lookup, its wait in the queue, a new token and a retry included, has
 *   [LOOKUP_BUDGET_MILLIS] from the moment it is asked, also under the apps' 5 seconds. A lookup
 *   with less than [MIN_REQUEST_MILLIS] left before its next request is shed as a 503 without
 *   asking GS1, so a burst of lookups cannot make every app wait, GS1 is not asked for answers
 *   nobody is waiting for, and an operator can tell overload (503) from GS1 trouble (502).
 * - **Answers:** GS1's status and JSON body are returned unchanged, so the apps read them with the
 *   core's `parseGs1Response`. A server error keeps its status and loses its body. A login GS1
 *   refuses or that cannot be read, a second 401, or GS1 out of reach is a 502 with no body.
 *
 * Nothing here logs the number, the URL, the token, the login or any body.
 */

export const MIN_GAP_MILLIS = 300;
export const GS1_TIMEOUT_MILLIS = 4_000;
export const LOOKUP_BUDGET_MILLIS = 4_500;
export const MIN_REQUEST_MILLIS = 100;
export const MAX_TOKEN_LIFETIME_SECONDS = 86_400;
const EXPIRY_MARGIN_SECONDS = 60;
const HTTP_UNAUTHORIZED = 401;
const HTTP_BAD_GATEWAY = 502;
const HTTP_SERVICE_UNAVAILABLE = 503;

export interface Gs1Login {
  baseUrl: string;
  user: string;
  password: string;
}

export interface Gs1Answer {
  status: number;
  body: string;
}

export interface Gs1Runtime {
  fetch: typeof fetch;
  now: () => number;
  sleep: (millis: number) => Promise<void>;
  timeoutMillis: number;
  timeoutSignal: (millis: number) => AbortSignal;
}

const UNAVAILABLE: Gs1Answer = { status: HTTP_BAD_GATEWAY, body: "" };
const SHED: Gs1Answer = { status: HTTP_SERVICE_UNAVAILABLE, body: "" };

const realRuntime: Gs1Runtime = {
  fetch: (input, init) => fetch(input, init),
  now: () => Date.now(),
  sleep: (millis) => new Promise((resolve) => setTimeout(resolve, millis)),
  timeoutMillis: GS1_TIMEOUT_MILLIS,
  timeoutSignal: (millis) => AbortSignal.timeout(millis),
};

class LoginRefused extends Error {}
class BudgetSpent extends Error {}
class Redirected extends Error {}

/** A redirect handed back by `redirect: "manual"`: a 3xx, or the opaque answer some hosts give for one. */
function isRedirect(response: Response): boolean {
  return (response.status >= 300 && response.status < 400) || response.type === "opaqueredirect";
}

export class Gs1Client {
  readonly #login: Gs1Login;
  readonly #runtime: Gs1Runtime;
  #token: string | null = null;
  #tokenValidUntil = 0;
  #lastRequestEnded: number | null = null;
  #queue: Promise<unknown> = Promise.resolve();

  constructor(login: Gs1Login, runtime: Gs1Runtime = realRuntime) {
    this.#login = { ...login, baseUrl: login.baseUrl.replace(/\/+$/, "") };
    this.#runtime = runtime;
  }

  /** GS1's answer for [digits]; never throws. */
  lookup(digits: string): Promise<Gs1Answer> {
    const deadline = this.#runtime.now() + LOOKUP_BUDGET_MILLIS;
    const answer = this.#queue.then(() => this.#lookupNow(digits, deadline));
    this.#queue = answer.catch(() => undefined);
    return answer;
  }

  toString(): string {
    return "Gs1Client(redacted)";
  }

  async #lookupNow(digits: string, deadline: number): Promise<Gs1Answer> {
    try {
      const first = await this.#send(digits, await this.#authorize(deadline), deadline);
      if (first.status !== HTTP_UNAUTHORIZED) return first;

      this.#token = null;
      const second = await this.#send(digits, await this.#authorize(deadline), deadline);
      return second.status === HTTP_UNAUTHORIZED ? UNAVAILABLE : second;
    } catch (error) {
      return error instanceof BudgetSpent ? SHED : UNAVAILABLE;
    }
  }

  async #send(digits: string, bearer: string, deadline: number): Promise<Gs1Answer> {
    return this.#throttled(async (signal) => {
      const response = await this.#runtime.fetch(`${this.#login.baseUrl}/v2/api/Producto/ConsultaGTIN?GTIN=${digits}`, {
        method: "POST",
        headers: { Authorization: `Bearer ${bearer}`, Accept: "application/json" },
        body: "",
        redirect: "manual",
        signal,
      });
      if (isRedirect(response)) {
        await response.body?.cancel();
        throw new Redirected();
      }
      if (response.status >= 500) {
        await response.body?.cancel();
        return { status: response.status, body: "" };
      }
      return { status: response.status, body: await response.text() };
    }, deadline);
  }

  async #authorize(deadline: number): Promise<string> {
    if (this.#token !== null && this.#runtime.now() < this.#tokenValidUntil) return this.#token;
    this.#token = null;

    const form = new URLSearchParams({
      username: this.#login.user,
      password: this.#login.password,
      grant_type: "password",
    });
    const text = await this.#throttled(async (signal) => {
      const response = await this.#runtime.fetch(`${this.#login.baseUrl}/token`, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
        body: form.toString().replaceAll("+", "%20"),
        redirect: "manual",
        signal,
      });
      if (!response.ok || isRedirect(response)) {
        await response.body?.cancel();
        throw new LoginRefused();
      }
      return response.text();
    }, deadline);

    let parsed: { access_token?: unknown; expires_in?: unknown };
    try {
      parsed = JSON.parse(text);
    } catch {
      throw new LoginRefused();
    }
    const access = typeof parsed?.access_token === "string" ? parsed.access_token : "";
    const lifetime = lifetimeSeconds(parsed?.expires_in);
    if (access.trim() === "" || lifetime <= 0) throw new LoginRefused();

    this.#token = access;
    const kept = Math.min(lifetime, MAX_TOKEN_LIFETIME_SECONDS) - EXPIRY_MARGIN_SECONDS;
    this.#tokenValidUntil = this.#runtime.now() + Math.max(0, kept) * 1000;
    return access;
  }

  /**
   * Runs one request, body read included, after the minimum gap since the previous one ended, with
   * a signal for the shorter of the time limit and what is left of the lookup's budget; the gap
   * restarts when it ends. Less than [MIN_REQUEST_MILLIS] left sends nothing.
   */
  async #throttled<T>(request: (signal: AbortSignal) => Promise<T>, deadline: number): Promise<T> {
    if (this.#lastRequestEnded !== null) {
      const wait = MIN_GAP_MILLIS - (this.#runtime.now() - this.#lastRequestEnded);
      if (wait > 0) await this.#runtime.sleep(wait);
    }
    const left = deadline - this.#runtime.now();
    if (left < MIN_REQUEST_MILLIS) throw new BudgetSpent();
    try {
      return await request(this.#runtime.timeoutSignal(Math.min(this.#runtime.timeoutMillis, left)));
    } finally {
      this.#lastRequestEnded = this.#runtime.now();
    }
  }
}

/** A token lifetime in seconds, as a JSON number or as text holding a whole number; 0 when neither. */
function lifetimeSeconds(value: unknown): number {
  if (typeof value === "number") return value;
  if (typeof value === "string" && /^\d+$/.test(value)) return Number(value);
  return 0;
}
