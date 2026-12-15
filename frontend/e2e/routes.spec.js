import process from "node:process";
import { expect, test } from "@playwright/test";

test("protected pages redirect anonymous visitors to login", async ({ page }) => {
  await page.goto("/login");
  await expect(page.getByRole("heading", { name: "Login" })).toBeVisible();
  for (const route of ["/dashboard", "/employee-dashboard", "/admin-dashboard", "/complaints"]) {
    await page.evaluate((path) => window.history.pushState({}, "", path), route);
    await page.evaluate(() => window.dispatchEvent(new PopStateEvent("popstate")));
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByRole("heading", { name: "Login" })).toBeVisible();
  }
});

test("registration and login work against a configured development API", async ({ page }) => {
  test.skip(!process.env.E2E_API_BASE_URL, "Set E2E_API_BASE_URL to an isolated development API to create test users.");

  const email = `e2e-${crypto.randomUUID()}@example.test`;
  const password = `Local-Test-${crypto.randomUUID()}-A1!`;

  await page.goto("/register");
  await page.getByLabel("Name").fill("SmartServiceX E2E User");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  const registrationResponse = page.waitForResponse((response) =>
    response.url().endsWith("/api/users") && response.request().method() === "POST",
  );
  await page.getByRole("button", { name: "Register" }).click();
  const response = await registrationResponse;
  expect(response.status(), await response.text()).toBe(201);
  await expect(page).toHaveURL(/\/login$/);

  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Login" }).click();
  await expect(page).toHaveURL(/\/dashboard$/);
});
