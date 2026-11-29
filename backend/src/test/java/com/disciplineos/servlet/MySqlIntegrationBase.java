package com.disciplineos.servlet;

import com.disciplineos.config.DBConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/** Provides one MySQL 8 instance and schema for the real-database integration suite. */
abstract class MySqlIntegrationBase {

    private static final String MYSQL_PASSWORD = UUID.randomUUID().toString();

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0")
            .withDatabaseName("discipline_os_db")
            .withUsername("integration")
            .withPassword(MYSQL_PASSWORD)
            .withCommand("--log-bin-trust-function-creators=1");

    @BeforeAll
    static void configureDatabase() throws Exception {
        System.setProperty("DB_URL", MYSQL.getJdbcUrl());
        System.setProperty("DB_USER", MYSQL.getUsername());
        System.setProperty("DB_PASSWORD", MYSQL.getPassword());
        loadSchema();
    }

    @AfterAll
    static void clearDatabaseProperties() {
        System.clearProperty("DB_URL");
        System.clearProperty("DB_USER");
        System.clearProperty("DB_PASSWORD");
    }

    @BeforeEach
    void clearRows() throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement audit = connection.prepareStatement("DELETE FROM audit_logs");
             PreparedStatement usage = connection.prepareStatement("DELETE FROM usage_events");
             PreparedStatement users = connection.prepareStatement("DELETE FROM users");
             PreparedStatement parameters = connection.prepareStatement("DELETE FROM goal_parameters")) {
            audit.executeUpdate();
            usage.executeUpdate();
            users.executeUpdate();
            parameters.executeUpdate();
        }
    }

    long count(String sql, String... values) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                statement.setString(index + 1, values[index]);
            }
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    String value(String sql, String... values) throws SQLException {
        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < values.length; index++) {
                statement.setString(index + 1, values[index]);
            }
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getString(1);
            }
        }
    }

    private static void loadSchema() throws IOException, SQLException {
        InputStream resource = MySqlIntegrationBase.class.getClassLoader()
                .getResourceAsStream("db/schema.sql");
        if (resource == null) {
            throw new IOException("MySQL integration schema resource is missing");
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource, StandardCharsets.UTF_8));
             Connection connection = DriverManager.getConnection(
                     MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             PreparedStatementExecutor executor = new PreparedStatementExecutor(connection)) {
            String delimiter = ";";
            StringBuilder pending = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.startsWith("DELIMITER ")) {
                    delimiter = trimmed.substring("DELIMITER ".length()).trim();
                    continue;
                }
                pending.append(line).append('\n');
                while (endsWithDelimiter(pending, delimiter)) {
                    String completeStatement = pending.toString().stripTrailing();
                    String statement = completeStatement.substring(
                            0, completeStatement.length() - delimiter.length()).trim();
                    pending.setLength(0);
                    String normalized = statement.toUpperCase(java.util.Locale.ROOT);
                    if (!statement.isEmpty()
                            && !normalized.startsWith("CREATE DATABASE ")
                            && !normalized.startsWith("USE ")) {
                        executor.execute(statement);
                    }
                }
            }
        }
    }

    private static boolean endsWithDelimiter(StringBuilder value, String delimiter) {
        String text = value.toString().stripTrailing();
        return text.endsWith(delimiter);
    }

    private static final class PreparedStatementExecutor implements AutoCloseable {
        private final Connection connection;

        private PreparedStatementExecutor(Connection connection) {
            this.connection = connection;
        }

        private void execute(String sql) throws SQLException {
            try (var statement = connection.prepareStatement(sql)) {
                statement.execute();
            }
        }

        /**
         * Closes the connection used while loading the test schema.
         *
         * @throws SQLException if closing the connection fails
         */
        @Override
        public void close() throws SQLException {
            connection.close();
        }
    }
}
