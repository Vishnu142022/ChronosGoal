package com.disciplineos.servlet;

import com.disciplineos.dao.AdminDAO;
import com.disciplineos.dao.GoalDAO;
import com.disciplineos.dao.GoalStepDAO;
import com.disciplineos.dao.HabitDAO;
import com.disciplineos.dao.TaskDAO;
import com.disciplineos.dao.TimeLogDAO;
import com.disciplineos.dao.UsageDAO;
import com.disciplineos.dao.UserDAO;
import com.disciplineos.service.AdminDashboardReportService;
import com.disciplineos.service.GoalProgress;
import com.disciplineos.service.InsightsReportService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.mindrot.jbcrypt.BCrypt;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Exercises persistence workflows against a disposable MySQL 8 database. */
@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ChronosGoalIT extends MySqlIntegrationBase {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void registersAndLogsInAgainstMySql() throws Exception {
        String email = uniqueEmail();
        String password = UUID.randomUUID().toString();
        String registrationBody = "{\"name\":\"Integration User\",\"email\":\"" + email
                + "\",\"password\":\"" + password
                + "\",\"confirmPassword\":\"" + password + "\"}";
        HttpSession registrationSession = mock(HttpSession.class);
        HttpServletRequest registrationRequest = requestWithBody(registrationBody, registrationSession);
        HttpServletResponse registrationResponse = mock(HttpServletResponse.class);
        StringWriter registrationOutput = attachWriter(registrationResponse);

        new RegisterServlet().doPost(registrationRequest, registrationResponse);

        verify(registrationResponse).setStatus(HttpServletResponse.SC_CREATED);
        assertTrue(JSON.readTree(registrationOutput.toString()).hasNonNull("csrfToken"));
        verify(registrationSession).setAttribute("userRole", "USER");
        assertTrue(new UserDAO().userExists(email));

        HttpSession loginSession = mock(HttpSession.class);
        HttpServletRequest loginRequest = requestWithBody(
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                loginSession);
        HttpServletResponse loginResponse = mock(HttpServletResponse.class);
        StringWriter loginOutput = attachWriter(loginResponse);

        new LoginServlet().doPost(loginRequest, loginResponse);

        verify(loginResponse).setStatus(HttpServletResponse.SC_OK);
        JsonNode loginResult = JSON.readTree(loginOutput.toString());
        assertTrue(loginResult.path("success").asBoolean());
        assertTrue(loginResult.hasNonNull("csrfToken"));
        verify(loginSession).setAttribute("userId", loginResult.path("user").path("id").asText());
        assertEquals(2, count("SELECT COUNT(*) FROM usage_events"));
    }

    @Test
    void goalTimeLogsTriggersAndProgressStayInSync() throws Exception {
        String userId = createUser("goal");
        GoalDAO goals = new GoalDAO();
        TimeLogDAO logs = new TimeLogDAO();
        Date today = Date.valueOf(LocalDate.now());
        String goalId = goals.createGoal(userId, "Integration goal", "Study",
                0.5, today, today, "MEDIUM", null);

        TimeLogDAO.TimeLogData log = logs.createTimeLog(userId, goalId, today,
                "10:00:00", "10:30:00", 30, null, null);
        assertNotNull(log);
        assertEquals(30, goals.getGoalById(goalId, userId).getTotalLoggedMinutes());
        assertEquals("COMPLETED", goals.getGoalById(goalId, userId).getStatus());
        assertEquals(100, GoalProgress.percentComplete(30, BigDecimal.valueOf(0.5)));

        assertTrue(logs.updateTimeLog(log.getId(), userId, goalId, today,
                "10:00:00", "10:15:00", 15, "updated", null));
        assertEquals(15, goals.getGoalById(goalId, userId).getTotalLoggedMinutes());
        assertEquals("IN_PROGRESS", goals.getGoalById(goalId, userId).getStatus());
        assertEquals(50, GoalProgress.percentComplete(15, BigDecimal.valueOf(0.5)));

        assertTrue(logs.deleteTimeLog(log.getId(), userId));
        assertEquals(0, goals.getGoalById(goalId, userId).getTotalLoggedMinutes());
    }

    @Test
    void createsAndTogglesHabitAndReportsItsHistory() throws Exception {
        String userId = createUser("habit");
        HabitDAO habits = new HabitDAO();
        Date today = Date.valueOf(LocalDate.now());
        HabitDAO.HabitInput input = new HabitDAO.HabitInput(
                "Daily reading", null, "Learning", "#A855F7", "DAILY",
                null, null, today, null, null, null, Map.of());
        HabitDAO.HabitData habit = habits.create(userId, input);

        HabitDAO.HabitData completed = habits.toggle(userId, habit.id(), today);

        assertEquals("COMPLETED", completed.history().get(today.toString()));
        assertEquals(1, count(
                "SELECT COUNT(*) FROM habit_logs WHERE habit_id = ? AND log_date = ?",
                habit.id(), today.toString()));
        Map<String, Object> summary = new InsightsReportService().summary(userId, "30_DAYS");
        assertEquals(3, summary.get("overallConsistency"));
        assertEquals(1, summary.get("bestStreak"));
    }

    @Test
    void createsTaskInRealDatabase() throws Exception {
        String userId = createUser("task");

        TaskDAO.TaskData task = new TaskDAO().create(
                userId, "Integration task", null, "MEDIUM", "General", null);

        assertNotNull(task);
        assertEquals(1, new TaskDAO().list(userId).size());
        assertEquals(task.id(), new TaskDAO().list(userId).get(0).id());
    }

    @Test
    void administratorReportUsesRealDatabaseCounts() throws Exception {
        String userId = createUser("report");
        String adminId = createAdmin();
        Date today = Date.valueOf(LocalDate.now());
        String goalId = new GoalDAO().createGoal(userId, "Report goal", "Study",
                2, today, today, "MEDIUM", null);
        new TimeLogDAO().createTimeLog(userId, goalId, today,
                "09:00:00", "09:10:00", 10, null, null);
        new UsageDAO().recordEvent(userId, "INTEGRATION", "REPORT", System.nanoTime());

        try (AdminDashboardReportService reports = new AdminDashboardReportService(new AdminDAO())) {
            Map<?, ?> report = reports.createReport();
            Map<?, ?> stats = (Map<?, ?>) report.get("stats");
            assertEquals(2L, stats.get("totalUsers"));
            assertEquals(1L, stats.get("totalGoals"));
            assertEquals(10L, stats.get("totalTrackedMinutes"));
            assertEquals(1L, stats.get("totalToolInvocations"));
            assertTrue(((java.util.List<?>) report.get("users")).size() >= 2);
        }
        assertNotNull(new UserDAO().getUserById(adminId));
    }

    @Test
    void failedAdminAuditRollsBackTheAccountUpdate() throws Exception {
        String userId = createUser("rollback");
        AdminDAO adminDAO = new AdminDAO();

        assertThrows(SQLException.class,
                () -> adminDAO.updateUserStatus(userId, "SUSPENDED", "missing-admin", ""));

        assertEquals("ACTIVE", value("SELECT status FROM users WHERE id = ?", userId));
        assertEquals(0, count("SELECT COUNT(*) FROM audit_logs"));
    }

    @Test
    void userCannotReadOrMutateAnotherUsersGoalLogHabitTaskOrStep() throws Exception {
        String ownerId = createUser("owner");
        String otherId = createUser("other");
        Date today = Date.valueOf(LocalDate.now());
        GoalDAO goals = new GoalDAO();
        String goalId = goals.createGoal(ownerId, "Private goal", "Study",
                2, today, today, "MEDIUM", null);
        GoalStepDAO steps = new GoalStepDAO();
        assertTrue(steps.createStep(goalId, "Private step", null, 1));
        String stepId = steps.getStepsByGoalId(goalId).get(0).getId();
        TimeLogDAO logs = new TimeLogDAO();
        String logId = logs.createTimeLog(ownerId, goalId, today,
                "09:00:00", "09:10:00", 10, null, null).getId();
        HabitDAO habits = new HabitDAO();
        HabitDAO.HabitData habit = habits.create(ownerId, new HabitDAO.HabitInput(
                "Private habit", null, "General", "#A855F7", "DAILY",
                null, null, today, null, null, null, Map.of()));
        TaskDAO tasks = new TaskDAO();
        TaskDAO.TaskData task = tasks.create(
                ownerId, "Private task", null, "MEDIUM", "General", null);

        assertNull(goals.getGoalById(goalId, otherId));
        assertFalse(goals.updateGoal(goalId, otherId, "Changed", "Study", 2,
                today, today, "MEDIUM", "IN_PROGRESS", null));
        assertFalse(goals.deleteGoal(goalId, otherId));
        assertNull(logs.getTimeLogById(logId, otherId));
        assertFalse(logs.updateTimeLog(logId, otherId, goalId, today,
                "09:00:00", "09:20:00", 20, null, null));
        assertFalse(logs.deleteTimeLog(logId, otherId));
        assertTrue(habits.list(otherId).isEmpty());
        assertNull(habits.update(otherId, habit.id(), new HabitDAO.HabitInput(
                "Changed", null, "General", "#A855F7", "DAILY",
                null, null, today, null, null, null, Map.of())));
        assertNull(habits.toggle(otherId, habit.id(), today));
        assertFalse(habits.delete(otherId, habit.id()));
        assertTrue(tasks.list(otherId).isEmpty());
        assertNull(tasks.update(otherId, task.id(), "Changed", null,
                "MEDIUM", "General", null));
        assertNull(tasks.toggle(otherId, task.id()));
        assertFalse(tasks.delete(otherId, task.id()));
        assertFalse(steps.toggleStep(stepId, otherId));
        assertFalse(steps.deleteStep(goalId, stepId, otherId));

        HttpSession session = mock(HttpSession.class);
        when(session.getAttribute("userId")).thenReturn(otherId);
        HttpServletRequest stepRequest = mock(HttpServletRequest.class);
        when(stepRequest.getSession(false)).thenReturn(session);
        when(stepRequest.getPathInfo()).thenReturn("/steps");
        when(stepRequest.getParameter("goalId")).thenReturn(goalId);
        HttpServletResponse stepResponse = mock(HttpServletResponse.class);
        StringWriter responseBody = attachWriter(stepResponse);
        new GoalStepServlet().doGet(stepRequest, stepResponse);
        verify(stepResponse).setStatus(HttpServletResponse.SC_NOT_FOUND);
        assertFalse(responseBody.toString().contains("Private step"));
    }

    @Test
    void parallelTimeLogsKeepTriggerTotalConsistent() throws Exception {
        String userId = createUser("parallel-logs");
        Date today = Date.valueOf(LocalDate.now());
        GoalDAO goals = new GoalDAO();
        String goalId = goals.createGoal(userId, "Concurrent goal", "Study",
                20, today, today, "MEDIUM", null);
        TimeLogDAO logs = new TimeLogDAO();
        int workers = 20;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var futures = new ArrayList<Future<TimeLogDAO.TimeLogData>>();
            for (int index = 0; index < workers; index++) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return logs.createTimeLog(userId, goalId, today,
                            "10:00:00", "10:30:00", 30, null, null);
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (Future<TimeLogDAO.TimeLogData> future : futures) {
                assertNotNull(future.get(45, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertEquals(20, count("SELECT COUNT(*) FROM time_logs WHERE goal_id = ?", goalId));
        assertEquals(600, goals.getGoalById(goalId, userId).getTotalLoggedMinutes());
    }

    @Test
    void concurrentUpdateAndDeleteLeaveTheGoalTotalConsistent() throws Exception {
        String userId = createUser("parallel-update-delete");
        Date today = Date.valueOf(LocalDate.now());
        GoalDAO goals = new GoalDAO();
        String goalId = goals.createGoal(userId, "Update/delete goal", "Study",
                2, today, today, "MEDIUM", null);
        TimeLogDAO logs = new TimeLogDAO();
        String logId = logs.createTimeLog(userId, goalId, today,
                "10:00:00", "10:30:00", 30, null, null).getId();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> update = executor.submit(() -> {
                start.await();
                return logs.updateTimeLog(logId, userId, goalId, today,
                        "10:00:00", "11:00:00", 60, null, null);
            });
            Future<Boolean> delete = executor.submit(() -> {
                start.await();
                return logs.deleteTimeLog(logId, userId);
            });
            start.countDown();
            update.get(30, TimeUnit.SECONDS);
            delete.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        long storedMinutes = Long.parseLong(value(
                "SELECT COALESCE(SUM(duration_minutes), 0) FROM time_logs WHERE goal_id = ?",
                goalId));
        assertEquals(storedMinutes,
                goals.getGoalById(goalId, userId).getTotalLoggedMinutes());
        assertTrue(storedMinutes == 0 || storedMinutes == 60);
    }

    @Test
    void concurrentRegistrationsForOneEmailProduceOneAccount() throws Exception {
        String email = uniqueEmail();
        String password = UUID.randomUUID().toString();
        String body = "{\"name\":\"Concurrent User\",\"email\":\"" + email
                + "\",\"password\":\"" + password
                + "\",\"confirmPassword\":\"" + password + "\"}";
        int workers = 10;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var attempts = new ArrayList<Future<Integer>>();
            for (int index = 0; index < workers; index++) {
                attempts.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    HttpServletRequest request = requestWithBody(body, mock(HttpSession.class));
                    HttpServletResponse response = mock(HttpServletResponse.class);
                    when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
                    AtomicInteger status = new AtomicInteger();
                    doAnswer(invocation -> {
                        status.set(invocation.getArgument(0));
                        return null;
                    }).when(response).setStatus(anyInt());
                    new RegisterServlet().doPost(request, response);
                    return status.get();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int created = 0;
            int conflicts = 0;
            for (Future<Integer> attempt : attempts) {
                int status = attempt.get(45, TimeUnit.SECONDS);
                if (status == HttpServletResponse.SC_CREATED) created++;
                if (status == HttpServletResponse.SC_CONFLICT) conflicts++;
            }
            assertEquals(1, created);
            assertEquals(workers - 1, conflicts);
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertEquals(1, count("SELECT COUNT(*) FROM users WHERE email = ?", email));
    }

    @Test
    void parallelHabitTogglesSerializeToTheExpectedFinalState() throws Exception {
        String userId = createUser("parallel-habit");
        Date today = Date.valueOf(LocalDate.now());
        HabitDAO habits = new HabitDAO();
        HabitDAO.HabitData habit = habits.create(userId, new HabitDAO.HabitInput(
                "Concurrent habit", null, "General", "#A855F7", "DAILY",
                null, null, today, null, null, null, Map.of()));
        int workers = 10;
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var toggles = new ArrayList<Future<HabitDAO.HabitData>>();
            for (int index = 0; index < workers; index++) {
                toggles.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return habits.toggle(userId, habit.id(), today);
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (Future<HabitDAO.HabitData> toggle : toggles) {
                assertNotNull(toggle.get(45, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }

        assertEquals(0, count(
                "SELECT COUNT(*) FROM habit_logs WHERE habit_id = ? AND log_date = ?",
                habit.id(), today.toString()));
    }

    @Test
    void parallelAdministratorReportsRemainCompleteAndCloseCleanly() throws Exception {
        createUser("parallel-report");
        AdminDashboardReportService reports =
                new AdminDashboardReportService(new AdminDAO());
        int calls = 50;
        ExecutorService executor = Executors.newFixedThreadPool(calls);
        CountDownLatch ready = new CountDownLatch(calls);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var results = new ArrayList<Future<Map<String, Object>>>();
            for (int index = 0; index < calls; index++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return reports.createReport();
                }));
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (Future<Map<String, Object>> result : results) {
                Map<String, Object> report = result.get(60, TimeUnit.SECONDS);
                assertEquals(true, report.get("success"));
                assertTrue(report.get("stats") instanceof Map<?, ?>);
                assertTrue(report.get("users") instanceof java.util.List<?>);
                assertTrue(report.get("usage") instanceof java.util.List<?>);
                assertTrue(report.get("logs") instanceof java.util.List<?>);
            }
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
            reports.close();
        }
        assertThrows(RejectedExecutionException.class, reports::createReport);
    }

    private String createUser(String label) {
        String id = "user_" + UUID.randomUUID().toString().replace("-", "");
        String email = uniqueEmail();
        assertTrue(new UserDAO().createUser(id, label, email,
                BCrypt.hashpw(UUID.randomUUID().toString(), BCrypt.gensalt(4))));
        return id;
    }

    private String createAdmin() {
        String id = "admin_" + UUID.randomUUID().toString().replace("-", "");
        assertTrue(new UserDAO().createAdminUser(id, "Integration admin", uniqueEmail(),
                BCrypt.hashpw(UUID.randomUUID().toString(), BCrypt.gensalt(4))));
        return id;
    }

    private String uniqueEmail() {
        return "it-" + UUID.randomUUID() + "@example.invalid";
    }

    private HttpServletRequest requestWithBody(String body, HttpSession session) throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getReader()).thenReturn(new BufferedReader(new StringReader(body)));
        when(request.getSession(true)).thenReturn(session);
        return request;
    }

    private StringWriter attachWriter(HttpServletResponse response) throws Exception {
        StringWriter output = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(output));
        return output;
    }
}
