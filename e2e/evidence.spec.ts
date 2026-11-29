import { expect, test, type Page } from '@playwright/test';
import process from 'node:process';
import { randomUUID } from 'node:crypto';
import { stat } from 'node:fs/promises';

test.use({ trace: 'off' });

interface ApiResult {
  status: number;
  body: Record<string, unknown>;
}

async function apiRequest(
  page: Page,
  path: string,
  method = 'GET',
  body?: string,
  csrfToken?: string,
  contentType = 'application/json'
): Promise<ApiResult> {
  return page.evaluate(async request => {
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (request.body !== undefined) headers['Content-Type'] = request.contentType;
    if (request.csrfToken) headers['X-CSRF-Token'] = request.csrfToken;
    const response = await fetch(request.path, {
      method: request.method,
      credentials: 'include',
      headers,
      body: request.body
    });
    return {
      status: response.status,
      body: await response.json() as Record<string, unknown>
    };
  }, { path, method, body, csrfToken, contentType });
}

async function captureEvidence(page: Page, filename: string): Promise<void> {
  await expect(page.locator('input[type="password"]')).toHaveCount(0);
  const screenshotPath = `docs/screenshots/${filename}`;
  await page.screenshot({
    path: screenshotPath,
    fullPage: true
  });
  expect((await stat(screenshotPath)).size, `${filename} should not be empty`).toBeGreaterThan(0);
}

test('captures real workflow evidence from the Compose application', async ({ page }) => {
  const adminEmail = process.env.ADMIN_EMAIL;
  const adminPassword = process.env.ADMIN_PASSWORD;
  expect(adminEmail, 'Set ADMIN_EMAIL in the local Compose .env file').toBeTruthy();
  expect(adminPassword, 'Set ADMIN_PASSWORD in the local Compose .env file').toBeTruthy();

  const email = `evidence-${randomUUID()}@example.invalid`;
  const password = randomUUID();

  await page.goto('http://localhost:3000/');
  await page.getByRole('button', { name: 'Create Account', exact: true }).click();
  await page.locator('input[type="text"]').first().fill('Evidence User');
  await page.locator('input[type="email"]').fill(email);
  await page.locator('input[type="password"]').nth(0).fill(password);
  await page.locator('input[type="password"]').nth(1).fill(password);
  await page.getByRole('button', { name: 'Create Account', exact: true }).click();
  await expect(page.getByRole('heading', {
    name: 'HABITS',
    exact: true,
    level: 1
  })).toBeVisible();

  const activeSession = await apiRequest(page, '/api/auth/me');
  expect(activeSession.status).toBe(200);
  const userToken = activeSession.body.csrfToken as string;
  expect(userToken).toBeTruthy();
  await captureEvidence(page, '01-register-login.png');

  const localDate = await page.evaluate(() => {
    const date = new Date();
    const pad = (part: number) => String(part).padStart(2, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  });
  const goalName = `Evidence goal ${randomUUID()}`;
  const goalResponse = await apiRequest(page, '/api/goals', 'POST', JSON.stringify({
    name: goalName,
    category: 'Career Growth',
    targetHours: 1,
    deadline: localDate,
    startDate: localDate,
    priority: 'MEDIUM',
    description: 'Live Docker Compose reviewer evidence'
  }), userToken);
  expect(goalResponse.status).toBe(201);
  const goalId = goalResponse.body.id as string;
  expect(goalId).toBeTruthy();

  await page.reload();
  await page.getByRole('button', { name: '◎ Goals', exact: true }).click();
  await expect(page.getByText(goalName, { exact: true })).toBeVisible();
  await captureEvidence(page, '02-goal-created.png');

  const manualLog = new URLSearchParams({
    goalId,
    logDate: localDate,
    startTime: '09:00:00',
    endTime: '09:15:00',
    durationMinutes: '15',
    notes: 'Reviewer evidence manual time log'
  });
  const logResponse = await apiRequest(page, '/api/time-logs', 'POST',
    manualLog.toString(), userToken, 'application/x-www-form-urlencoded');
  expect(logResponse.status).toBe(201);

  await page.reload();
  await page.getByRole('button', { name: '⏱ Time', exact: true }).click();
  await expect(page.getByText('Reviewer evidence manual time log', {
    exact: true
  })).toBeVisible();
  await expect(page.getByRole('table').getByText(goalName, {
    exact: true
  })).toBeVisible();
  await captureEvidence(page, '03-time-log.png');

  const habitName = `Evidence habit ${randomUUID()}`;
  const habitResponse = await apiRequest(page, '/api/habits', 'POST', JSON.stringify({
    name: habitName,
    category: 'Health',
    frequency: 'DAILY',
    startDate: localDate
  }), userToken);
  expect(habitResponse.status).toBe(201);
  const habitId = habitResponse.body.id as string;
  expect(habitId).toBeTruthy();

  const toggleResponse = await apiRequest(page, `/api/habits/${habitId}/toggle`, 'POST',
    JSON.stringify({ date: localDate }), userToken);
  expect(toggleResponse.status).toBe(200);
  expect((toggleResponse.body.history as Record<string, string>)[localDate])
    .toBe('COMPLETED');

  await page.reload();
  await expect(page.getByText(habitName, { exact: true })).toBeVisible();
  const dayOfMonth = Number(localDate.slice(-2));
  await expect(page.getByRole('button', {
    name: `Day ${dayOfMonth}: Completed`,
    exact: true
  })).toBeVisible();
  await captureEvidence(page, '04-habit-update.png');

  await page.getByRole('button', { name: '◎ Goals', exact: true }).click();
  await expect(page.getByText(goalName, { exact: true })).toBeVisible();
  await expect(page.getByText('25%', { exact: true })).toBeVisible();
  await captureEvidence(page, '05-progress.png');

  expect((await apiRequest(page, '/api/logout', 'POST', undefined, userToken)).status)
    .toBe(200);
  const adminLogin = await apiRequest(page, '/api/admin-login', 'POST', JSON.stringify({
    email: adminEmail,
    password: adminPassword
  }));
  expect(adminLogin.status).toBe(200);
  const adminToken = adminLogin.body.csrfToken as string;
  expect(adminToken).toBeTruthy();

  await page.reload();
  await expect(page.getByRole('heading', {
    name: 'ADMIN PANEL',
    exact: true,
    level: 1
  })).toBeVisible();
  const adminReport = await apiRequest(page, '/api/admin/dashboard');
  expect(adminReport.status).toBe(200);
  const stats = adminReport.body.stats as Record<string, number>;
  expect(stats.totalUsers).toBeGreaterThan(0);
  expect(stats.totalGoals).toBeGreaterThan(0);
  await captureEvidence(page, '06-admin-report.png');

  expect((await apiRequest(page, '/api/logout', 'POST', undefined, adminToken)).status)
    .toBe(200);
});
