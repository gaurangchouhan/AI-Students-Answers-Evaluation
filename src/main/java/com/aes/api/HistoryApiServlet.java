package com.aes.api;

import com.aes.dao.QuestionResultDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionResult;
import com.aes.model.Submission;

import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.*;

/**
 * HistoryApiServlet.java
 * ----------------------
 * REST API for evaluation history. Returns JSON list of submissions.
 *
 * Endpoints:
 *   GET /api/history          — all submissions for logged-in teacher
 *   GET /api/history/{id}     — single submission with full question breakdown
 *
 * Response: { "success": true, "data": [ ...submissions with questionResults ] }
 *
 * Connected to: React src/api/history.js, React pages/History.jsx
 */
@WebServlet("/api/history/*")
public class HistoryApiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final SubmissionDAO     submissionDAO     = new SubmissionDAO();
    private final QuestionResultDAO questionResultDAO = new QuestionResultDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        // Session guard
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            ApiResponse.unauthorized(res);
            return;
        }

        int    userId = (int) session.getAttribute("userId");
        String path   = req.getPathInfo(); // null or "/42"

        if (path != null && path.length() > 1) {
            // GET /api/history/42 — single submission
            handleSingleSubmission(req, res, userId, path);
        } else {
            // GET /api/history — all submissions
            handleAllSubmissions(res, userId);
        }
    }

    // ─────────────────────────────────────────────────────────────────

    /** Returns all submissions for this teacher with per-question results. */
    private void handleAllSubmissions(HttpServletResponse res, int userId)
            throws IOException {

        List<Submission> submissions = submissionDAO.getSubmissionsByStudent(userId);
        List<Map<String, Object>> result = new ArrayList<>();

        for (Submission s : submissions) {
            List<QuestionResult> qResults = questionResultDAO.getBySubmission(s.getId());
            result.add(buildSubmissionMap(s, qResults));
        }

        ApiResponse.ok(res, result);
    }

    // ─────────────────────────────────────────────────────────────────

    /** Returns a single submission by ID (with ownership check). */
    private void handleSingleSubmission(HttpServletRequest req,
                                        HttpServletResponse res,
                                        int userId, String path) throws IOException {
        try {
            int submissionId = Integer.parseInt(path.substring(1));
            Submission s = submissionDAO.getSubmissionById(submissionId, userId);

            if (s == null) {
                ApiResponse.forbidden(res);
                return;
            }

            List<QuestionResult> qResults = questionResultDAO.getBySubmission(s.getId());
            ApiResponse.ok(res, buildSubmissionMap(s, qResults));

        } catch (NumberFormatException e) {
            ApiResponse.badRequest(res, "Invalid submission ID.");
        }
    }

    // ─────────────────────────────────────────────────────────────────

    /** Maps a Submission + QuestionResults to a JSON-ready Map. */
    private Map<String, Object> buildSubmissionMap(Submission s,
                                                    List<QuestionResult> qResults) {
        Map<String, Object> sm = new LinkedHashMap<>();
        sm.put("id",              s.getId());
        sm.put("studentName",     s.getStudentName());
        sm.put("studentRollId",   s.getStudentRollId());
        sm.put("subject",         s.getQuestionId());
        sm.put("fileName",        s.getFileName());
        sm.put("score",           s.getScore());
        sm.put("feedback",        s.getFeedback());
        sm.put("pdfPageCount",    s.getPdfPageCount());
        sm.put("fileSizeKb",      s.getFileSizeKb());
        sm.put("uploadTime",      s.getUploadTime() != null
                                  ? s.getUploadTime().toString().substring(0, 16) : null);
        sm.put("hasAnswerPdf",    s.getAnswerPdfPath() != null);
        sm.put("hasQuestionPdf",  s.getQuestionPdfPath() != null);

        // Per-question breakdown
        List<Map<String, Object>> qList = new ArrayList<>();
        int totalMax = 0;
        for (QuestionResult qr : qResults) {
            Map<String, Object> qm = new LinkedHashMap<>();
            qm.put("questionNumber", qr.getQuestionNumber());
            qm.put("questionText",   qr.getQuestionText());
            qm.put("studentAnswer",  qr.getStudentAnswer());
            qm.put("marksObtained",  qr.getMarksObtained());
            qm.put("maxMarks",       qr.getMaxMarks());
            qm.put("feedback",       qr.getFeedback());
            totalMax += qr.getMaxMarks();
            qList.add(qm);
        }
        sm.put("questionResults", qList);
        sm.put("maxMarks",        totalMax);

        double pct = (totalMax > 0 && s.getScore() != null)
            ? Math.round((double) s.getScore() / totalMax * 1000.0) / 10.0 : 0;
        sm.put("percentage", pct);

        return sm;
    }
}

