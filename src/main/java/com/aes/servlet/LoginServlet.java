package com.aes.servlet;

import com.aes.dao.UserDAO;
import com.aes.model.User;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.security.MessageDigest;

/**
 * LoginServlet.java — POST /login
 * Fixed: HexFormat → manual hex loop (works Java 8–24)
 */
@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        String email    = req.getParameter("email");
        String password = req.getParameter("password");

        if (email    == null) email    = "";
        if (password == null) password = "";

        email    = email.trim().toLowerCase();
        password = password.trim();

        if (email.isEmpty() || password.isEmpty()) {
            res.sendRedirect(req.getContextPath() + "/login.html?error=invalid"); return;
        }

        String hashed = hashPassword(password);
        User   user   = userDAO.getUserByEmail(email);

        if (user != null && user.getPassword().equals(hashed)) {
            HttpSession session = req.getSession(true);
            session.setAttribute("userId",   user.getId());
            session.setAttribute("userName", user.getFullName());
            session.setAttribute("email",    user.getEmail());
            session.setMaxInactiveInterval(60 * 60); // 1 hour

            res.sendRedirect(req.getContextPath() + "/dashboard.jsp");
        } else {
            res.sendRedirect(req.getContextPath() + "/login.html?error=invalid");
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
