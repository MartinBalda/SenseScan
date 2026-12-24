/**
 * The Node host: an HTTP server that hands each request to the web-standard handler. Used on a VM
 * (a fixed IP, if GS1 asks for one); the Workers host is `worker.ts`.
 */
import { createServer, type IncomingMessage, type Server } from "node:http";
import type { Handler } from "./handler.ts";

export { readConfig, type ProxyConfig } from "./config.ts";

/** Starts listening on [port] (0 picks a free one) and resolves once it does. */
export function startServer(handle: Handler, port: number): Promise<Server> {
  const server = createServer(async (incoming, outgoing) => {
    let response: Response;
    try {
      const request = toRequest(incoming);
      response =
        request === null
          ? new Response(null, { status: 405, headers: { allow: "GET", "cache-control": "no-store" } })
          : await handle(request, incoming.socket.remoteAddress ?? "");
    } catch {
      response = new Response(null, { status: 500 });
    }
    outgoing.writeHead(response.status, Object.fromEntries(response.headers));
    outgoing.end(Buffer.from(await response.arrayBuffer()));
  });
  return new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, () => resolve(server));
  });
}

/**
 * Only the method, the path and the headers matter to the handler; a body is never read. Null for a
 * method the web `Request` refuses (TRACE, TRACK, CONNECT), which the server answers with 405.
 */
function toRequest(incoming: IncomingMessage): Request | null {
  const headers = new Headers();
  for (const [name, value] of Object.entries(incoming.headers)) {
    if (typeof value === "string") headers.set(name, value);
    else if (Array.isArray(value)) headers.set(name, value.join(", "));
  }
  try {
    return new Request(new URL(incoming.url ?? "/", "http://proxy.invalid"), { method: incoming.method, headers });
  } catch {
    return null;
  }
}
