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
    fileSizeThreshold = 1024 * 1024,          // 1 MB — write to disk above this
    maxFileSize       = 100 * 1024 * 1024,    // 100 MB per file (large handwritten PDFs)
    maxRequestSize    = 220 * 1024 * 1024     // 220 MB total request
)
public class UploadServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final PDFService        pdfService        = new PDFService();
    private final GeminiService     geminiService     = new GeminiService();
    private final SubmissionDAO     submissionDAO     = new SubmissionDAO();
    private final QuestionResultDAO questionResultDAO = new QuestionResultDAO();
    private final QuestionGroupDAO  questionGroupDAO  = new QuestionGroupDAO();

    private static final String UPLOAD_DIR = "uploads";

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse res)
            throws ServletException, IOException {

        req.setCharacterEncoding("UTF-8");

        // 1. Session guard
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendRedirect(req.getContextPath() + "/login.html"); return;
        }
        int userId = (int) session.getAttribute("userId");

        // 2. Form fields — studentName is now OPTIONAL
        String studentName   = sanitize(req.getParameter("studentName"));   // may be empty
        String studentRollId = sanitize(req.getParameter("studentRollId")); // may be empty
        String className     = sanitize(req.getParameter("className"));      // NEW: class
        String subject       = sanitize(req.getParameter("subject"));
        String questionJson  = req.getParameter("questionDataJson");
        String optionalRule  = sanitize(req.getParameter("optionalRule"));
        String passingMarksStr = req.getParameter("passingMarks");          // NEW

        System.out.println("[UploadServlet] Student: '" + studentName + "' / '" + studentRollId + "'");
        System.out.println("[UploadServlet] Class: " + className + " | Subject: " + subject);
        System.out.println("[UploadServlet] Optional rule: " + optionalRule);

        // 3. Parse question groups
        if (questionJson == null || questionJson.isBlank()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=noquestions"); return;
        }
        List<QuestionGroup>  rawGroups = parseGroupsRaw(questionJson);
        List<QuestionConfig> questions = expandToFlat(rawGroups);
        if (questions.isEmpty()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=noquestions"); return;
        }
        System.out.println("[UploadServlet] Questions: " + questions.size());

        // 4. Setup upload directory
        String uploadPath = getServletContext().getRealPath("") + File.separator + UPLOAD_DIR;
        new File(uploadPath).mkdirs();

        // 5. Save files
        Part   paperPart = req.getPart("questionPaper");
        String paperFile = userId + "_paper_" + System.currentTimeMillis() + ".pdf";
        String paperPath = uploadPath + File.separator + paperFile;
        paperPart.write(paperPath);
        System.out.println("[UploadServlet] Question paper saved: " + (new File(paperPath).length() / 1024) + " KB");

        Part   answerPart = req.getPart("answerFile");
        String answerFile = userId + "_answer_" + System.currentTimeMillis() + ".pdf";
        String answerPath = uploadPath + File.separator + answerFile;
        answerPart.write(answerPath);
        System.out.println("[UploadServlet] Answer sheet saved: " + (new File(answerPath).length() / 1024) + " KB");

        // 6. PDF metadata
        File answerObj  = new File(answerPath);
        int  fileSizeKb = (int) (answerObj.length() / 1024);
        int  pageCount  = 1;
        try (PDDocument doc = Loader.loadPDF(new RandomAccessReadBufferedFile(answerObj))) {
            pageCount = doc.getNumberOfPages();
        } catch (Exception e) {
            System.err.println("[UploadServlet] Could not count pages: " + e.getMessage());
        }
        System.out.println("[UploadServlet] Answer sheet: " + pageCount + " pages, " + fileSizeKb + " KB");

        // 7. Extract all pages
        String answerContent = pdfService.extractText(answerObj);
        if (answerContent == null || answerContent.isBlank()) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=emptypdf"); return;
        }

        // 8. Calculate totals
        int totalMaxMarks = questions.stream().mapToInt(QuestionConfig::getMaxMarks).sum();
        int passingMarks  = 0;
        try { passingMarks = Integer.parseInt(passingMarksStr != null ? passingMarksStr.trim() : "0"); }
        catch (NumberFormatException ignored) {}

        // 9. Save submission to DB
        Submission submission = new Submission();
        submission.setStudentId(userId);
        submission.setStudentName(studentName.isBlank() ? "Unknown Student" : studentName);
        submission.setStudentRollId(studentRollId);
        submission.setClassName(className);
        submission.setQuestionId(subject);
        submission.setFileName(answerFile);
        submission.setAnswerPdfPath(answerPath);
        submission.setQuestionPdfPath(paperPath);
        submission.setPdfPageCount(pageCount);
        submission.setFileSizeKb(fileSizeKb);
        submission.setOptionalRule(optionalRule);
        submission.setPassingMarks(passingMarks);
        submission.setExtractedText(
            answerContent.startsWith("MULTIPAGE_IMAGES:")
                ? "[Handwritten — " + pageCount + " pages — Vision AI]"
                : answerContent.substring(0, Math.min(1000, answerContent.length()))
        );

        int submissionId = submissionDAO.saveSubmission(submission);
        if (submissionId < 0) {
            res.sendRedirect(req.getContextPath() + "/upload.html?error=db"); return;
        }

        // 10. Save question groups
        questionGroupDAO.saveAll(submissionId, rawGroups);

        // 11. AI evaluation
        String optRuleForAI = (optionalRule != null && !optionalRule.isBlank()) ? optionalRule : null;
        List<QuestionResult> results = geminiService.evaluateAll(questions, answerContent, optRuleForAI);

        // 12. Calculate CORRECT score and denominator
        int totalObtained = results.stream().mapToInt(QuestionResult::getMarksObtained).sum();

        // ── KEY FIX: If optional rule, denominator = attempted questions only ──
        int displayMaxMarks = totalMaxMarks;
        int attemptedCount  = questions.size();
        if (optRuleForAI != null) {
            int attMaxFromResults = results.isEmpty() ? -1 : results.get(0).getAttemptedMaxMarks();
            if (attMaxFromResults > 0) {
                displayMaxMarks = attMaxFromResults;
                attemptedCount  = results.isEmpty() ? 0 : results.get(0).getAttemptedCount();
            } else {
                // Fallback: count manually from results
                displayMaxMarks = results.stream()
                    .filter(r -> !r.isNotAttempted())
                    .mapToInt(QuestionResult::getMaxMarks)
                    .sum();
                attemptedCount = (int) results.stream().filter(r -> !r.isNotAttempted()).count();
            }
        }

        boolean isPassing = passingMarks > 0 && totalObtained >= passingMarks;
        System.out.println("[UploadServlet] Score: " + totalObtained + "/" + displayMaxMarks
            + " (attempted " + attemptedCount + " questions)"
            + (passingMarks > 0 ? " | Pass threshold: " + passingMarks + " | " + (isPassing ? "PASS" : "FAIL") : ""));

        // 13. Save per-question results
        questionResultDAO.saveAll(submissionId, results);

        // 14. Update submission total
        String fbText = totalObtained + "/" + displayMaxMarks + " marks"
            + (passingMarks > 0 ? " | " + (isPassing ? "PASS" : "FAIL") : "");
        submissionDAO.updateEvaluationResult(
        	    submissionId,
        	    totalObtained,
        	    displayMaxMarks,
        	    fbText,
        	    isPassing
        	);

        // 15. Session → result page
        session.setAttribute("lastScore",           totalObtained);
        session.setAttribute("lastMaxMarks",        displayMaxMarks);  // FIXED denominator
        session.setAttribute("lastTotalMaxMarks",   totalMaxMarks);    // total paper marks
        session.setAttribute("lastSubject",         subject);
        session.setAttribute("lastStudentName",     studentName);
        session.setAttribute("lastRollId",          studentRollId);
        session.setAttribute("lastClassName",       className);
        session.setAttribute("lastOptRule",         optRuleForAI);
        session.setAttribute("lastPassingMarks",    passingMarks);
        session.setAttribute("lastIsPassing",       isPassing);
        session.setAttribute("questionResults",     results);

        res.sendRedirect(req.getContextPath() + "/result.jsp");
    }

    private List<QuestionGroup> parseGroupsRaw(String json) {
        List<QuestionGroup> list = new ArrayList<>();
        try {
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            int idx = 1;
            for (JsonElement el : arr) {
                JsonObject g = el.getAsJsonObject();
                QuestionGroup qg = new QuestionGroup();
                qg.setFromQ(g.get("fromQ").getAsInt());
                qg.setToQ(g.get("toQ").getAsInt());
                qg.setMarksEach(g.get("marksEach").getAsInt());
                // Optional rule per group (for multi-section papers)
                if (g.has("optRule") && !g.get("optRule").isJsonNull())
                    qg.setOptionalRule(g.get("optRule").getAsString());
                qg.setGroupLabel("Group " + idx++);
                list.add(qg);
            }
        } catch (Exception e) {
            System.err.println("[UploadServlet] Group parse error: " + e.getMessage());
        }
        return list;
    }

    private List<QuestionConfig> expandToFlat(List<QuestionGroup> groups) {
        List<QuestionConfig> flat = new ArrayList<>();
        for (QuestionGroup g : groups)
            for (int q = g.getFromQ(); q <= g.getToQ(); q++)
                flat.add(new QuestionConfig(q, "Question " + q, g.getMarksEach()));
        return flat;
    }

    private String sanitize(String s) {
        if (s == null) return "";
        return s.trim().replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
                .replace("\"","&quot;").replace("'","&#x27;");
    }
}
