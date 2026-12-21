// Imported first, so that it runs before any schema is parsed: without eval probe, as
// the strict CSP of the hosts reports it even though zod catches the error
import { config } from "zod";

config({ jitless: true });
