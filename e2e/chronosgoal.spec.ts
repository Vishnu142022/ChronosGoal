import { expect, test, type Page } from '@playwright/test';
import process from 'node:process';
import { randomUUID } from 'node:crypto';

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

test('completes the authenticated user and administrator workflows', async ({ page }) => {
  const adminEmail = process.env.ADMIN_EMAIL;
  const adminPassword = process.env.ADMIN_PASSWORD;
  expect(adminEmail, 'Set ADMIN_EMAIL in the local Compose .env file').toBeTruthy();
  expect(adminPassword, 'Set ADMIN_PASSWORD in the local Compose .env file').toBeTruthy();

  const email = `e2e-${randomUUID()}@example.invalid`;
  const password = randomUUID();
  let userId: string | undefined;
  let adminToken: string | undefined;

  await page.goto('/');
  try {
    await page.getByRole('button', { name: 'Create Account', exact: true }).click();
    await page.locator('input[type="text"]').first().fill('E2E User');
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
    userId = (activeSession.body.user as { id: string }).id;
    const userToken = activeSession.body.csrfToken as string;
    expect(userToken).toBeTruthy();

    const localDate = await page.evaluate(() => {
      const date = new Date();
      const pad = (part: number) => String(part).padStart(2, '0');
      return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
    });
    const goalName = `E2E goal ${randomUUID()}`;
    const goalResponse = await apiRequest(page, '/api/goals', 'POST', JSON.stringify({
      name: goalName,
      category: 'Career Growth',
      targetHours: 1,
      deadline: localDate,
      startDate: localDate,
      priority: 'MEDIUM',
      description: 'Automated end-to-end workflow'
    }), userToken);
    expect(goalResponse.status).toBe(201);
    const goalId = goalResponse.body.id as string;
    expect(goalId).toBeTruthy();

    const manualLog = new URLSearchParams({
      goalId,
      logDate: localDate,
      startTime: '09:00:00',
      endTime: '09:15:00',
      durationMinutes: '15',
      notes: 'Manual e2e time entry'
    });
    const manualResult = await apiRequest(page, '/api/time-logs', 'POST',
      manualLog.toString(), userToken, 'application/x-www-form-urlencoded');
    expect(manualResult.status).toBe(201);
    const beforeTimer = await apiRequest(page, '/api/goals');
    const beforeGoal = (beforeTimer.body.goals as Array<Record<string, unknown>>)
      .find(goal => goal.id === goalId);
    expect(beforeGoal?.progressPercent).toBeGreaterThan(0);

    const stepForm = new URLSearchParams({ goalId, title: 'E2E step one', stepOrder: '1' });
    const secondStepForm = new URLSearchParams({ goalId, title: 'E2E step two', stepOrder: '2' });
    expect((await apiRequest(page, '/api/goal-steps/steps', 'POST',
      stepForm.toString(), userToken, 'application/x-www-form-urlencoded')).status).toBe(201);
    expect((await apiRequest(page, '/api/goal-steps/steps', 'POST',
      secondStepForm.toString(), userToken, 'application/x-www-form-urlencoded')).status).toBe(201);
    const stepList = await apiRequest(page,
      `/api/goal-steps/steps?goalId=${encodeURIComponent(goalId)}`);
    const stepId = (stepList.body.steps as Array<{ id: string }>)[0].id;
    expect((await apiRequest(page,
      `/api/goal-steps/${encodeURIComponent(goalId)}/steps/${encodeURIComponent(stepId)}/toggle`,
      'POST', undefined, userToken)).status).toBe(200);

    const habitResult = await apiRequest(page, '/api/habits', 'POST', JSON.stringify({
      name: `E2E habit ${randomUUID()}`,
      category: 'Health',
      frequency: 'DAILY',
      startDate: localDate
    }), userToken);
    expect(habitResult.status).toBe(201);
    const habitId = habitResult.body.id as string;
    const toggleResult = await apiRequest(page, `/api/habits/${habitId}/toggle`, 'POST',
      JSON.stringify({ date: localDate }), userToken);
    expect(toggleResult.status).toBe(200);
    expect((toggleResult.body.history as Record<string, string>)[localDate]).toBe('COMPLETED');

    await page.reload();
    await page.getByRole('button', { name: '⏱ Time', exact: true }).click();
    await page.getByRole('button', { name: 'Start Focus Timer', exact: true }).click();
    await page.getByRole('button', { name: 'Start Focus', exact: true }).click();
    await page.waitForTimeout(11_000);
    await page.getByRole('button', { name: 'Stop & Save', exact: true }).click();
    await expect(page.getByText(/^Focus session saved: \d+ min for ".+"\.$/)).toBeVisible();

    await page.reload();
    await page.getByRole('button', { name: '◎ Goals', exact: true }).click();
    await expect(page.getByText(goalName, { exact: true })).toBeVisible();
    const afterReload = await apiRequest(page, '/api/goals');
    const refreshedGoal = (afterReload.body.goals as Array<Record<string, unknown>>)
      .find(goal => goal.id === goalId);
    expect(refreshedGoal?.progressPercent).toBeGreaterThan(beforeGoal?.progressPercent as number);

    expect((await apiRequest(page, '/api/logout', 'POST', undefined, userToken)).status).toBe(200);
    const adminLogin = await apiRequest(page, '/api/admin-login', 'POST', JSON.stringify({
      email: adminEmail,
      password: adminPassword
    }));
    expect(adminLogin.status).toBe(200);
    adminToken = adminLogin.body.csrfToken as string;
    await page.reload();
    await expect(page.getByRole('heading', {
      name: 'ADMIN PANEL',
      exact: true,
      level: 1
    })).toBeVisible();

    const adminReport = await apiRequest(page, '/api/admin/dashboard');
    expect(adminReport.status).toBe(200);
    expect(adminReport.body.stats).toBeTruthy();
    expect((adminReport.body.stats as Record<string, number>).totalGoals).toBeGreaterThan(0);

    expect((await apiRequest(page, `/api/admin/users/${encodeURIComponent(userId)}`,
      'DELETE', undefined, adminToken)).status).toBe(200);
    userId = undefined;

    await page.getByRole('button')
      .filter({ has: page.getByText('ADMIN', { exact: true }) })
      .click();
    await page.getByRole('button', { name: 'Log Out Session', exact: true }).click();
    await expect(page.getByRole('button', { name: 'Login', exact: true })).toBeVisible();
  } finally {
    if (userId) {
      if (!adminToken) {
        const adminLogin = await apiRequest(page, '/api/admin-login', 'POST', JSON.stringify({
          email: adminEmail,
          password: adminPassword
        }));
        adminToken = adminLogin.body.csrfToken as string | undefined;
      }
      if (adminToken) {
        await apiRequest(page, `/api/admin/users/${encodeURIComponent(userId)}`,
          'DELETE', undefined, adminToken);
        await apiRequest(page, '/api/logout', 'POST', undefined, adminToken);
      }
    }
  }
});
