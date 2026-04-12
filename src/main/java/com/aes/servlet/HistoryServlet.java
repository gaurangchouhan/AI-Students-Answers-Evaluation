package com.aes.servlet;

import com.aes.dao.SubmissionDAO;
import com.aes.model.Submission;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * HistoryServlet — fetches all submissions and forwards to history.jsp
 * Supports class filter via ?class=ClassName URL param
 *
 * IMPORTANT: history.jsp must be in src/main/webapp/ (NOT in a jsp/ subfolder)
 * The dispatcher forwards to /history.jsp which resolves from webapp root.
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

        int teacherId = (int) session.getAttribute("userId");

        // Fetch all submissions for this teacher
        List<Submission> all = submissionDAO.getSubmissionsByStudent(teacherId);

        // Apply class filter if provided
        String filterClass   = req.getParameter("class");
        String filterSubject = req.getParameter("subject");
        String filterStudent = req.getParameter("student");

        List<Submission> filtered = all.stream()
            .filter(s -> {
                if (filterClass != null && !filterClass.isBlank()) {
                    String cls = s.getClassName() != null ? s.getClassName() : "";
                    if (!cls.equalsIgnoreCase(filterClass)) return false;
                }
                if (filterSubject != null && !filterSubject.isBlank()) {
                    String subj = s.getQuestionId() != null ? s.getQuestionId() : "";
                    if (!subj.equalsIgnoreCase(filterSubject)) return false;
                }
                if (filterStudent != null && !filterStudent.isBlank()) {
                    String name = s.getStudentName() != null ? s.getStudentName().toLowerCase() : "";
                    String roll = s.getStudentRollId() != null ? s.getStudentRollId().toLowerCase() : "";
                    String q    = filterStudent.toLowerCase();
                    if (!name.contains(q) && !roll.contains(q)) return false;
                }
                return true;
            })
            .collect(Collectors.toList());

        req.setAttribute("allSubmissions",      all);
        req.setAttribute("submissions",         filtered);
        req.setAttribute("filterClass",         filterClass   != null ? filterClass   : "");
        req.setAttribute("filterSubject",       filterSubject != null ? filterSubject : "");
        req.setAttribute("filterStudent",       filterStudent != null ? filterStudent : "");

        // Forward to history.jsp in webapp ROOT (not in a subfolder)
        req.getRequestDispatcher("/history.jsp").forward(req, res);
    }
}
