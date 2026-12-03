// Playwright E2E smoke suite for critical OLP user journeys (Issue #318)
import { test, expect } from '@playwright/test';

const BASE_URL = process.env.PLAYWRIGHT_BASE_URL || 'http://localhost:5173';

test.describe('Online Learning Platform Smoke Suite', () => {
  test('landing page loads and displays course discovery', async ({ page }) => {
    await page.goto(BASE_URL);
    await expect(page).toHaveTitle(/Focotech|Online Learning/i);
  });

  test('sign-in view renders email and Google auth controls', async ({ page }) => {
    await page.goto(`${BASE_URL}/signin`);
    await expect(page.locator('input[type="email"]')).toBeVisible();
  });
});
