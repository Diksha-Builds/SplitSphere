package com.splitsphere.config;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Initializes application configuration and HikariCP on Tomcat startup
 * and releases pooled JDBC connections cleanly on undeploy/shutdown.
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(AppContextListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            AppConfig.load();
            DBConnection.initialize();
            LOGGER.info("SplitSphere web application started.");
        } catch (Exception e) {
            LOGGER.error("SplitSphere initialization failed: {}", e.getMessage());
            throw e;
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        DBConnection.shutdown();
        LOGGER.info("SplitSphere web application stopped.");
    }
}
