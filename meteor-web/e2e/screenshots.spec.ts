import { Page, expect, test } from '@playwright/test';
import { FakeApi } from './fake-api';

/**
 * Captures every main screen in light and dark mode, on desktop and phone widths, so a change to the design can be
 * reviewed from the CI run's screenshots artifact without running the app.
 */
const PAGES = [
  { name: 'dashboard', path: '/dashboard', ready: 'Recent runs' },
  { name: 'hosts', path: '/hosts', ready: 'Your hosts' },
  { name: 'plans', path: '/plans', ready: 'Saved plans' },
  { name: 'plan', path: '/plans/p1', ready: 'Run it' },
  { name: 'jmx-plan', path: '/plans/p2', ready: 'What this file does' },
  { name: 'runs', path: '/runs', ready: 'Every load test' },
  { name: 'run', path: '/runs/run1', ready: 'Response times' },
  { name: 'settings', path: '/settings', ready: 'AI keys' },
];

async function shoot(page: Page, file: string) {
  await page.waitForTimeout(250);
  await page.screenshot({ path: `screenshots/${file}.png`, fullPage: true });
}

for (const theme of ['light', 'dark'] as const) {
  test.describe(`${theme} mode`, () => {
    test.beforeEach(async ({ page }) => {
      await page.addInitScript((t) => localStorage.setItem('meteor-theme', t), theme);
    });

    test('public pages', async ({ page }) => {
      const api = new FakeApi();
      api.signedIn = false;
      await api.install(page);
      await page.goto('/');
      await expect(page.getByRole('heading', { name: /hold up/ })).toBeVisible();
      await shoot(page, `${theme}-home`);
      await page.goto('/sign-in');
      await expect(page.getByRole('button', { name: 'Continue with Google' })).toBeVisible();
      await shoot(page, `${theme}-sign-in`);
    });

    test('signed-in pages', async ({ page }) => {
      const api = new FakeApi().seed();
      await api.install(page);
      for (const p of PAGES) {
        await page.goto(p.path);
        await expect(page.getByText(p.ready).first()).toBeVisible();
        await shoot(page, `${theme}-${p.name}`);
      }
      await page.goto('/runs/run1/report');
      await page.getByText('The API held up at 50 users.').waitFor();
      await shoot(page, `${theme}-report`);
    });

    test('phone width', async ({ page }) => {
      await page.setViewportSize({ width: 390, height: 844 });
      const api = new FakeApi().seed();
      await api.install(page);
      await page.goto('/dashboard');
      await expect(page.getByText('Recent runs')).toBeVisible();
      await shoot(page, `${theme}-phone-dashboard`);
      await page.getByRole('button', { name: 'Open the menu' }).click();
      await page.waitForTimeout(300);
      await page.screenshot({ path: `screenshots/${theme}-phone-menu.png` });
      await page.goto('/settings');
      await expect(page.getByText('AI keys').first()).toBeVisible();
      await shoot(page, `${theme}-phone-settings`);
    });
  });
}
