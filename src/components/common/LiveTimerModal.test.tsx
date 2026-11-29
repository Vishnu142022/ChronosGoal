import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LiveTimerModal } from './LiveTimerModal';
import { timeTrackingService } from '../../services/timeTrackingService';
import type { Goal, User } from '../../types';

describe('LiveTimerModal', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('saves the running timer with local timestamps', async () => {
    const logSession = vi.spyOn(timeTrackingService, 'logSession')
      .mockResolvedValue({
        id: 'log-1',
        goalId: 'goal-1',
        userId: 'user-1',
        startTime: '',
        endTime: '',
        durationMinutes: 2,
        notes: '',
        productivityRating: 5,
        createdAt: ''
      });
    const goal: Goal = {
      id: 'goal-1',
      userId: 'user-1',
      name: 'Study',
      category: 'Career Growth',
      targetHours: 2,
      deadline: '2026-05-01',
      startDate: '2026-04-01',
      priority: 'MEDIUM',
      status: 'IN_PROGRESS',
      description: '',
      totalLoggedMinutes: 0,
      createdAt: '',
      updatedAt: ''
    };
    const user: User = {
      id: 'user-1',
      name: 'Person',
      email: 'person@example.invalid',
      role: 'USER',
      status: 'ACTIVE',
      createdAt: '',
      lastLoginAt: ''
    };

    render(
      <LiveTimerModal
        isOpen
        onClose={vi.fn()}
        timerActive={false}
        timerSeconds={120}
        onToggleTimer={vi.fn()}
        onResetTimer={vi.fn()}
        goals={[goal]}
        currentUser={user}
      />
    );
    await waitFor(() => expect(screen.getByRole('combobox')).toHaveValue('goal-1'));
    fireEvent.click(screen.getByRole('button', { name: 'Log Time to Goal' }));

    await waitFor(() => expect(logSession).toHaveBeenCalledOnce());
    const loggedSession = logSession.mock.calls[0][0];
    expect(loggedSession.startTime).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/);
    expect(loggedSession.endTime).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/);
  });
});
