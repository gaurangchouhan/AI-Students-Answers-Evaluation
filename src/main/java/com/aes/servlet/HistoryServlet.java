package com.aes.servlet;

import com.aes.dao.SubmissionDAO;
import com.aes.model.Submission;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.List;

/**
 * Fetches all submissions for the logged-in teacher
 * and forwards to history.jsp for rendering.
 */
@WebServlet("/history")
public class HistoryServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final SubmissionDAO submissionDAO = new SubmissionDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendRedirect(req.getContextPath() + "/login.html");
            return;
        }

        int studentId = (int) session.getAttribute("userId");
        List<Submission> submissions = submissionDAO.getSubmissionsByStudent(studentId);

        req.setAttribute("submissions", submissions);
        req.getRequestDispatcher("/history.jsp").forward(req, res);
    }
}
