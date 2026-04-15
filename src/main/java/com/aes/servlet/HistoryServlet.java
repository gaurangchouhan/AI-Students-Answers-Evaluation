package com.aes.servlet;

import com.aes.dao.SubmissionDAO;
import com.aes.model.Submission;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * HistoryServlet — FIXED filters.
 *
 * ROOT CAUSES fixed:
 * 1. Class filter: '4th sem "B"' must match case-insensitively + trimmed
 * 2. Subject filter: 'dsa' must match 'DSA' (case-insensitive)
 * 3. Student search: partial match on name AND roll ID
 *
 * history.jsp MUST be at: src/main/webapp/history.jsp (webapp ROOT)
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
        List<Submission> all = submissionDAO.getSubmissionsByStudent(teacherId);

        // Read and trim filter params
        String filterClass   = t(req.getParameter("class"));
        String filterSubject = t(req.getParameter("subject"));
        String filterStudent = t(req.getParameter("student"));

        System.out.println("[HistoryServlet] Filters → class='" + filterClass
            + "' subject='" + filterSubject
            + "' student='" + filterStudent + "'");
        System.out.println("[HistoryServlet] Total records: " + all.size());

        // Apply filters
        List<Submission> filtered = new ArrayList<Submission>();
        for (Submission s : all) {
            boolean keep = true;

            // Class filter — case-insensitive, trimmed
            if (!filterClass.isEmpty()) {
                String cls = s.getClassName() != null ? s.getClassName().trim() : "";
                if (!cls.equalsIgnoreCase(filterClass)) {
                    keep = false;
                }
            }

            // Subject filter — case-insensitive, trimmed
            if (keep && !filterSubject.isEmpty()) {
                String subj = s.getQuestionId() != null ? s.getQuestionId().trim() : "";
                if (!subj.equalsIgnoreCase(filterSubject)) {
                    keep = false;
                }
            }

            // Student search — case-insensitive contains on name OR roll ID
            if (keep && !filterStudent.isEmpty()) {
                String name = s.getStudentName()   != null ? s.getStudentName().toLowerCase()   : "";
                String roll = s.getStudentRollId() != null ? s.getStudentRollId().toLowerCase() : "";
                String q    = filterStudent.toLowerCase();
                if (!name.contains(q) && !roll.contains(q)) {
                    keep = false;
                }
            }

            if (keep) filtered.add(s);
        }

        System.out.println("[HistoryServlet] After filter: " + filtered.size() + " records");

        req.setAttribute("allSubmissions", all);
        req.setAttribute("submissions",    filtered);
        req.setAttribute("filterClass",    filterClass);
        req.setAttribute("filterSubject",  filterSubject);
        req.setAttribute("filterStudent",  filterStudent);

        // MUST forward to /history.jsp in webapp ROOT (not in jsp/ subfolder)
        req.getRequestDispatcher("/history.jsp").forward(req, res);
    }

    /** Trim and null-safe */
    private String t(String s) {
        return (s == null) ? "" : s.trim();
    }
}
