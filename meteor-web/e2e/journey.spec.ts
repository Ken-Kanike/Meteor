import { expect, test } from '@playwright/test';
import { FakeApi } from './fake-api';

test('a visitor signs in with Clerk and lands on the dashboard', async ({ page }) => {
  const api = new FakeApi();
  api.signedIn = false;
  await api.install(page);

  await page.goto('/');
  await expect(page.getByRole('heading', { name: /hold up/ })).toBeVisible();
  await expect(page.getByRole('link', { name: /Get started free/ })).toBeVisible();

  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.getByRole('button', { name: 'Continue with Google' }).click();

  await expect(page).toHaveURL(/\/dashboard$/);
  await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  await expect(page.getByText('Ada Tester').first()).toBeVisible();
  expect(api.tokens.length).toBeGreaterThan(0);
  expect(api.tokens.every((t) => t === 'Bearer fake-session-token')).toBe(true);
});

test('saves an AI key without ever showing it again', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);

  await page.goto('/settings');
  const groq = page.getByRole('article', { name: 'Groq key' });
  await groq.getByLabel('Groq API key').fill('gsk_example_test_key_value_123');
  await groq.getByRole('button', { name: 'Save key' }).click();

  await expect(groq.getByText('Groq key saved.')).toBeVisible();
  await expect(groq.getByText('Saved', { exact: false }).first()).toBeVisible();
  await expect(page.locator('input[type="password"]')).toHaveCount(1);
  await expect(page.getByText('gsk_example_test_key_value_123')).toHaveCount(0);
  expect(api.savedKeys['groq']).toBe('gsk_example_test_key_value_123');

  await groq.getByRole('button', { name: 'Test key' }).click();
  await expect(groq.getByText('The key works.')).toBeVisible();
});

test('verify a host, draft a plan with AI, run it and read the report', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);

  await page.goto('/hosts');
  await page.getByLabel('Host name').fill('shop.example.com');
  await page.getByRole('button', { name: 'Get my proof' }).click();
  await expect(page.getByText('meteor-verify=demo')).toBeVisible();
  await page.getByRole('button', { name: "I've added it, check now" }).click();
  await expect(page.getByText('shop.example.com is verified')).toBeVisible();

  await page.goto('/plans');
  await page.getByLabel('Or paste the spec').fill('openapi: 3.0.3\npaths: {}');
  await page.getByRole('button', { name: 'Draft the plan' }).click();
  await expect(page.getByText('Prove you own shop.example.com')).toBeVisible();
  await expect(page.getByLabel('Plan JSON')).toHaveValue(/Drafted shop test/);
  await page.getByRole('button', { name: 'Save plan' }).click();
  await expect(page).toHaveURL(/\/plans\/p1$/);

  await page.getByRole('button', { name: 'Start run' }).click();
  await expect(page).toHaveURL(/\/runs\/run1$/);
  await expect(page.getByText('Done')).toBeVisible();
  await expect(page.getByRole('img', { name: 'Response times per second' })).toBeVisible();

  await page.getByRole('link', { name: 'Read the report' }).click();
  await expect(page.getByText('The API held up at 50 users.')).toBeVisible();
  await expect(page.getByText('1635')).toBeVisible();

  const draft = api.requests.find((r) => r.path === '/ai/plan-drafts');
  expect(draft?.body).toMatchObject({ users: 50, holdSeconds: 300 });
});
