package com.aes.servlet;

import com.aes.dao.UserDAO;
import com.aes.model.User;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.security.MessageDigest;

/**
 * SignupServlet.java — POST /signup
 * Fixed: HexFormat → manual hex loop (works Java 8–24)
 */
@WebServlet("/signup")
public class SignupServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        String fullName = req.getParameter("fullName");
        String email    = req.getParameter("email");
        String password = req.getParameter("password");

        if (fullName == null) fullName = "";
        if (email    == null) email    = "";
        if (password == null) password = "";

        fullName = fullName.trim();
        email    = email.trim().toLowerCase();
        password = password.trim();

        if (fullName.isEmpty() || email.isEmpty() || password.isEmpty()) {
            res.sendRedirect(req.getContextPath() + "/signup.html?error=empty"); return;
        }

        if (password.length() < 6) {
            res.sendRedirect(req.getContextPath() + "/signup.html?error=short"); return;
        }

        if (userDAO.emailExists(email)) {
            res.sendRedirect(req.getContextPath() + "/signup.html?error=exists"); return;
        }

        String hashed = hashPassword(password);
        User user = new User(fullName, email, hashed);
        boolean ok = userDAO.registerUser(user);

        if (ok) {
            res.sendRedirect(req.getContextPath() + "/login.html?success=registered");
        } else {
            res.sendRedirect(req.getContextPath() + "/signup.html?error=failed");
        }
    }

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
            throw new RuntimeException("Password hashing failed", e);
        }
    }
}
