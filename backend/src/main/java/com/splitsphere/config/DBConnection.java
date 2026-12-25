package com.splitsphere.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Manages the HikariCP JDBC connection pool for the MySQL 8 splitsphere database.
 */
public final class DBConnection {

    private static final Logger LOGGER = LoggerFactory.getLogger(DBConnection.class);
    private static volatile HikariDataSource dataSource;

    private DBConnection() {
    }

    public static synchronized void initialize() {
        if (dataSource != null && !dataSource.isClosed()) {
            return;
        }
        AppConfig.load();

        HikariConfig config = new HikariConfig();
        config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        config.setJdbcUrl(AppConfig.getDbUrl());
        config.setUsername(AppConfig.getDbUsername());
        config.setPassword(AppConfig.getDbPassword());
        config.setMaximumPoolSize(AppConfig.getDbPoolMaxSize());
        config.setMinimumIdle(AppConfig.getDbPoolMinIdle());
        config.setConnectionTimeout(AppConfig.getDbPoolConnectionTimeoutMs());
        config.setPoolName("SplitSpherePool");

        // Recommended MySQL Connector/J prepared statement optimizations
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");

        dataSource = new HikariDataSource(config);
        LOGGER.info("SplitSphere JDBC connection pool initialized.");
    }

    public static Connection getConnection() throws SQLException {
        if (dataSource == null || dataSource.isClosed()) {
            initialize();
        }
        return dataSource.getConnection();
    }

    public static synchronized void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            LOGGER.info("SplitSphere JDBC connection pool closed.");
        }
    }

    /**
     * Rolls back an active transaction safely without masking the original exception.
     */
    public static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                if (!conn.getAutoCommit()) {
                    conn.rollback();
                }
            } catch (SQLException e) {
                LOGGER.warn("Failed to roll back database transaction.");
            }
        }
    }

    /**
     * Restores autoCommit safely before returning a connection to the pool.
     */
    public static void restoreAutoCommitQuietly(Connection conn) {
        if (conn != null) {
            try {
                if (!conn.getAutoCommit()) {
                    conn.setAutoCommit(true);
                }
            } catch (SQLException e) {
                LOGGER.warn("Failed to restore autoCommit on database connection.");
            }
        }
    }
}
