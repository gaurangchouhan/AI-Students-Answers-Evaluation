package com.aes.model;

import java.sql.Timestamp;

/**
 * User.java
 * ---------
 * Model class representing a registered teacher/user.
 * Used by: UserDAO, LoginServlet, SignupServlet
 * Stored in: users table
 */
public class User {

    private int       id;
    private String    fullName;
    private String    email;
    private String    password;   // SHA-256 hashed — never store plaintext
    private Timestamp createdAt;

    public User() {}

    public User(String fullName, String email, String password) {
        this.fullName = fullName;
        this.email    = email;
        this.password = password;
    }

    // Getters & Setters
    public int       getId()                    { return id; }
    public void      setId(int id)              { this.id = id; }

    public String    getFullName()              { return fullName; }
    public void      setFullName(String n)      { this.fullName = n; }

    public String    getEmail()                 { return email; }
    public void      setEmail(String e)         { this.email = e; }

    public String    getPassword()              { return password; }
    public void      setPassword(String p)      { this.password = p; }

    public Timestamp getCreatedAt()             { return createdAt; }
    public void      setCreatedAt(Timestamp t)  { this.createdAt = t; }
}