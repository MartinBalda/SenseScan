import { Gs1Client } from "./gs1-client.ts";
import { createHandler } from "./handler.ts";
import { FixedWindowLimiter } from "./rate-limit.ts";
import { readConfig, startServer } from "./server.ts";

const config = readConfig(process.env);
const gs1 = new Gs1Client({ baseUrl: config.baseUrl, user: config.user, password: config.password });
const handle = createHandler({
  lookup: (digits) => gs1.lookup(digits),
  appKey: config.appKey,
  limiter: new FixedWindowLimiter(config.ratePerMinute, 60_000),
});
await startServer(handle, config.port);
