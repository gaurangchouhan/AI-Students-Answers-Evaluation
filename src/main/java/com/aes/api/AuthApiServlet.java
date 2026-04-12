package com.aes.api;

import com.aes.dao.UserDAO;
import com.aes.model.User;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * AuthApiServlet.java
 * -------------------
 * REST API for authentication — replaces LoginServlet, SignupServlet, LogoutServlet.
 * All responses are JSON (not redirects) — React handles navigation.
 *
 * Endpoints:
 *   POST /api/auth/login    — login with email + password
 *   POST /api/auth/signup   — register new account
 *   GET  /api/auth/logout   — invalidate session
 *   GET  /api/auth/me       — get current logged-in user (for React to check auth)
 *
 * Connected to: UserDAO, React src/api/auth.js, React AuthContext
 */
@WebServlet("/api/auth/*")
public class AuthApiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        String path = req.getPathInfo(); // e.g. "/login" or "/signup"

        if ("/login".equals(path)) {
            handleLogin(req, res);
        } else if ("/signup".equals(path)) {
            handleSignup(req, res);
        } else {
            ApiResponse.error(res, 404, "Endpoint not found.");
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        String path = req.getPathInfo();

        if ("/logout".equals(path)) {
            handleLogout(req, res);
        } else if ("/me".equals(path)) {
            handleMe(req, res);
        } else {
            ApiResponse.error(res, 404, "Endpoint not found.");
        }
    }

    // ─────────────────────────────────────────────────────────────────

    /**
     * POST /api/auth/login
     * Body: { "email": "...", "password": "..." }
     * Response: { "success": true, "data": { "id": 1, "fullName": "...", "email": "..." } }
     */
    private void handleLogin(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        // Parse JSON body
        String body   = new String(req.getInputStream().readAllBytes(), "UTF-8");
        String email  = extractJsonField(body, "email");
        String password = extractJsonField(body, "password");

        if (email.isEmpty() || password.isEmpty()) {
            ApiResponse.badRequest(res, "Email and password are required.");
            return;
        }

        String hashedPassword = hashPassword(password);
        User   user           = userDAO.getUserByEmail(email.toLowerCase().trim());

        if (user == null || !user.getPassword().equals(hashedPassword)) {
            ApiResponse.error(res, 401, "Invalid email or password.");
            return;
        }

        // Create session
        HttpSession session = req.getSession(true);
        session.setAttribute("userId",   user.getId());
        session.setAttribute("userName", user.getFullName());
        session.setAttribute("email",    user.getEmail());
        session.setMaxInactiveInterval(30 * 60); // 30 minutes

        // Return user data (never return password hash)
        Map<String, Object> data = new HashMap<>();
        data.put("id",       user.getId());
        data.put("fullName", user.getFullName());
        data.put("email",    user.getEmail());

        ApiResponse.ok(res, data, "Login successful.");
    }

    // ─────────────────────────────────────────────────────────────────

    /**
     * POST /api/auth/signup
     * Body: { "fullName": "...", "email": "...", "password": "..." }
     */
    private void handleSignup(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        String body     = new String(req.getInputStream().readAllBytes(), "UTF-8");
        String fullName = extractJsonField(body, "fullName");
        String email    = extractJsonField(body, "email").toLowerCase().trim();
        String password = extractJsonField(body, "password");

        if (fullName.isEmpty() || email.isEmpty() || password.isEmpty()) {
            ApiResponse.badRequest(res, "All fields are required.");
            return;
        }
        if (password.length() < 6) {
            ApiResponse.badRequest(res, "Password must be at least 6 characters.");
            return;
        }
        if (userDAO.emailExists(email)) {
            ApiResponse.error(res, 409, "Email already registered.");
            return;
        }

        String hashedPassword = hashPassword(password);
        User   user           = new User(fullName, email, hashedPassword);
        boolean success       = userDAO.registerUser(user);

        if (success) {
            ApiResponse.created(res, Map.of("message", "Account created. Please login."));
        } else {
            ApiResponse.serverError(res, "Registration failed. Please try again.");
        }
    }

    // ─────────────────────────────────────────────────────────────────

    /**
     * GET /api/auth/logout
     * Invalidates session, React clears local state.
     */
    private void handleLogout(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        HttpSession session = req.getSession(false);
        if (session != null) session.invalidate();
        ApiResponse.ok(res, null, "Logged out successfully.");
    }

    // ─────────────────────────────────────────────────────────────────

    /**
     * GET /api/auth/me
     * React calls this on app load to check if user is still logged in.
     * Returns user data if session active, 401 if not.
     */
    private void handleMe(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            ApiResponse.unauthorized(res);
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("id",       session.getAttribute("userId"));
        data.put("fullName", session.getAttribute("userName"));
        data.put("email",    session.getAttribute("email"));

        ApiResponse.ok(res, data);
    }

    // ─────────────────────────────────────────────────────────────────

    /** SHA-256 hashing — works on all Java versions. */
    private String hashPassword(String password) {
        try {
            MessageDigest md   = MessageDigest.getInstance("SHA-256");
            byte[]        hash = md.digest(password.getBytes("UTF-8"));
            StringBuilder sb   = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) sb.append('0');
                sb.append(hex);
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Hashing failed", e);
        }
    }

    /**
     * Simple JSON field extractor — avoids external JSON parser dependency.
     * Handles: "fieldName": "value" format.
     */
    private String extractJsonField(String json, String field) {
        String key = "\"" + field + "\"";
        int idx = json.indexOf(key);
        if (idx == -1) return "";
        int colon = json.indexOf(':', idx);
        if (colon == -1) return "";
        int start = json.indexOf('"', colon);
        if (start == -1) return "";
        int end = json.indexOf('"', start + 1);
        if (end == -1) return "";
        return json.substring(start + 1, end);
    }
}

