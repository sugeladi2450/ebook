// Compatibility entry point for callers that still run node scripts/dev.mjs.
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const script = fileURLToPath(new URL("./start-coursework.ps1", import.meta.url));
const result = spawnSync("pwsh", ["-NoProfile", "-File", script, "-Frontend"], { stdio: "inherit" });
if (result.error) throw result.error;
process.exitCode = result.status ?? 1;
