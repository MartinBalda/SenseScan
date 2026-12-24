# SenseScan proxy

A small server that holds the GS1 Argentina login and answers product lookups for the SenseScan
apps. GS1 Argentina does not accept its credentials inside an app, so the apps ask this server, and
only the server talks to GS1.

## What it answers

One route:

```
GET /v1/gtin/<digits>
```

`<digits>` is a GTIN of 8, 12, 13 or 14 digits.

- GS1's answer comes back unchanged: its HTTP status and its JSON body. The apps read it with the
  core's `parseGs1Response` (`guidance-core/.../result/lookup/Gs1Argentina.kt`), on Android and on
  iOS.
- A GS1 server error keeps its status and loses its body.
- Every answer of the proxy's own has no body:

| Status | When |
|--------|------|
| 400 | The number is not 8, 12, 13 or 14 digits. |
| 401 | `PROXY_APP_KEY` is set and the request's `X-SenseScan-Key` header does not match it. |
| 404 | Any other path. |
| 405 | Any method other than `GET`, including those the web `Request` refuses, such as `TRACE`. |
| 429 | The client address is over its limit for this minute. Once 10,000 addresses are counted in a minute, any further new address shares one quota of the same size until the minute ends. `Retry-After` says when to try again. |
| 502 | GS1 cannot be reached, does not answer within 4 seconds, redirects, refuses the proxy's login, or refuses it twice in a row. The apps ask Open Food Facts at once instead of asking again. |
| 503 | The proxy is overloaded: the lookup's 4.5-second budget, waiting in the queue included, had less than 100 ms left before its next GS1 request, so GS1 was not asked. |

The proxy keeps the GS1 rules of the old Android client: the token stays in memory until a minute
before it expires (one day at most), a 401 gets one new token and one retry, and GS1 requests are at least 300 ms
apart, also when several apps ask at the same time.

Each lookup has 4.5 seconds from the moment it is asked, under the apps' own 5 seconds. A lookup
that has spent them, waiting behind others or on a slow GS1, gets a 503 before its next GS1
request, so a burst of lookups cannot make every app wait, and GS1 is not asked for answers nobody
is still waiting for.

## Privacy

The proxy writes nothing about a request to any log or store: not the number, not the address, not
the token, not the login, not a body. Client addresses are counted in memory for the current
minute only, and dropped when it ends. A test fails if a source file writes to the console.

## Configuration

Everything comes from the environment. Never commit these values: `.env`, `.env.*` and `.dev.vars`
are ignored by git.

| Variable | Required | Meaning |
|----------|----------|---------|
| `GS1AR_BASE_URL` | yes | GS1 Argentina's API address, an `http` or `https` URL with no login, query or fragment: the test environment or production. |
| `GS1AR_USER` | yes | The API user GS1 gave you. |
| `GS1AR_PASSWORD` | yes | Its password. |
| `PROXY_APP_KEY` | no | When set, apps must send it in `X-SenseScan-Key`. It stops casual use only: anyone can read it from an app. |
| `PROXY_RATE_LIMIT_PER_MINUTE` | no | Lookups per client address per minute. Default 30. |
| `PORT` | no | Port to listen on, up to 65535. Default 8787. |

A missing required variable stops the start with its name, never its value.

## Run and test

Node 24 or later runs the TypeScript directly. There are no dependencies to install.

```bash
cd proxy
npm test
npm start
```

## Pointing the apps at it

Android, debug builds only for now: add the proxy's address, and its app key if you set one, to the
git-ignored `local.properties` at the repository root.

```properties
gs1ar.proxyUrl=https://your-proxy.example.org
gs1ar.proxyKey=the-same-value-as-PROXY_APP_KEY
```

When `gs1ar.proxyUrl` is set, the app asks the proxy and the `gs1ar.baseUrl`, `gs1ar.user` and
`gs1ar.password` entries are not used. The address must be `https` with a host: any other value
counts as not set, so a debug build without a usable proxy address still asks GS1 directly with
those three entries. A release build asks
neither until GS1 Argentina approves production.

## Using it in your own app

If you build on SenseScan, run your own proxy: ask GS1 Argentina for your own API credentials,
deploy this folder with them in the host's environment, and set your proxy's address in your app.
Do not point your app at someone else's proxy: it would spend their credentials and their limit.

## Hosting

The request handler (`src/handler.ts`) uses only web-standard `Request` and `Response`, so it runs
on two hosts:

- **Node** (`src/main.ts`, `npm start`): behind Node's HTTP server, which fits a virtual machine
  with a fixed IP address.
- **Cloudflare Workers** (`src/worker.ts`, `wrangler.toml`): the worker's variables and secrets
  are the configuration, and `CF-Connecting-IP` is the client address. Workers have no fixed
  outgoing IP address, so this host fits GS1 Argentina's test environment, and production only if
  GS1 does not require a fixed IP.

On Workers, the GS1 token, the 300 ms gap and the limits live in each copy of the worker that
Cloudflare runs, not across copies.

### Deploying on Cloudflare Workers

Once, from `proxy/`:

```bash
npx --yes wrangler@4 login
npm run deploy
npm run load-secrets
```

`load-secrets` reads `gs1ar.proxyKey`, `gs1ar.baseUrl`, `gs1ar.user` and `gs1ar.password` from the
git-ignored `local.properties` at the repository root and sends each to Cloudflare as a secret, on
the command's standard input: no value is printed or passed as an argument. The app key goes
first, because each secret redeploys the worker. `wrangler.toml` turns Cloudflare's request logs
off. To set one by hand
instead, `npm run secret -- <NAME>` asks for its value. After every change:

```bash
npm run deploy
```

The command prints the proxy's address, `https://sensescan-proxy.<your-subdomain>.workers.dev`.

When the proxy sits behind a reverse proxy or a load balancer, every request arrives from the same
address, so the limit applies to all apps together. Forwarded-address headers are not trusted yet.
