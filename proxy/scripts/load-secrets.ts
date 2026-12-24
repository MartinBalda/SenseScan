/**
 * Sends the proxy's four secrets to Cloudflare from the git-ignored `local.properties` at the
 * repository root, so nobody has to type them: `npm run load-secrets`. Each value goes to
 * `wrangler secret put` on its standard input; no value is printed, written or passed as an
 * argument. Only the secret's name and whether it was sent are shown.
 *
 * Values are read as plain `key=value` lines; Java properties escapes are not decoded.
 */
import { readFileSync } from "node:fs";
import { spawn } from "node:child_process";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";

// The app key goes first: each `secret put` redeploys the worker, and one with the GS1 login but
// no key yet would answer anyone.
const ENTRIES: Array<[property: string, secret: string]> = [
  ["gs1ar.proxyKey", "PROXY_APP_KEY"],
  ["gs1ar.baseUrl", "GS1AR_BASE_URL"],
  ["gs1ar.user", "GS1AR_USER"],
  ["gs1ar.password", "GS1AR_PASSWORD"],
];

/** The secrets in [text], in order; a missing entry stops, naming the entry and never a value. */
export function secretsFrom(text: string): Array<[string, string]> {
  const values = new Map<string, string>();
  for (const line of text.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (trimmed === "" || trimmed.startsWith("#") || trimmed.startsWith("!")) continue;
    const separator = trimmed.indexOf("=");
    if (separator < 0) continue;
    values.set(trimmed.slice(0, separator).trim(), trimmed.slice(separator + 1).trim());
  }
  return ENTRIES.map(([property, secret]) => {
    const value = values.get(property);
    if (value === undefined || value === "") throw new Error(`Missing ${property} in local.properties.`);
    return [secret, value];
  });
}

function put(name: string, value: string): Promise<boolean> {
  return new Promise((settle) => {
    let settled = false;
    const done = (sent: boolean) => {
      if (!settled) {
        settled = true;
        settle(sent);
      }
    };
    // The command line holds only fixed text and the secret's name; the value goes on stdin.
    // Wrangler's own errors (not logged in, no account chosen) are shown; they never hold the value.
    const child = spawn(`npx --yes wrangler@4 secret put ${name}`, { shell: true, stdio: ["pipe", "ignore", "inherit"] });
    child.on("error", () => done(false));
    child.on("close", (code) => done(code === 0));
    // Wrangler may exit before it reads the value; that is a failed secret, not a crash.
    child.stdin.on("error", () => done(false));
    child.stdin.end(value);
  });
}

// Run when started as a script (`npm run load-secrets`), not when a test imports it.
if (process.argv[1] !== undefined && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const secrets = secretsFrom(readFileSync(new URL("../../local.properties", import.meta.url), "utf8"));
  let failed = 0;
  for (const [name, value] of secrets) {
    const sent = await put(name, value);
    if (!sent) failed += 1;
    process.stdout.write(`${name}: ${sent ? "enviado" : "no se pudo enviar"}\n`);
  }
  process.exitCode = failed === 0 ? 0 : 1;
}
