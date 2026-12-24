import type { Gs1Answer } from "./gs1-client.ts";
import type { FixedWindowLimiter } from "./rate-limit.ts";

/**
 * The proxy's one route, `GET /v1/gtin/<digits>`, on web-standard `Request` and `Response` only,
 * so the same handler runs behind Node's HTTP server or a Workers-style host.
 *
 * Order: method and path, then the app key (when one is set), then the limit (every keyed request
 * counts, a malformed one too), then the number. GS1's answer goes back unchanged as JSON; every
 * answer of the proxy's own carries no body. Nothing is logged.
 */

export interface HandlerOptions {
  lookup: (digits: string) => Promise<Gs1Answer>;
  /** When set, requests must carry the same `X-SenseScan-Key`. */
  appKey?: string;
  limiter: FixedWindowLimiter;
}

export type Handler = (request: Request, clientAddress: string) => Promise<Response>;

const ROUTE = /^\/v1\/gtin\/([^/]*)$/;
const GTIN = /^(\d{8}|\d{12}|\d{13}|\d{14})$/;

export function createHandler(options: HandlerOptions): Handler {
  return async (request, clientAddress) => {
    const route = ROUTE.exec(new URL(request.url).pathname);
    if (route === null) return empty(404);
    if (request.method !== "GET") return empty(405, { allow: "GET" });

    if (options.appKey !== undefined && !sameKey(request.headers.get("x-sensescan-key"), options.appKey)) {
      return empty(401);
    }
    if (!options.limiter.allow(clientAddress)) {
      return empty(429, { "retry-after": String(options.limiter.secondsToReset()) });
    }

    const digits = route[1];
    if (!GTIN.test(digits)) return empty(400);

    let answer: Gs1Answer;
    try {
      answer = await options.lookup(digits);
    } catch {
      return empty(502);
    }
    if (answer.body === "") return empty(answer.status);
    return new Response(answer.body, {
      status: answer.status,
      headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
    });
  };
}

function empty(status: number, headers: Record<string, string> = {}): Response {
  return new Response(null, { status, headers: { "cache-control": "no-store", ...headers } });
}

/** Compares in time that does not depend on where the keys differ. */
function sameKey(given: string | null, expected: string): boolean {
  if (given === null) return false;
  const encoder = new TextEncoder();
  const a = encoder.encode(given);
  const b = encoder.encode(expected);
  let difference = a.length ^ b.length;
  for (let index = 0; index < b.length; index++) {
    difference |= (a[index] ?? 0) ^ b[index];
  }
  return difference === 0;
}
