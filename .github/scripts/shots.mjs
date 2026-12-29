// Signs in as the demo manager, then as a receptionist, and screenshots each screen.
// Usage: node shots.mjs <app-url> <out-dir>
import { chromium } from 'playwright';

const [base, out] = process.argv.slice(2);
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1440, height: 940 }, deviceScaleFactor: 2, timezoneId: 'Europe/London' });
const errors = [];
page.on('pageerror', (e) => errors.push(e.message));
page.on('response', (r) => { if (r.url().includes('/api/') && r.status() >= 500) errors.push(`${r.status()} ${r.url()}`); });
const shot = (name, opts = {}) => page.screenshot({ path: `${out}/${name}.png`, ...opts });
const settle = () => page.waitForTimeout(500);

await page.goto(new URL('sign-in?people', base).href);
await page.getByRole('button', { name: /Morgan Reyes/ }).waitFor({ timeout: 90_000 });
await settle();
await shot('sign-in');

// The manager's day.
await page.getByRole('button', { name: /Morgan Reyes/ }).click();
await page.getByRole('heading', { name: 'Today', exact: true }).waitFor();
await page.locator('.kpi').first().waitFor();
await settle();
await shot('today');

// The rota, and a shift being edited with the rules checked live.
await page.getByRole('link', { name: /Rota/ }).click();
await page.locator('tr:not(.open-row) .shift').first().waitFor();
await settle();
await shot('week');
await page.locator('tr:not(.open-row) .shift').nth(3).click();
await page.getByRole('heading', { name: 'Change shift' }).waitFor();
await page.locator('.modal .note').waitFor();
await settle();
await shot('edit-shift');
await page.getByRole('button', { name: 'Cancel' }).click();

// The week after next is empty: copy last week into it.
await page.locator('button[aria-label="Next week"]').click();
await page.locator('button[aria-label="Next week"]').click();
await page.getByRole('button', { name: 'Copy last week' }).click();
await page.getByRole('heading', { name: /Copied \d+ shifts/ }).waitFor();
await settle();
await shot('copy-week');
await page.getByRole('button', { name: 'Done' }).click();

for (const [link, heading, name] of [
  [/Approvals/, 'Leave to approve', 'approvals'],
  [/Coverage/, 'Coverage', 'coverage'],
  [/Hours and cost/, 'Hours and cost', 'hours'],
  [/Activity/, 'Activity', 'activity'],
]) {
  await page.getByRole('link', { name: link }).click();
  await page.getByRole('heading', { name: heading, exact: true }).waitFor();
  await page.locator('.panel').first().waitFor();
  await settle();
  await shot(name);
}

// A receptionist's own week, with open shifts they can take.
await page.getByTitle('Sign out').click();
await page.getByRole('button', { name: /Priya Nair/ }).click();
await page.getByRole('heading', { name: /Hello/ }).waitFor();
await page.locator('.kpi').first().waitFor();
await settle();
await shot('my-week');

await browser.close();
if (errors.length) {
  console.error(errors.join('\n'));
  process.exit(1);
}
