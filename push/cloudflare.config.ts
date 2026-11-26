import { bindings, defineConfig } from "cf/config";

import * as entrypoint from "./src/index.ts" with { type: "cf-worker" };

export default defineConfig({
  worker: {
    name: "fairsplit-push",
    entrypoint,
    compatibilityDate: "2026-11-01",
    workersDev: true,
    env: {
      FIREBASE_PROJECT_ID: bindings.text("hamara-khata-315189"),
      // The read-only service account key (JSON). Uploaded by tools/setup-push.sh, never committed.
      SERVICE_ACCOUNT: bindings.secret(),
    },
  },
});
