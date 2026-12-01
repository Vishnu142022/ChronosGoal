# UI Review

Reviewer: Satyam Mishra (@S633-rgb)
Date: 1 December 2026
What I reviewed: the app screenshots in `docs/screenshots/` (registration, goals, time log, habits, progress, admin report).

## What works well
- The dark theme with a single accent colour keeps the pages consistent.
- Goal, time and habit pages use the same card layout, so the app is easy to learn.

## Suggestions

| # | Screen | What I noticed | Suggested change |
|---|---|---|---|
| 1 | 02-goal-created | The empty fields for a new goal have no example text, so a new user may not know what to enter. | Add placeholder text, for example "e.g. Finish Java project". |
| 2 | 03-time-log | After saving a session, the success message is easy to miss. | Make the confirmation message larger or keep it visible for a few seconds. |
| 3 | 04-habit-update | It is not obvious which habits are already done today. | Use a clear tick and a different colour for completed habits. |
| 4 | 05-progress | The progress percentage is shown, but the target hours are not shown next to it. | Show "x of y hours" beside the percentage. |

## Things to check on a phone
- Do the cards stack in one column on a narrow screen?
- Do the time-log table and the admin report fit without sideways scrolling?

## Priority
The change I would make first: #2, because users need clear confirmation that their time was saved.
