package com.aes.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    // ── Update these for your environment ─────────────────────────
    private static final String URL      = "jdbc:mysql://localhost:3306/answer_evaluation_db"
                                         + "?useSSL=false"
                                         + "&serverTimezone=Asia/Kolkata"
                                         + "&allowPublicKeyRetrieval=true"
                                         + "&autoReconnect=true";
    private static final String USERNAME = "root";
    private static final String PASSWORD = "gc_brother";
    // ──────────────────────────────────────────────────────────────

    // Load driver once at class initialization
    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            // REMOVED: System.out.println("Connected!") — was printing on every request
        } catch (ClassNotFoundException e) {
            System.err.println("[DBConnection] MySQL driver not found: " + e.getMessage());
        }
    }

    /**
     * Gets a new DB connection.
     * Call conn.close() after use — always in a try-with-resources block.
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USERNAME, PASSWORD);
    }
}
