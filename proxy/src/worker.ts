import { readConfig, type ProxyConfig } from "./config.ts";
import { Gs1Client, type Gs1Answer } from "./gs1-client.ts";
import { createHandler, type Handler } from "./handler.ts";
import { FixedWindowLimiter } from "./rate-limit.ts";

/**
 * The Cloudflare Workers host: the variables and secrets of the worker are the configuration, and
 * `CF-Connecting-IP` is the client address. The GS1 client, its token and queue, and the limit
 * live in the worker's memory, made once per configuration; Cloudflare may run several copies,
 * each with its own, so the limits and the 300 ms gap hold per copy, not across them. A setting
 * that is missing or wrong is a 500 with no body, so nothing about it reaches a client. Nothing is
 * logged.
 */

export type Lookup = (digits: string) => Promise<Gs1Answer>;

const gs1Lookup = (config: ProxyConfig): Lookup => {
  const client = new Gs1Client({ baseUrl: config.baseUrl, user: config.user, password: config.password });
  return (digits) => client.lookup(digits);
};

export function createWorker(makeLookup: (config: ProxyConfig) => Lookup = gs1Lookup) {
  let current: { identity: string; handle: Handler } | null = null;

  const handlerFor = (config: ProxyConfig): Handler => {
    const identity = JSON.stringify(config);
    if (current?.identity !== identity) {
      current = {
        identity,
        handle: createHandler({
          lookup: makeLookup(config),
          appKey: config.appKey,
          limiter: new FixedWindowLimiter(config.ratePerMinute, 60_000),
        }),
      };
    }
    return current.handle;
  };

  return {
    async fetch(request: Request, env: Record<string, string | undefined>): Promise<Response> {
      let handle: Handler;
      try {
        handle = handlerFor(readConfig(env));
      } catch {
        return new Response(null, { status: 500, headers: { "cache-control": "no-store" } });
      }
      return handle(request, request.headers.get("cf-connecting-ip") ?? "");
    },
  };
}

export default createWorker();
