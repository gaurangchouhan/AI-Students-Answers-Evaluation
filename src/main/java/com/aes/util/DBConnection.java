package com.aes.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * DBConnection.java
 * -----------------
 * Utility class that provides a MySQL connection.
 * Called by: UserDAO, SubmissionDAO, QuestionResultDAO
 *
 * SETUP: Change PASSWORD to your MySQL root password.
 */
public class DBConnection {

    private static final String URL =
        "jdbc:mysql://localhost:3306/answer_evaluation_db" +
        "?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";

    private static final String USER     = "root";
    private static final String PASSWORD = "gc_brother"; 
	
//	private static final String URL =
//		    System.getenv("DB_URL") != null ?
//		    System.getenv("DB_URL") :
//		    "jdbc:mysql://localhost:3306/answer_evaluation_db?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true";
//
//		private static final String USER =
//		    System.getenv("DB_USER") != null ?
//		    System.getenv("DB_USER") :
//		    "root";
//
//		private static final String PASSWORD =
//		    System.getenv("DB_PASS") != null ?
//		    System.getenv("DB_PASS") :
//		    "gc_brother";

    // Load MySQL driver once when class is first used
    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("MySQL Driver not found. Check pom.xml.", e);
        }
    }

    /**
     * Returns a new MySQL connection.
     * Always used inside try-with-resources so it closes automatically.
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}