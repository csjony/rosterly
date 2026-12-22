// Signs in as the demo manager and screenshots the week, approvals and coverage.
// Usage: node shots.mjs <app-url> <out-dir>
import { chromium } from 'playwright';

const [base, out] = process.argv.slice(2);
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1440, height: 900 }, deviceScaleFactor: 2, timezoneId: 'Europe/London' });
const errors = [];
page.on('pageerror', (e) => errors.push(e.message));

await page.goto(base);
await page.getByRole('button', { name: 'Morgan Reyes' }).waitFor({ timeout: 60_000 });
await page.screenshot({ path: `${out}/sign-in.png` });
await page.getByRole('button', { name: 'Morgan Reyes' }).click();
await page.getByRole('heading', { name: /Week of/ }).waitFor();
await page.locator('button.shift').first().waitFor();
await page.screenshot({ path: `${out}/week.png` });

await page.locator('button.shift').first().click();
await page.getByRole('heading', { name: 'Change shift' }).waitFor();
await page.waitForTimeout(400);
await page.screenshot({ path: `${out}/edit-shift.png` });
await page.getByRole('button', { name: 'Close' }).click();

await page.goto(`${base}approvals`);
await page.getByRole('heading', { name: 'Leave to approve' }).waitFor();
await page.waitForTimeout(400);
await page.screenshot({ path: `${out}/approvals.png` });

await page.goto(`${base}coverage`);
await page.getByRole('heading', { name: /Coverage/ }).waitFor();
await page.waitForTimeout(400);
await page.screenshot({ path: `${out}/coverage.png` });

await browser.close();
if (errors.length) {
  console.error(errors.join('\n'));
  process.exit(1);
}
