import { afterEach, describe, expect, it } from 'vitest';
import process from 'node:process';
import { localTimerRange, toLocalIsoString } from './timeUtils';

describe('local timer timestamps', () => {
  const originalTimezone = process.env.TZ;

  afterEach(() => {
    process.env.TZ = originalTimezone;
  });

  it('formats the local wall clock rather than converting to UTC', () => {
    process.env.TZ = 'Asia/Tokyo';
    const localDate = new Date(2026, 3, 2, 0, 15, 30);

    expect(toLocalIsoString(localDate)).toBe('2026-04-02T00:15:30');
    expect(localDate.toISOString().slice(0, 10)).toBe('2026-04-01');
  });

  it('clamps a timer that crossed local midnight to a valid same-day range', () => {
    process.env.TZ = 'Asia/Tokyo';
    const range = localTimerRange(new Date(2026, 3, 2, 0, 20, 0), 40 * 60);

    expect(range.startTime).toBe('2026-04-02T00:00:00');
    expect(range.endTime).toBe('2026-04-02T00:20:00');
    expect(range.durationSeconds).toBe(20 * 60);
    expect(range.endTime > range.startTime).toBe(true);
  });
});
