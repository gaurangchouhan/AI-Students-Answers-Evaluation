package com.aes.servlet;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;

/**
 * LogoutServlet.java
 * ------------------
 * Handles GET /logout — invalidates session and redirects to login.
 *
 * CHANGE: sendRedirect uses getContextPath() for correct path.
 *
 * Connected to: dashboard.jsp (logout card link), login.html (redirect target)
 */
@WebServlet("/logout")
public class LogoutServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

	@Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate(); // clears all session attributes
        }
        res.sendRedirect(req.getContextPath() + "/login.html");
    }
}