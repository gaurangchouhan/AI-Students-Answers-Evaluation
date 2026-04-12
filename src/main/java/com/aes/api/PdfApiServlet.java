package com.aes.api;

import com.aes.dao.SubmissionDAO;
import com.aes.model.Submission;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.nio.file.Files;

/**
 * PdfApiServlet.java
 * ------------------
 * REST API for serving stored PDF files securely.
 * URL: GET /api/pdf?id=42&type=answer   → streams answer PDF
 *      GET /api/pdf?id=42&type=question → streams question paper PDF
 *
 * Security:
 *   - Session check
 *   - Ownership check (WHERE id=? AND student_id=?) via DAO
 *   - Streamed in 8KB chunks
 *
 * Connected to: React src/api/pdf.js, React pages/History.jsx (View PDF button)
 */
@WebServlet("/api/pdf")
public class PdfApiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final SubmissionDAO submissionDAO = new SubmissionDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        // Session guard
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(401, "Not authenticated.");
            return;
        }

        int    userId    = (int) session.getAttribute("userId");
        String idParam   = req.getParameter("id");
        String typeParam = req.getParameter("type");

        if (idParam == null || idParam.isBlank()) {
            res.sendError(400, "Missing id parameter.");
            return;
        }

        int submissionId;
        try {
            submissionId = Integer.parseInt(idParam.trim());
        } catch (NumberFormatException e) {
            res.sendError(400, "Invalid id.");
            return;
        }

        // Ownership check — returns null if not owned by this user
        Submission s = submissionDAO.getSubmissionById(submissionId, userId);
        if (s == null) {
            res.sendError(403, "Access denied.");
            return;
        }

        String filePath = "question".equals(typeParam)
            ? s.getQuestionPdfPath()
            : s.getAnswerPdfPath();

        if (filePath == null || filePath.isBlank()) {
            res.sendError(404, "PDF not stored.");
            return;
        }

        File pdfFile = new File(filePath);
        if (!pdfFile.exists()) {
            res.sendError(404, "PDF file not found on server.");
            return;
        }

        String name = "question".equals(typeParam)
            ? "question_paper_" + submissionId + ".pdf"
            : (s.getStudentName() != null
                ? s.getStudentName().replace(" ", "_") + "_" + submissionId + ".pdf"
                : "answer_" + submissionId + ".pdf");

        res.setContentType("application/pdf");
        res.setHeader("Content-Disposition", "inline; filename=\"" + name + "\"");
        res.setContentLengthLong(pdfFile.length());

        // Stream in 8KB chunks
        try (InputStream  in  = Files.newInputStream(pdfFile.toPath());
             OutputStream out = res.getOutputStream()) {
            byte[] buf = new byte[8192];
            int    read;
            while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
        }
    }
}
