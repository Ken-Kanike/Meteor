import { Page, expect, test } from '@playwright/test';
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

async function addGroqKey(page: Page) {
  await page.goto('/settings');
  await page.getByLabel('Passphrase', { exact: true }).fill('correct horse battery');
  await page.getByLabel('Passphrase again').fill('correct horse battery');
  await page.getByRole('button', { name: 'Set passphrase' }).click();
  const groq = page.getByRole('article', { name: 'Groq key' });
  await groq.getByRole('button', { name: 'Add Groq key' }).click();
  await groq.getByLabel('Groq API key').fill('gsk_example_test_key_value_123');
  await groq.getByRole('button', { name: 'Save key' }).click();
  await expect(groq.getByText('Groq key saved in this browser.')).toBeVisible();
  return groq;
}

test('keeps the AI key in the browser, locked, and sends it only with AI requests', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);

  const groq = await addGroqKey(page);
  await expect(page.getByText('gsk_example_test_key_value_123')).toHaveCount(0);
  const stored = await page.evaluate(() => JSON.stringify(localStorage));
  expect(stored).toContain('meteor-ai-keys.user_test');
  expect(stored).not.toContain('gsk_example_test_key_value_123');

  await groq.getByRole('button', { name: 'Test key' }).click();
  await expect(groq.getByText('The key works.')).toBeVisible();
  expect(api.aiHeaders.find((h) => h.path === '/ai/key-check/groq')?.groq).toBe('gsk_example_test_key_value_123');
  expect(api.aiHeaders.filter((h) => !h.path.startsWith('/ai/')).every((h) => !h.groq && !h.gemini)).toBe(true);

  await page.reload();
  await expect(page.getByRole('heading', { name: 'Unlock your keys' })).toBeVisible();
  await page.getByLabel('Passphrase', { exact: true }).fill('wrong passphrase');
  await page.getByRole('button', { name: 'Unlock' }).click();
  await expect(page.getByText('That passphrase is not right.')).toBeVisible();
  await page.getByLabel('Passphrase', { exact: true }).fill('correct horse battery');
  await page.getByRole('button', { name: 'Unlock' }).click();
  await expect(groq.getByRole('button', { name: 'Test key' })).toBeVisible();
});

test('adds a second provider and tries it first', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);
  const groq = await addGroqKey(page);
  await expect(groq.getByText('Tried first')).toHaveCount(0);

  const openai = page.getByRole('article', { name: 'OpenAI key' });
  await openai.getByRole('button', { name: 'Add OpenAI key' }).click();
  await openai.getByLabel('OpenAI API key').fill('sk-example_test_key_value_123');
  await openai.getByRole('button', { name: 'Save key' }).click();
  await expect(groq.getByText('Tried first')).toBeVisible();
  await openai.getByRole('button', { name: 'Try OpenAI first' }).click();
  await expect(openai.getByText('Tried first')).toBeVisible();
  await openai.getByRole('button', { name: 'Test key' }).click();
  await expect(openai.getByText('The key works.')).toBeVisible();
  const sent = api.aiHeaders.find((h) => h.path === '/ai/key-check/openai');
  expect(sent?.openai).toBe('sk-example_test_key_value_123');
  expect(sent?.first).toBe('openai');
  await page.setViewportSize({ width: 1280, height: 1500 });
  if (process.env['SHOT']) await page.screenshot({ path: '/tmp/set-d.png' });
  await page.setViewportSize({ width: 390, height: 1900 });
  if (process.env['SHOT']) await page.screenshot({ path: '/tmp/set-m.png' });
});

test('verify a host, draft a plan with AI, run it and read the report', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);
  await addGroqKey(page);

  await page.goto('/hosts');
  await page.getByLabel('Host name').fill('shop.example.com');
  await page.getByRole('button', { name: 'Get my proof' }).click();
  await expect(page.getByText('meteor-verify=demo')).toBeVisible();
  await page.getByRole('button', { name: "I've added it, check now" }).click();
  await expect(page.getByText('shop.example.com is verified')).toBeVisible();

  await page.goto('/plans');
  // A full page load locks the keys again; the plans page asks for the passphrase.
  await page.getByLabel('Passphrase').fill('correct horse battery');
  await page.getByRole('button', { name: 'Unlock' }).click();
  await expect(page.getByText('AI requests left today')).toBeVisible();
  await page.getByLabel('Or paste the spec').fill('openapi: 3.0.3\npaths: {}');
  await page.getByRole('button', { name: 'Draft the plan' }).click();
  await expect(page.getByText('Draft ready.')).toBeInViewport();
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
  expect(api.aiHeaders.find((h) => h.path === '/ai/plan-drafts')?.groq).toBe('gsk_example_test_key_value_123');
});

test('explains a plan that cannot be saved, or would not start, next to the button', async ({ page }) => {
  const api = new FakeApi();
  await api.install(page);
  await page.goto('/plans');
  await page.getByRole('tab', { name: 'Write it' }).click();

  await page.getByLabel('Plan JSON').fill('{ not json');
  await page.getByRole('button', { name: 'Save plan' }).click();
  await expect(page.getByRole('alert')).toContainText('not valid JSON');
  await expect(page.getByRole('alert')).toBeInViewport();
  expect(api.requests.some((r) => r.path === '/plans' && r.method === 'POST')).toBe(false);

  await page.getByLabel('Plan JSON').fill('{"load":{"users":5000,"rampUpSeconds":10,"holdSeconds":60}}');
  await expect(page.getByText('at most 500 users')).toBeVisible();
});

test('the landing page demo answers to the keyboard', async ({ page }) => {
  const api = new FakeApi();
  api.signedIn = false;
  await api.install(page);
  await page.goto('/');
  const users = page.getByRole('slider', { name: 'Users at once' });
  await users.focus();
  await users.press('End');
  await expect(page.getByText('Overloaded.')).toBeVisible();
  await users.press('Home');
  await expect(page.getByText('Plenty of room.')).toBeVisible();
});

test('a slow list says it is loading, not that it is empty', async ({ page }) => {
  await new FakeApi().seed().install(page);
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route('**/api/v1/plans', async (route) => {
    await held;
    await route.fallback();
  });
  await page.goto('/plans');
  await expect(page.getByText('Loading your plans…')).toBeVisible();
  await expect(page.getByText('No plans yet')).toHaveCount(0);
  release();
  await expect(page.locator('.plan-list li').first()).toBeVisible();
});
