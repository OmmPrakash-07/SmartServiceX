import process from "node:process";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { defineConfig, devices } from "@playwright/test";

const configDir = path.dirname(fileURLToPath(import.meta.url));
if (!process.env.PLAYWRIGHT_BROWSERS_PATH && process.platform === "win32") {
  process.env.PLAYWRIGHT_BROWSERS_PATH = path.join(configDir, ".playwright-browsers");
}

const externalBaseUrl = process.env.E2E_BASE_URL;
// Keep the browser origin aligned with the backend's configured FRONTEND_URL.
const baseURL = externalBaseUrl || "http://localhost:5173";

export default defineConfig({
  testDir: "./e2e",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? "github" : "list",
  use: {
    baseURL,
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  projects: [
    {
      name: "desktop-chromium",
      use: { ...devices["Desktop Chrome"] },
    },
    {
      name: "mobile-chromium",
      use: { ...devices["Pixel 7"] },
    },
  ],
  webServer: externalBaseUrl
    ? undefined
    : {
        command: "node ./node_modules/vite/bin/vite.js --host 127.0.0.1",
        url: `${baseURL}/login`,
        reuseExistingServer: !process.env.CI,
        env: {
          VITE_API_BASE_URL: process.env.E2E_API_BASE_URL || "http://localhost:8080/api",
        },
      },
});
