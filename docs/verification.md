# Reviewer verification

Verification date: 28 November 2026.

## Automated and environment checks

| Check | Result |
|---|---|
| Docker Compose | Started with `docker compose up -d` (MySQL 8.0, Tomcat 10.1, Node 22). |
| Backend | `mvn -f backend\pom.xml clean verify` passed: 115 unit tests and 12 real-MySQL integration/concurrency tests (7 integration, 5 concurrency); 0 failed, 0 skipped. |
| Frontend tests | `npm test` passed: 11 tests. |
| Frontend lint | `npm run lint` passed. |
| Frontend build | `npm run build` passed. |
| Live E2E | `npm run test:e2e` passed: 2 Playwright tests against the live stack. The automated [evidence spec](../e2e/evidence.spec.ts) captured the six workflow screenshots; [E2E result](screenshots/08-e2e-result.txt). |
| Dependency audit | `npm audit fix` completed with 0 vulnerabilities reported afterward. |

The table below records the live workflow results and links the corresponding
evidence. The SQL statements are optional reviewer queries; their placeholder
IDs are not claimed as executed results.

| Flow | Exact steps | SQL verification | Result |
|---|---|---|---|
| Registration/login | Register through the app and verify the authenticated user session. | Session is checked by the Playwright workflow; no SQL query is listed. | Passed in the live E2E run; [01-register-login.png](screenshots/01-register-login.png). |
| Goal creation | Register through the app; create a goal from the user session; record its generated goal ID. | `SELECT COUNT(*) AS matching_goal_count FROM goals g JOIN users u ON u.id = g.user_id WHERE g.id = '<test-goal-id>' AND u.role = 'USER';` | Passed in the live E2E run; [02-goal-created.png](screenshots/02-goal-created.png). |
| Time tracking | Add a manual time log and run the live timer; record the generated goal ID. | `SELECT g.id, COUNT(t.id) AS log_count, COALESCE(SUM(t.duration_minutes), 0) AS log_minutes, g.total_logged_minutes FROM goals g LEFT JOIN time_logs t ON t.goal_id = g.id WHERE g.id = '<test-goal-id>' GROUP BY g.id, g.total_logged_minutes;` | Passed in the live E2E run; [03-time-log.png](screenshots/03-time-log.png). |
| Habit update | Create a habit, toggle its completion for the local test date, and record its generated habit ID and date. | `SELECT h.id, COUNT(l.log_date) AS log_count, SUM(CASE WHEN l.status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed_count FROM habits h LEFT JOIN habit_logs l ON l.habit_id = h.id AND l.log_date = '<test-date>' WHERE h.id = '<test-habit-id>' GROUP BY h.id;` | Passed in the live E2E run; [04-habit-update.png](screenshots/04-habit-update.png). |
| Progress calculation | After logging time, reload the goal view and compare its `progressPercent` with the trigger-maintained total and target. | `SELECT g.id, g.total_logged_minutes, g.target_hours, LEAST(100, ROUND(g.total_logged_minutes * 100 / NULLIF(g.target_hours * 60, 0))) AS expected_progress_percent FROM goals g WHERE g.id = '<test-goal-id>';` | Passed in the live E2E run; [05-progress.png](screenshots/05-progress.png). |
| Administrator reporting | Sign in as the configured administrator and open the dashboard report. | `SELECT (SELECT COUNT(*) FROM users) AS user_count, (SELECT COUNT(*) FROM goals) AS goal_count, (SELECT COUNT(*) FROM time_logs) AS time_log_count, (SELECT COUNT(*) FROM usage_events) AS usage_event_count;` | Passed in the live E2E run; [06-admin-report.png](screenshots/06-admin-report.png), [07-sql-proof.txt](screenshots/07-sql-proof.txt). |

`chronosgoal.spec.ts` removes its generated user through the administrator
endpoint. `evidence.spec.ts` leaves its generated user and workflow data in the
database for review. `docs/reset-dev-data.sql` contains additional manual
cleanup examples; all statements there are commented out and are never executed
automatically.
