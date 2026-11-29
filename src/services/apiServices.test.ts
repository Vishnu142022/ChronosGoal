import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './apiConfig';
import { authService } from './authService';
import { goalsService } from './goalsService';
import { habitsService } from './habitsService';
import { timeTrackingService } from './timeTrackingService';
import type { Goal, Habit, TimeLog } from '../types';

const jsonResponse = (body: unknown, status = 200): Response => ({
  ok: status >= 200 && status < 300,
  status,
  statusText: status === 200 ? 'OK' : 'Request failed',
  json: async () => body
} as Response);

describe('API request and service integration', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    localStorage.clear();
  });

  it('sends the in-memory CSRF token for mutations and includes session credentials', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ success: true, csrfToken: 'session-token' }))
      .mockResolvedValueOnce(jsonResponse({ success: true }));

    await apiRequest('/api/auth/me');
    await apiRequest('/api/goals', { method: 'POST', body: '{}' });

    const request = fetchMock.mock.calls[1][1] as RequestInit;
    expect(request.credentials).toBe('include');
    expect(request.headers).toMatchObject({ 'X-CSRF-Token': 'session-token' });
  });

  it('stores the auth response token and uses it when logging out', async () => {
    fetchMock
      .mockResolvedValueOnce(jsonResponse({
        success: true,
        csrfToken: 'auth-session-token',
        user: { id: 'user-1', role: 'USER' }
      }))
      .mockResolvedValueOnce(jsonResponse({ success: true }));

    await authService.login('person@example.invalid', `runtime-${Date.now()}`);
    await authService.logout();

    const request = fetchMock.mock.calls[1][1] as RequestInit;
    expect(fetchMock.mock.calls[0][0]).toBe('/api/login');
    expect(fetchMock.mock.calls[1][0]).toBe('/api/logout');
    expect(request.headers).toMatchObject({ 'X-CSRF-Token': 'auth-session-token' });
    expect(request.credentials).toBe('include');
  });

  it.each([401, 403, 500])('returns HTTP %s errors without localStorage fallback', async status => {
    localStorage.setItem('goals', JSON.stringify([{ id: 'stale-goal' }]));
    fetchMock.mockResolvedValueOnce(jsonResponse(
      { success: false, message: 'Request rejected' },
      status
    ));

    const result = await apiRequest('/api/goals');

    expect(result).toEqual({ error: 'Request rejected', status });
    expect(result.data).toBeUndefined();
  });

  it('loads goals and maps the separately fetched steps endpoint', async () => {
    const goal = { id: 'goal-1', name: 'Study' } as Goal;
    fetchMock
      .mockResolvedValueOnce(jsonResponse({ success: true, goals: [goal] }))
      .mockResolvedValueOnce(jsonResponse({
        success: true,
        steps: [{ id: 'step-1', goalId: 'goal-1', title: 'Review', completed: false }]
      }));

    const result = await goalsService.getGoals('user-1');

    expect(fetchMock.mock.calls[0][0]).toBe('/api/goals?userId=user-1');
    expect(fetchMock.mock.calls[1][0]).toBe('/api/goal-steps/steps?goalId=goal-1');
    expect(result[0].steps).toEqual([
      { id: 'step-1', goalId: 'goal-1', title: 'Review', completed: false }
    ]);
  });

  it('posts time logs in the backend form format', async () => {
    const log: Omit<TimeLog, 'id' | 'createdAt'> = {
      userId: 'user-1',
      goalId: 'goal-1',
      goalName: 'Study',
      userName: 'Person',
      startTime: '2026-04-02T09:10:00',
      endTime: '2026-04-02T09:40:00',
      durationMinutes: 30,
      notes: 'Reading',
      productivityRating: 5
    };
    fetchMock.mockResolvedValueOnce(jsonResponse({
      success: true,
      data: { ...log, id: 'log-1', createdAt: '2026-04-02T09:40:00' }
    }));

    const saved = await timeTrackingService.logSession(log);

    const [url, request] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/time-logs');
    expect(request.method).toBe('POST');
    expect(new URLSearchParams(String(request.body)).get('logDate')).toBe('2026-04-02');
    expect(new URLSearchParams(String(request.body)).get('startTime')).toBe('09:10:00');
    expect(new URLSearchParams(String(request.body)).get('endTime')).toBe('09:40:00');
    expect(saved.startTime).toBe('2026-04-02T09:10:00');
  });

  it('uses the habit toggle endpoint and returns its mapped response', async () => {
    const habit: Habit = {
      id: 'habit-1',
      userId: 'user-1',
      name: 'Reading',
      category: 'Learning',
      categoryColor: '#A855F7',
      completedToday: true,
      streak: 1,
      bestStreak: 1,
      history: { '2026-04-02': 'COMPLETED' },
      frequency: 'DAILY',
      createdAt: '2026-04-02T00:00:00'
    };
    fetchMock.mockResolvedValueOnce(jsonResponse(habit));

    const result = await habitsService.toggleHabit('habit-1', '2026-04-02');

    expect(fetchMock.mock.calls[0][0]).toBe('/api/habits/habit-1/toggle');
    expect((fetchMock.mock.calls[0][1] as RequestInit).body).toBe(
      JSON.stringify({ date: '2026-04-02' })
    );
    expect(result).toEqual(habit);
  });
});
