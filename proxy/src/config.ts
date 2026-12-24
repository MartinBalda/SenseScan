/**
 * The proxy's configuration, read from the environment of any host: Node's `process.env` or the
 * variables and secrets of a Workers-style host. No host API is used here.
 */

export interface ProxyConfig {
  baseUrl: string;
  user: string;
  password: string;
  appKey: string | undefined;
  ratePerMinute: number;
  port: number;
}

/** Reads the configuration; a missing entry stops the start, naming the entry and never a value. */
export function readConfig(env: Record<string, string | undefined>): ProxyConfig {
  const required = (name: string): string => {
    const value = env[name]?.trim();
    if (value === undefined || value === "") throw new Error(`Missing ${name} in the environment.`);
    return value;
  };
  const wholeNumber = (name: string, fallback: number): number => {
    const value = env[name]?.trim();
    if (value === undefined || value === "") return fallback;
    if (!/^\d+$/.test(value) || Number(value) <= 0) throw new Error(`${name} must be a positive whole number.`);
    return Number(value);
  };
  const appKey = env.PROXY_APP_KEY?.trim();
  return {
    baseUrl: httpUrl("GS1AR_BASE_URL", required("GS1AR_BASE_URL")),
    user: required("GS1AR_USER"),
    password: required("GS1AR_PASSWORD"),
    appKey: appKey === undefined || appKey === "" ? undefined : appKey,
    ratePerMinute: wholeNumber("PROXY_RATE_LIMIT_PER_MINUTE", 30),
    port: port(wholeNumber("PORT", 8787)),
  };
}

/**
 * [value] when it is a plain http or https URL, with no login, query or fragment, which would break
 * every request; otherwise stops the start, naming [name] and never the value.
 */
function httpUrl(name: string, value: string): string {
  let url: URL | null = null;
  try {
    url = new URL(value);
  } catch {
    // Not a URL at all.
  }
  const plain = url !== null && url.username === "" && url.password === "" && url.search === "" && url.hash === "";
  if (!plain || (url?.protocol !== "http:" && url?.protocol !== "https:")) {
    throw new Error(`${name} must be an http or https URL with no login, query or fragment.`);
  }
  return value;
}

function port(value: number): number {
  if (value > 65_535) throw new Error("PORT must be 65535 or less.");
  return value;
}
