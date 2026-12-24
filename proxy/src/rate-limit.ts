export const MAX_CLIENTS_PER_WINDOW = 10_000;

/**
 * A fixed-window limit per client: at most `limit` requests in each window. All counts are dropped
 * when a window ends, so memory holds only the addresses seen in the current window, and no
 * address outlives it. At most `maxClients` addresses are tracked in a window, so rotating
 * addresses cannot grow memory without bound; new addresses past that share one quota of `limit`
 * until the window ends, so filling the table cannot lock every new client out.
 */
export class FixedWindowLimiter {
  readonly #limit: number;
  readonly #windowMillis: number;
  readonly #now: () => number;
  readonly #maxClients: number;
  #windowStart: number;
  #counts = new Map<string, number>();
  #overflow = 0;

  constructor(limit: number, windowMillis: number, now: () => number = () => Date.now(), maxClients = MAX_CLIENTS_PER_WINDOW) {
    this.#limit = limit;
    this.#maxClients = maxClients;
    this.#windowMillis = windowMillis;
    this.#now = now;
    this.#windowStart = now();
  }

  /** Counts one request from [client]; false when it is over the limit. */
  allow(client: string): boolean {
    const now = this.#now();
    if (now - this.#windowStart >= this.#windowMillis) {
      this.#windowStart = now;
      this.#counts = new Map();
      this.#overflow = 0;
    }
    const seen = this.#counts.get(client);
    if (seen === undefined && this.#counts.size >= this.#maxClients) {
      this.#overflow += 1;
      return this.#overflow <= this.#limit;
    }
    const count = (seen ?? 0) + 1;
    this.#counts.set(client, count);
    return count <= this.#limit;
  }

  /** Whole seconds until the current window ends, at least one. */
  secondsToReset(): number {
    const left = this.#windowMillis - (this.#now() - this.#windowStart);
    return Math.max(1, Math.ceil(left / 1000));
  }
}
