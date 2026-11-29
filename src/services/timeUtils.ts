/**
 * Formats a date as a local wall-clock timestamp without converting it to UTC.
 */
export function toLocalIsoString(value: Date): string {
  const pad = (part: number) => String(part).padStart(2, '0');
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}`
    + `T${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(value.getSeconds())}`;
}

/**
 * Creates a same-local-day timer range, clamping sessions that cross midnight.
 */
export function localTimerRange(
  endValue: Date,
  durationSeconds: number
): { startTime: string; endTime: string; durationSeconds: number } {
  const safeDurationSeconds = Math.min(24 * 60 * 60, Math.max(1, Math.floor(durationSeconds)));
  let end = new Date(endValue);
  let start = new Date(end.getTime() - safeDurationSeconds * 1000);
  const midnight = new Date(end.getFullYear(), end.getMonth(), end.getDate());

  if (start < midnight) {
    if (end.getTime() === midnight.getTime()) {
      end = new Date(midnight.getTime() - 1000);
      const previousMidnight = new Date(
        end.getFullYear(),
        end.getMonth(),
        end.getDate()
      );
      start = new Date(Math.max(
        previousMidnight.getTime(),
        end.getTime() - safeDurationSeconds * 1000
      ));
    } else {
      start = midnight;
    }
  }

  const clampedDurationSeconds = Math.max(
    1,
    Math.floor((end.getTime() - start.getTime()) / 1000)
  );
  return {
    startTime: toLocalIsoString(start),
    endTime: toLocalIsoString(end),
    durationSeconds: clampedDurationSeconds
  };
}
