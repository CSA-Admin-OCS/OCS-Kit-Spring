package com.open.spring.system;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Creates a feature's table on a database made before it existed.
 *
 * A fresh database gets its schema from Hibernate (ddl-auto=update, see KitEnvironmentPostProcessor), but an existing
 * one runs with ddl-auto=none, so a table added in a later release would be missing there. Stores call
 * {@link #createIfMissing} once before their first query, the same way JpaFeatureOverrideStore does for its tables.
 * The column list must match the entity, so a table made here and one made by Hibernate look the same.
 */
public final class TableSupport {

    private TableSupport() {
    }

    /**
     * CREATE TABLE IF NOT EXISTS {table} (id ..., {columns}) with an auto-increment id that suits the database.
     *
     * @param columns the other columns, comma-separated SQL that works on SQLite and MySQL
     *                (VARCHAR(n), TEXT, BIGINT, BOOLEAN, TIMESTAMP, ...)
     */
    public static void createIfMissing(JdbcTemplate jdbc, String table, String columns) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            String id = isMySql(connection)
                    ? "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY"
                    : "id INTEGER PRIMARY KEY AUTOINCREMENT";
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS " + table + " (" + id + ", " + columns + ")");
            }
            return null;
        });
    }

    private static boolean isMySql(Connection connection) throws SQLException {
        String product = connection.getMetaData().getDatabaseProductName();
        String name = product == null ? "" : product.toLowerCase(Locale.ROOT);
        return name.contains("mysql") || name.contains("mariadb");
    }
}
