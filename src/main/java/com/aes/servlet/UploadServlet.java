package com.aes.servlet;

import com.aes.dao.QuestionGroupDAO;
import com.aes.dao.QuestionResultDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionConfig;
import com.aes.model.QuestionGroup;
import com.aes.model.QuestionResult;
import com.aes.model.Submission;
import com.aes.service.GeminiService;
import com.aes.service.PDFService;
import com.google.gson.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.RandomAccessReadBufferedFile;
import org.apache.pdfbox.pdmodel.PDDocument;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@WebServlet("/upload")
@MultipartConfig(
    fileSizeThreshold = 1024 * 1024,
    maxFileSize       = 200 * 1024 * 1024,  // 200 MB per file (large PDFs)
    maxRequestSize    = 450 * 1024 * 1024   // 450 MB total
)
public class UploadServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final PDFService        pdfService    = new PDFService();
    private final GeminiService     geminiService = new GeminiService();
    private final SubmissionDAO     subDAO        = new SubmissionDAO();
    private final QuestionResultDAO qrDAO         = new QuestionResultDAO();
    private final QuestionGroupDAO  qgDAO         = new QuestionGroupDAO();

    private static final String UPLOAD_DIR = "uploads";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendRedirect(req.getContextPath() + "/login.html"); return;
        }
        int userId = (int) session.getAttribute("userId");

        // Form fields
        String studentName   = sanitize(req.getParameter("studentName"));
        String studentRollId = sanitize(req.getParameter("studentRollId"));
        String className     = sanitize(req.getParameter("className"));
        String subject       = sanitize(req.getParameter("subject"));
        String questionJson  = req.getParameter("questionDataJson");
        String optionalRule  = sanitize(req.getParameter("optionalRule"));
        String passingStr    = req.getParameter("passingMarks");

        System.out.println("[UploadServlet] Student: '" + studentName + "' / '" + studentRollId + "'");
        System.out.println("[UploadServlet] Class: " + className + " | Subject: " + subject);
        System.out.println("[UploadServlet] Optional rule: '" + optionalRule + "'");

        if (questionJson == null || questionJson.isBlank()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=noquestions"); return;
        }

        // Parse questions — supports decimal marks (2.5)
        List<QuestionConfig> questions = parseQuestions(questionJson);
        if (questions.isEmpty()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=noquestions"); return;
        }
        System.out.println("[UploadServlet] Questions: " + questions.size());
        // Log marks for debugging
        for (QuestionConfig q : questions) {
            System.out.println("[UploadServlet]   Q" + q.getQuestionNumber()
                + " [" + q.getMaxMarksDouble() + " marks]: " + q.getQuestionText());
        }

        int passingMarks = 0;
        try { passingMarks = Integer.parseInt(passingStr != null ? passingStr.trim() : "0"); }
        catch (NumberFormatException ignored) {}

        // Upload directory
        String uploadPath = getServletContext().getRealPath("") + File.separator + UPLOAD_DIR;
        new File(uploadPath).mkdirs();

        // Save PDFs
        Part   paperPart = req.getPart("questionPaper");
        String paperFile = userId + "_paper_" + System.currentTimeMillis() + ".pdf";
        String paperPath = uploadPath + File.separator + paperFile;
        paperPart.write(paperPath);
        System.out.println("[UploadServlet] Question paper: " + (new File(paperPath).length() / 1024) + " KB");

        Part   answerPart = req.getPart("answerFile");
        String answerFile = userId + "_answer_" + System.currentTimeMillis() + ".pdf";
        String answerPath = uploadPath + File.separator + answerFile;
        answerPart.write(answerPath);
        System.out.println("[UploadServlet] Answer sheet: " + (new File(answerPath).length() / 1024) + " KB");

        // PDF metadata
        File answerObj  = new File(answerPath);
        int  fileSizeKb = (int) (answerObj.length() / 1024);
        int  pageCount  = 1;
        try (PDDocument doc = Loader.loadPDF(new RandomAccessReadBufferedFile(answerObj))) {
            pageCount = doc.getNumberOfPages();
        } catch (Exception e) {
            System.err.println("[UploadServlet] Page count error: " + e.getMessage());
        }
        System.out.println("[UploadServlet] Answer: " + pageCount + " pages, " + fileSizeKb + " KB");

        // Extract content — PDFService handles batching for large PDFs
        String answerContent = pdfService.extractText(answerObj);
        if (answerContent == null || answerContent.isBlank()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=emptypdf"); return;
        }

        // Total max marks (sum of all questions, including decimal)
        double totalMaxMarks = questions.stream().mapToDouble(QuestionConfig::getMaxMarksDouble).sum();

        // Save submission
        Submission sub = new Submission();
        sub.setStudentId(userId);
        sub.setStudentName(studentName.isBlank() ? "Unknown Student" : studentName);
        sub.setStudentRollId(studentRollId);
        sub.setClassName(className);
        sub.setQuestionId(subject);
        sub.setFileName(answerFile);
        sub.setAnswerPdfPath(answerPath);
        sub.setQuestionPdfPath(paperPath);
        sub.setPdfPageCount(pageCount);
        sub.setFileSizeKb(fileSizeKb);
        sub.setOptionalRule(optionalRule);
        sub.setPassingMarks(passingMarks);
        sub.setExtractedText(
            answerContent.startsWith("MULTIPAGE_IMAGES:")
                ? "[Handwritten — " + pageCount + " page(s) — Vision AI]"
                : answerContent.substring(0, Math.min(1000, answerContent.length()))
        );

        int submissionId = subDAO.saveSubmission(sub);
        if (submissionId < 0) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=db"); return;
        }

        // Save question groups
        List<QuestionGroup> groups = buildGroups(questions);
        qgDAO.saveAll(submissionId, groups);

        // AI evaluation
        String optForAI = (optionalRule != null && !optionalRule.isBlank()) ? optionalRule : null;
        List<QuestionResult> results = geminiService.evaluateAll(questions, answerContent, optForAI);

        // Calculate CORRECT score — use double for decimal marks
        double totalObtained = results.stream().mapToDouble(QuestionResult::getMarksObtainedDouble).sum();

        // Denominator: if optional rule, use attempted questions only
        double displayMaxMarks = totalMaxMarks;
        int    attemptedCount  = questions.size();

        if (optForAI != null && !results.isEmpty()) {
            int    attMaxFromResults = results.get(0).getAttemptedMaxMarks();
            int    attCount         = results.get(0).getAttemptedCount();

            if (attMaxFromResults > 0) {
                displayMaxMarks = attMaxFromResults;
                attemptedCount  = attCount;
            } else {
                // Fallback: count from results
                displayMaxMarks = results.stream()
                    .filter(r -> !r.isNotAttempted())
                    .mapToDouble(QuestionResult::getMaxMarksDouble)
                    .sum();
                attemptedCount = (int) results.stream()
                    .filter(r -> !r.isNotAttempted()).count();
                if (displayMaxMarks == 0) displayMaxMarks = totalMaxMarks;
            }
        }

        boolean isPassing = passingMarks > 0 && totalObtained >= passingMarks;

        System.out.println("[UploadServlet] Score: " + totalObtained + "/" + displayMaxMarks
            + " (attempted " + attemptedCount + " questions)"
            + (passingMarks > 0 ? " | Pass: " + passingMarks + " | " + (isPassing ? "PASS" : "FAIL") : ""));

        // Save per-question results
        qrDAO.saveAll(submissionId, results);

        // Update submission with score (round to nearest int for DB)
        int scoreInt      = (int) Math.round(totalObtained);
        int displayMaxInt = (int) Math.round(displayMaxMarks);
        String fbText = scoreInt + "/" + displayMaxInt + " marks"
            + (passingMarks > 0 ? " | " + (isPassing ? "PASS" : "FAIL") : "");
        subDAO.updateEvaluationResult(submissionId, scoreInt, displayMaxInt, fbText, isPassing);

        // Session for result page
        session.setAttribute("lastScore",         scoreInt);
        session.setAttribute("lastScoreDouble",   totalObtained);
        session.setAttribute("lastMaxMarks",       displayMaxInt);
        session.setAttribute("lastMaxDouble",      displayMaxMarks);
        session.setAttribute("lastTotalMaxMarks",  (int) Math.round(totalMaxMarks));
        session.setAttribute("lastSubject",        subject);
        session.setAttribute("lastStudentName",    studentName);
        session.setAttribute("lastRollId",         studentRollId);
        session.setAttribute("lastClassName",      className);
        session.setAttribute("lastOptRule",        optForAI);
        session.setAttribute("lastPassingMarks",   passingMarks);
        session.setAttribute("lastIsPassing",      isPassing);
        session.setAttribute("questionResults",    results);

        res.sendRedirect(req.getContextPath() + "/result.jsp");
    }

    /**
     * Parses question JSON — supports BOTH decimal marks (2.5) and integer marks.
     * Format: [{qNum:1, qText:"...", marks:2.5}, ...]
     */
    private List<QuestionConfig> parseQuestions(String json) {
        List<QuestionConfig> list = new ArrayList<>();
        try {
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            int num = 1;
            for (JsonElement el : arr) {
                JsonObject o = el.getAsJsonObject();
                if (o.has("qText")) {
                    // New format — individual question with text
                    int    qNum  = o.has("qNum")  ? o.get("qNum").getAsInt()    : num;
                    String qText = o.get("qText").getAsString();
                    // FIXED: parse as double to support 2.5 marks
                    double marks = 1.0;
                    if (o.has("marks")) {
                        try { marks = o.get("marks").getAsDouble(); }
                        catch (Exception e) { marks = 1.0; }
                    }
                    list.add(new QuestionConfig(qNum, qText, marks));
                    num++;
                } else if (o.has("fromQ")) {
                    // Old group format
                    int    fromQ     = o.get("fromQ").getAsInt();
                    int    toQ       = o.get("toQ").getAsInt();
                    double marksEach = o.has("marksEach") ? o.get("marksEach").getAsDouble() : 1.0;
                    for (int q = fromQ; q <= toQ; q++) {
                        list.add(new QuestionConfig(q, "Question " + q, marksEach));
                    }
                    num = toQ + 1;
                }
            }
        } catch (Exception e) {
            System.err.println("[UploadServlet] Question parse error: " + e.getMessage());
        }
        return list;
    }

    private List<QuestionGroup> buildGroups(List<QuestionConfig> questions) {
        List<QuestionGroup> groups = new ArrayList<>();
        if (questions.isEmpty()) return groups;
        QuestionGroup g = new QuestionGroup();
        g.setFromQ(questions.get(0).getQuestionNumber());
        g.setToQ(questions.get(questions.size()-1).getQuestionNumber());
        g.setMarksEach(questions.get(0).getMaxMarks());
        g.setGroupLabel("Main");
        groups.add(g);
        return groups;
    }

    private String sanitize(String s) {
        if (s == null) return "";
        return s.trim()
            .replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
            .replace("\"","&quot;").replace("'","&#x27;");
    }
}
