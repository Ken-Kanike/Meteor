// Writes public/config.json from the build environment, so the Clerk publishable key is set on the web host
// (such as Vercel's environment variables) and never committed. The publishable key is public by design.
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const key = (process.env.CLERK_PUBLISHABLE_KEY ?? '').trim();

if (key && !/^pk_(test|live)_[A-Za-z0-9+/=]+$/.test(key)) {
  console.error('CLERK_PUBLISHABLE_KEY does not look like a Clerk publishable key (pk_test_... or pk_live_...).');
  process.exit(1);
}
if (!key) {
  console.warn('CLERK_PUBLISHABLE_KEY is not set; the app will say that sign-in is not set up.');
}

const target = fileURLToPath(new URL('../public/config.json', import.meta.url));
writeFileSync(target, JSON.stringify({ clerkPublishableKey: key }, null, 2) + '\n');
console.log('Wrote public/config.json');
