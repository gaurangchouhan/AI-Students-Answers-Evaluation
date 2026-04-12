package com.aes.servlet;

import com.aes.dao.SubmissionDAO;
import com.aes.model.Submission;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.nio.file.Files;

/**
 * Serves stored PDF files securely.
 * Only the submission owner can access their PDFs.
 * URL: /viewpdf?id=SUBMISSION_ID&type=answer|question
 */
@WebServlet("/viewpdf")
public class PDFViewServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final SubmissionDAO submissionDAO = new SubmissionDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {

        // Security: session guard
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login.");
            return;
        }
        int userId = (int) session.getAttribute("userId");

        // Parse parameters
        String idParam   = req.getParameter("id");
        String typeParam = req.getParameter("type"); // "answer" or "question"
        if (idParam == null || idParam.isBlank()) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing id."); return;
        }

        int submissionId;
        try { submissionId = Integer.parseInt(idParam.trim()); }
        catch (NumberFormatException e) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid id."); return;
        }

        // Fetch with ownership check — security built into DAO
        Submission submission = submissionDAO.getSubmissionById(submissionId, userId);
        if (submission == null) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "Access denied."); return;
        }

        // Determine which PDF to serve
        String filePath = "question".equals(typeParam)
            ? submission.getQuestionPdfPath()
            : submission.getAnswerPdfPath();

        if (filePath == null || filePath.isBlank()) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, "PDF not found."); return;
        }

        File pdfFile = new File(filePath);
        if (!pdfFile.exists() || !pdfFile.isFile()) {
            res.sendError(HttpServletResponse.SC_NOT_FOUND, "PDF file missing from server."); return;
        }

        // Build a nice filename for download
        String studentSafe = submission.getStudentName() != null
            ? submission.getStudentName().replaceAll("[^a-zA-Z0-9_\\-]", "_")
            : "student";
        String dlName = "question".equals(typeParam)
            ? "question_paper_" + submissionId + ".pdf"
            : studentSafe + "_answer_" + submissionId + ".pdf";

        // Stream PDF to browser (inline = opens in browser tab)
        res.setContentType("application/pdf");
        res.setHeader("Content-Disposition", "inline; filename=\"" + dlName + "\"");
        res.setContentLengthLong(pdfFile.length());

        try (InputStream in   = Files.newInputStream(pdfFile.toPath());
             OutputStream out = res.getOutputStream()) {
            byte[] buf = new byte[8192];
            int    read;
            while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
        }
    }
}
