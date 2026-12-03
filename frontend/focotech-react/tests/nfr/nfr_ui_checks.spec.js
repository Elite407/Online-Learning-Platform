/**
 * NFR-20, NFR-21, NFR-24, NFR-25 Frontend Browser & Accessibility NFR Suite.
 * Run with Playwright against a running frontend server (BASE_URL=http://localhost:5173).
 */
import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

const BASE_URL = process.env.BASE_URL || 'http://localhost:5173';

const VIEWPORTS = [
  { name: 'desktop', width: 1440, height: 900 },
  { name: 'tablet', width: 768, height: 1024 },
  { name: 'mobile', width: 375, height: 812 },
];

for (const vp of VIEWPORTS) {
  test(`NFR-20 responsive layout (${vp.name}) has no horizontal overflow`, async ({ page }) => {
    await page.setViewportSize({ width: vp.width, height: vp.height });
    await page.goto(BASE_URL, { waitUntil: 'networkidle' });
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
    expect(overflow).toBeFalsy();
  });
}

test('NFR-21 WCAG 2.1 Level AA accessibility check on landing page', async ({ page }) => {
  await page.goto(BASE_URL, { waitUntil: 'networkidle' });
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21aa'])
    .analyze();
  expect(results.violations).toEqual([]);
});

test('NFR-25 fullscreen API unsupported degrades gracefully without crashing', async ({ page }) => {
  await page.addInitScript(() => {
    Object.defineProperty(document, 'fullscreenEnabled', { value: false, configurable: true });
  });
  await page.goto(BASE_URL, { waitUntil: 'networkidle' });
  const bodyText = await page.locator('body').innerText();
  expect(bodyText.length).toBeGreaterThan(0);
});
