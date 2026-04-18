package com.aes.api;

import com.aes.dao.QuestionResultDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionConfig;
import com.aes.model.QuestionResult;
import com.aes.model.Submission;
import com.aes.service.GeminiService;
import com.aes.service.PDFService;
import com.google.gson.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * UploadApiServlet.java
 * ---------------------
 * REST API for uploading and evaluating answer sheets.
 * Returns JSON instead of redirecting to JSP.
 *
 * Endpoint:
 *   POST /api/upload  — multipart form with files + question group config
 *
 * Form fields:
 *   studentName       — student's full name
 *   studentRollId     — college/roll ID
 *   subject           — subject name
 *   questionDataJson  — JSON: [{"fromQ":1,"toQ":5,"marksEach":2}]
 *   questionPaper     — PDF file (question paper)
 *   answerFile        — PDF file (answer sheet)
 *
 * Response: { "success": true, "data": { score, maxMarks, percentage,
 *              subject, studentName, rollId, questionResults: [...] } }
 *
 * Connected to: React src/api/upload.js, React pages/Upload.jsx, React pages/Result.jsx
 */
@WebServlet("/api/upload")
@MultipartConfig(
    fileSizeThreshold = 1024 * 1024,
    maxFileSize       = 20 * 1024 * 1024,
    maxRequestSize    = 50 * 1024 * 1024
)
public class UploadApiServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final PDFService        pdfService        = new PDFService();
    private final GeminiService     geminiService     = new GeminiService();
    private final SubmissionDAO     submissionDAO     = new SubmissionDAO();
    private final QuestionResultDAO questionResultDAO = new QuestionResultDAO();

    private static final String UPLOAD_DIR = "uploads";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        // Session guard
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            ApiResponse.unauthorized(res);
            return;
        }

        int userId = (int) session.getAttribute("userId");

        // Read form fields
        String studentName   = sanitize(req.getParameter("studentName"));
        String studentRollId = sanitize(req.getParameter("studentRollId"));
        String subject       = sanitize(req.getParameter("subject"));
        String questionJson  = req.getParameter("questionDataJson");

        // Validate question config
        if (questionJson == null || questionJson.isBlank()) {
            ApiResponse.badRequest(res, "Question configuration is required.");
            return;
        }

        List<QuestionConfig> questions = parseQuestionGroups(questionJson);
        if (questions.isEmpty()) {
            ApiResponse.badRequest(res, "Invalid question groups. Check your input.");
            return;
        }

        // Setup upload directory
        String uploadPath = getServletContext().getRealPath("") + File.separator + UPLOAD_DIR;
        new File(uploadPath).mkdirs();

        // Save question paper PDF
        Part   paperPart = req.getPart("questionPaper");
        String paperFile = userId + "_paper_" + System.currentTimeMillis() + ".pdf";
        paperPart.write(uploadPath + File.separator + paperFile);

        // Save answer sheet PDF
        Part   answerPart = req.getPart("answerFile");
        String answerFile = userId + "_answer_" + System.currentTimeMillis() + ".pdf";
        answerPart.write(uploadPath + File.separator + answerFile);

        // Get file metadata
        File answerFileObj = new File(uploadPath + File.separator + answerFile);
        int  fileSizeKb    = (int) (answerFileObj.length() / 1024);
        int  pageCount     = 1;

        try (PDDocument doc = Loader.loadPDF(answerFileObj)) {
            pageCount = doc.getNumberOfPages();
        } catch (Exception e) {
            System.err.println("[UploadApiServlet] Could not count pages: " + e.getMessage());
        }

        // Extract text from all pages
        String answerContent = pdfService.extractText(answerFileObj);
        if (answerContent == null || answerContent.isBlank()) {
            ApiResponse.error(res, 422, "Could not extract text from PDF. Try another file.");
            return;
        }

        // Calculate total max marks
        int totalMaxMarks = questions.stream().mapToInt(QuestionConfig::getMaxMarks).sum();

        // Save submission to DB
        Submission submission = new Submission();
        submission.setStudentId(userId);
        submission.setStudentName(studentName);
        submission.setStudentRollId(studentRollId);
        submission.setQuestionId(subject);
        submission.setFileName(answerFile);
        submission.setAnswerPdfPath(uploadPath + File.separator + answerFile);
        submission.setQuestionPdfPath(uploadPath + File.separator + paperFile);
        submission.setPdfPageCount(pageCount);
        submission.setFileSizeKb(fileSizeKb);
        submission.setExtractedText(
            answerContent.startsWith("MULTIPAGE_IMAGES:")
                ? "[Handwritten — " + pageCount + " pages]"
                : answerContent.substring(0, Math.min(500, answerContent.length()))
        );

        int submissionId = submissionDAO.saveSubmission(submission);
        if (submissionId < 0) {
            ApiResponse.serverError(res, "Failed to save submission to database.");
            return;
        }

        // AI evaluation — all questions, all pages
        List<QuestionResult> results = geminiService.evaluateAll(questions, answerContent, null);

        // Calculate total obtained
        int totalObtained = results.stream().mapToInt(QuestionResult::getMarksObtained).sum();

        // Save per-question results
        questionResultDAO.saveAll(submissionId, results);

        // Update submission total
        String feedback = totalObtained + "/" + totalMaxMarks + " marks";
        Boolean isPass = totalObtained >= (totalMaxMarks * 0.4);

        submissionDAO.updateEvaluationResult(
        	    submissionId,
        	    totalObtained,
        	    totalMaxMarks,
        	    feedback,
        	    isPass
        		);

        // Build response data
        double percentage = totalMaxMarks > 0
            ? Math.round((double) totalObtained / totalMaxMarks * 1000.0) / 10.0 : 0;

        List<Map<String, Object>> qrList = new ArrayList<>();
        for (QuestionResult qr : results) {
            Map<String, Object> qm = new LinkedHashMap<>();
            qm.put("questionNumber", qr.getQuestionNumber());
            qm.put("questionText",   qr.getQuestionText());
            qm.put("studentAnswer",  qr.getStudentAnswer());
            qm.put("marksObtained",  qr.getMarksObtained());
            qm.put("maxMarks",       qr.getMaxMarks());
            qm.put("feedback",       qr.getFeedback());
            qrList.add(qm);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("submissionId",    submissionId);
        data.put("score",           totalObtained);
        data.put("maxMarks",        totalMaxMarks);
        data.put("percentage",      percentage);
        data.put("subject",         subject);
        data.put("studentName",     studentName);
        data.put("studentRollId",   studentRollId);
        data.put("pageCount",       pageCount);
        data.put("questionResults", qrList);

        ApiResponse.ok(res, data, "Evaluation complete.");
    }

    private List<QuestionConfig> parseQuestionGroups(String json) {
        List<QuestionConfig> list = new ArrayList<>();
        try {
            JsonArray groups = JsonParser.parseString(json).getAsJsonArray();
            for (JsonElement el : groups) {
                JsonObject g     = el.getAsJsonObject();
                int fromQ        = g.get("fromQ").getAsInt();
                int toQ          = g.get("toQ").getAsInt();
                int marksEach    = g.get("marksEach").getAsInt();
                for (int q = fromQ; q <= toQ; q++) {
                    list.add(new QuestionConfig(q, "Question " + q, marksEach));
                }
            }
        } catch (Exception e) {
            System.err.println("[UploadApiServlet] JSON parse error: " + e.getMessage());
        }
        return list;
    }

    private String sanitize(String input) {
        if (input == null) return "";
        return input.trim()
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;");
    }
}

