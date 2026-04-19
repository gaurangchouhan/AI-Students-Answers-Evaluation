package com.aes.filter;

import com.mysql.cj.jdbc.AbandonedConnectionCleanupThread;

import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Enumeration;

@WebListener
public class AppContextListener implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        // App starting — nothing to do here
        // (keeping quiet — no System.out on startup)
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {

        // ── FIX 1: Shutdown MySQL connection cleanup thread ────────
        // This stops the "mysql-cj-abandoned-connection-cleanup" WARNING
        try {
            AbandonedConnectionCleanupThread.checkedShutdown();
        } catch (Exception e) {
            // Ignore — thread may already be stopped
        }

        // ── FIX 2: Deregister JDBC drivers ────────────────────────
        // This stops the "Illegal access: web application instance
        // has been stopped" WARNING
        Enumeration<Driver> drivers = DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            Driver driver = drivers.nextElement();
            try {
                DriverManager.deregisterDriver(driver);
            } catch (SQLException e) {
                // Ignore — best effort cleanup
            }
        }

        // ── FIX 3: Give threads a moment to finish cleanly ────────
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

