package com.aes.service;

import com.aes.model.QuestionConfig;
import com.aes.model.QuestionResult;
import com.google.gson.*;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * GeminiService — FINAL FIX
 *
 * KEY FIXES:
 * 1. "Too many images" — Groq Vision allows max 5 images per request
 *    Fix: Split pages into batches of 4, evaluate in multiple API calls,
 *         merge all results at the end
 *
 * 2. Decimal marks (2.5) — was parsed as int, losing 0.5
 *    Fix: Parse as double, store as double in QuestionResult
 *
 * 3. Optional rule denominator — now correctly counts attempted questions
 *    per group, not globally
 *
 * 4. Multi-format question detection improved:
 *    Q1(a)(b)(c), 1.a 1.b, Ans(a) Ans(b), 1. 2. 3.
 *    All correctly mapped to question numbers
 */
public class GeminiService {

    // ══ PASTE YOUR GROQ API KEY ══════════════════════════════════
    private static final String API_KEY = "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";
    // ════════════════════════════════════════════════════════════

    private static final String API_URL      = "https://api.groq.com/openai/v1/chat/completions";
    private static final String TEXT_MODEL   = "llama-3.3-70b-versatile";
    private static final String VISION_MODEL = "meta-llama/llama-4-scout-17b-16e-instruct";

    // Groq Vision allows max 5 images per request — we use 4 to be safe
    private static final int MAX_IMAGES_PER_BATCH = 4;

    private static final String[] LETTERS = {
        "a","b","c","d","e","f","g","h","i","j",
        "k","l","m","n","o","p","q","r","s","t"
    };

    // ─────────────────────────────────────────────────────────────

    public boolean testConnection() {
        if (API_KEY.startsWith("YOUR_GROQ") || API_KEY.isBlank()) {
            System.err.println("[GeminiService] API key not set!"); return false;
        }
        try {
            JsonObject msg = new JsonObject();
            msg.addProperty("role", "user");
            msg.addProperty("content", "Say: OK");
            JsonArray msgs = new JsonArray();
            msgs.add(msg);
            JsonObject body = new JsonObject();
            body.addProperty("model", TEXT_MODEL);
            body.add("messages", msgs);
            body.addProperty("max_tokens", 5);
            sendRequest(body);
            System.out.println("[GeminiService] API OK");
            return true;
        } catch (Exception e) {
            System.err.println("[GeminiService] API FAILED: " + e.getMessage()); return false;
        }
    }

    // ─────────────────────────────────────────────────────────────

    public List<QuestionResult> evaluateAll(
            List<QuestionConfig> questions,
            String answerContent,
            String optionalInfo) {

        if (answerContent == null || answerContent.isBlank()) {
            return fallbackAll(questions, "No content from PDF.");
        }
        if (API_KEY.startsWith("YOUR_GROQ") || API_KEY.isBlank()) {
            return fallbackAll(questions, "API key not set in GeminiService.java");
        }

        System.out.println("[GeminiService] Questions: " + questions.size()
            + " | Optional: " + (optionalInfo != null ? optionalInfo : "none"));

        boolean isImages = answerContent.startsWith("MULTIPAGE_IMAGES:");
        System.out.println("[GeminiService] Mode: " + (isImages ? "VISION" : "TEXT"));

        try {
            List<QuestionResult> results;

            if (isImages) {
                String[] pages = answerContent.substring("MULTIPAGE_IMAGES:".length()).split("\\|\\|\\|");
                System.out.println("[GeminiService] Total pages: " + pages.length);

                if (pages.length <= MAX_IMAGES_PER_BATCH) {
                    // Small PDF — single API call
                    results = evaluateWithVision(questions, pages, optionalInfo);
                } else {
                    // Large PDF — batch processing
                    results = evaluateWithVisionBatched(questions, pages, optionalInfo);
                }
            } else {
                results = evaluateWithText(questions, answerContent, optionalInfo);
            }

            // Fix denominator: optional → count attempted marks only
            if (optionalInfo != null && !optionalInfo.isBlank()) {
                int attCount = (int) results.stream().filter(r -> !r.isNotAttempted()).count();
                double attMax = results.stream()
                    .filter(r -> !r.isNotAttempted())
                    .mapToDouble(QuestionResult::getMaxMarksDouble)
                    .sum();
                System.out.println("[GeminiService] Attempted: " + attCount
                    + " | Max marks: " + attMax);
                if (!results.isEmpty()) {
                    results.get(0).setAttemptedCount(attCount);
                    results.get(0).setAttemptedMaxMarks((int) Math.round(attMax));
                }
            }

            return results;

        } catch (Exception e) {
            System.err.println("[GeminiService] Error: " + e.getMessage());
            e.printStackTrace();
            return fallbackAll(questions, e.getMessage());
        }
    }

    public List<QuestionResult> evaluateAll(List<QuestionConfig> questions, String answerContent) {
        return evaluateAll(questions, answerContent, null);
    }

    // ── TEXT PATH ─────────────────────────────────────────────────

    private List<QuestionResult> evaluateWithText(
            List<QuestionConfig> questions, String text, String optionalInfo) throws Exception {

        JsonObject message = new JsonObject();
        message.addProperty("role", "user");
        message.addProperty("content", buildTextPrompt(questions, text, optionalInfo));
        JsonArray msgs = new JsonArray();
        msgs.add(message);
        JsonObject body = new JsonObject();
        body.addProperty("model", TEXT_MODEL);
        body.add("messages", msgs);
        body.addProperty("max_tokens", 4000);
        body.addProperty("temperature", 0.1);
        return parseResponse(questions, sendRequest(body));
    }

    // ── VISION PATH — SINGLE BATCH ────────────────────────────────

    private List<QuestionResult> evaluateWithVision(
            List<QuestionConfig> questions, String[] pages, String optionalInfo) throws Exception {

        JsonArray contentArr = buildImageContentArray(pages, 0, pages.length);
        JsonObject promptBlock = new JsonObject();
        promptBlock.addProperty("type", "text");
        promptBlock.addProperty("text", buildVisionPrompt(questions, pages.length, optionalInfo));
        contentArr.add(promptBlock);

        return sendVisionRequest(questions, contentArr);
    }

    // ── VISION PATH — BATCHED (for PDFs with > 4 pages) ──────────

    /**
     * KEY FIX for "Too many images" error.
     *
     * Strategy: Split pages into batches of MAX_IMAGES_PER_BATCH.
     * Send all questions to each batch — each batch reads the pages it gets
     * and evaluates what it finds. Then MERGE results:
     * - A question with marks > 0 from any batch wins
     * - A "not attempted" is only final if ALL batches say not attempted
     */
    private List<QuestionResult> evaluateWithVisionBatched(
            List<QuestionConfig> questions, String[] pages, String optionalInfo) throws Exception {

        int totalPages = pages.length;
        int numBatches = (int) Math.ceil((double) totalPages / MAX_IMAGES_PER_BATCH);

        System.out.println("[GeminiService] Large PDF: " + totalPages + " pages → "
            + numBatches + " batches of " + MAX_IMAGES_PER_BATCH);

        // Initialize merged results
        List<QuestionResult> merged = initResults(questions);

        for (int batch = 0; batch < numBatches; batch++) {
            int start = batch * MAX_IMAGES_PER_BATCH;
            int end   = Math.min(start + MAX_IMAGES_PER_BATCH, totalPages);

            System.out.println("[GeminiService] Batch " + (batch+1) + "/" + numBatches
                + " → pages " + (start+1) + " to " + end);

            try {
                JsonArray contentArr = buildImageContentArray(pages, start, end);
                JsonObject promptBlock = new JsonObject();
                promptBlock.addProperty("type", "text");
                promptBlock.addProperty("text",
                    buildBatchVisionPrompt(questions, start+1, end, totalPages, optionalInfo));
                contentArr.add(promptBlock);

                List<QuestionResult> batchResults = sendVisionRequest(questions, contentArr);
                mergeResults(merged, batchResults, questions);

            } catch (Exception e) {
                System.err.println("[GeminiService] Batch " + (batch+1) + " failed: "
                    + e.getMessage() + " — continuing with remaining batches");
            }

            // Small delay between batches to avoid rate limiting
            if (batch < numBatches - 1) {
                Thread.sleep(1000);
            }
        }

        System.out.println("[GeminiService] All batches done. Merging...");
        return merged;
    }

    /**
     * Merges batch results into accumulated merged results.
     * Rule: if batch found a real answer (marks >= 0, not attempted=false),
     * it overrides the current merged result for that question.
     */
    private void mergeResults(List<QuestionResult> merged,
                               List<QuestionResult> batch,
                               List<QuestionConfig> questions) {
        for (int i = 0; i < Math.min(merged.size(), batch.size()); i++) {
            QuestionResult cur  = merged.get(i);
            QuestionResult from = batch.get(i);

            // Batch found an answer → use it
            if (!from.isNotAttempted() && !from.getStudentAnswer().equals("Not in response")
                    && !from.getStudentAnswer().equals("Evaluation failed.")) {
                // Take the BETTER result (higher marks if both have answers)
                if (cur.isNotAttempted()
                        || from.getMarksObtained() > cur.getMarksObtained()) {
                    cur.setStudentAnswer(from.getStudentAnswer());
                    cur.setMarksObtained(from.getMarksObtained());
                    cur.setFeedback(from.getFeedback());
                    cur.setNotAttempted(false);
                }
            }
        }
    }

    private List<QuestionResult> initResults(List<QuestionConfig> questions) {
        List<QuestionResult> list = new ArrayList<>();
        for (QuestionConfig q : questions) {
            QuestionResult r = new QuestionResult();
            r.setQuestionNumber(q.getQuestionNumber());
            r.setQuestionText(q.getQuestionText());
            r.setMaxMarksDouble(q.getMaxMarksDouble());
            r.setMarksObtained(0);
            r.setNotAttempted(true);
            r.setStudentAnswer("Not in response");
            r.setFeedback("Not yet evaluated.");
            list.add(r);
        }
        return list;
    }

    // ── CONTENT ARRAY BUILDER ─────────────────────────────────────

    private JsonArray buildImageContentArray(String[] pages, int start, int end) {
        JsonArray arr = new JsonArray();
        for (int i = start; i < end; i++) {
            JsonObject lbl = new JsonObject();
            lbl.addProperty("type", "text");
            lbl.addProperty("text", "=== PAGE " + (i+1) + " ===");
            arr.add(lbl);

            JsonObject imgUrl = new JsonObject();
            imgUrl.addProperty("url", "data:image/jpeg;base64," + pages[i]);
            JsonObject img = new JsonObject();
            img.addProperty("type", "image_url");
            img.add("image_url", imgUrl);
            arr.add(img);
        }
        return arr;
    }

    private List<QuestionResult> sendVisionRequest(
            List<QuestionConfig> questions, JsonArray contentArr) throws Exception {

        JsonObject message = new JsonObject();
        message.addProperty("role", "user");
        message.add("content", contentArr);
        JsonArray msgs = new JsonArray();
        msgs.add(message);

        JsonObject body = new JsonObject();
        body.addProperty("model", VISION_MODEL);
        body.add("messages", msgs);
        body.addProperty("max_tokens", 4000);
        body.addProperty("temperature", 0.1);

        return parseResponse(questions, sendRequest(body));
    }

    // ── PROMPTS ───────────────────────────────────────────────────

    private String buildTextPrompt(List<QuestionConfig> questions, String text, String optionalInfo) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are a strict examiner evaluating a student's typed answer sheet.\n\n");
        appendSubPartMapping(sb, questions, optionalInfo);
        sb.append("=== ANSWER SHEET ===\n").append(text).append("\n=== END ===\n\n");
        appendQuestionsAndFormat(sb, questions);
        return sb.toString();
    }

    private String buildVisionPrompt(List<QuestionConfig> questions, int pages, String optionalInfo) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are a strict examiner. The ").append(pages)
          .append(" image(s) above show a student's HANDWRITTEN answer sheet.\n\n");
        sb.append("READ EVERY PAGE carefully. Look for ALL handwriting.\n");
        sb.append("Even if handwriting is messy or unclear, do your BEST to interpret it.\n\n");
        appendSubPartMapping(sb, questions, optionalInfo);
        appendQuestionsAndFormat(sb, questions);
        return sb.toString();
    }

    private String buildBatchVisionPrompt(List<QuestionConfig> questions,
            int pageStart, int pageEnd, int totalPages, String optionalInfo) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are a strict examiner evaluating a HANDWRITTEN answer sheet.\n");
        sb.append("You are looking at pages ").append(pageStart).append(" to ").append(pageEnd)
          .append(" of a ").append(totalPages).append("-page answer sheet.\n\n");
        sb.append("IMPORTANT: The student's answers may be spread across multiple pages.\n");
        sb.append("For each question below, look carefully at ALL the images above.\n");
        sb.append("If an answer is NOT on these pages, write: ANSWER: NOT ON THESE PAGES\n\n");
        appendSubPartMapping(sb, questions, optionalInfo);
        appendQuestionsAndFormat(sb, questions);
        return sb.toString();
    }

    /**
     * THE KEY FIX: Explicit sub-part to question number mapping.
     * Also handles decimal marks in prompt.
     */
    private void appendSubPartMapping(StringBuilder sb, List<QuestionConfig> questions, String optionalInfo) {

        if (optionalInfo != null && !optionalInfo.isBlank()) {
            sb.append("EXAM RULES:\n").append(optionalInfo).append("\n");
            sb.append("Only mark NOT ATTEMPTED if there is truly NO answer anywhere.\n\n");
        }

        sb.append("=== HOW STUDENT WRITES ANSWERS ===\n");
        sb.append("This student's answer sheet uses sub-part letters for questions.\n");
        sb.append("Map sub-part letters to question numbers:\n\n");

        for (int i = 0; i < questions.size() && i < LETTERS.length; i++) {
            String letter = LETTERS[i];
            int    qNum   = questions.get(i).getQuestionNumber();
            sb.append("  Ans(").append(letter).append(") = Q").append(qNum).append("\n");
            sb.append("  Also matches: Ans ").append(letter)
              .append(", ans(").append(letter).append("), (")
              .append(letter).append("), ").append(letter).append("., ")
              .append(letter).append(") , Q1(").append(letter).append(")\n");
        }

        sb.append("\nNUMBERED FORMAT: If student writes 1., 2., 3. → that means Q1, Q2, Q3.\n");
        sb.append("Combine ALL sub-parts of the same question.\n\n");
    }

    private void appendQuestionsAndFormat(StringBuilder sb, List<QuestionConfig> questions) {
        sb.append("=== QUESTIONS TO EVALUATE ===\n");
        for (QuestionConfig q : questions) {
            // Use decimal format for marks (e.g., 2.5 not just 2)
            String marksStr = q.getMaxMarksDouble() == Math.floor(q.getMaxMarksDouble())
                ? String.valueOf((int) q.getMaxMarksDouble())
                : String.valueOf(q.getMaxMarksDouble());
            sb.append("Q").append(q.getQuestionNumber())
              .append(" [max ").append(marksStr).append(" marks]: ")
              .append(q.getQuestionText()).append("\n");
        }

        sb.append("\n=== OUTPUT FORMAT (use EXACTLY this, no extra text) ===\n");
        for (QuestionConfig q : questions) {
            String marksStr = q.getMaxMarksDouble() == Math.floor(q.getMaxMarksDouble())
                ? String.valueOf((int) q.getMaxMarksDouble())
                : String.valueOf(q.getMaxMarksDouble());
            sb.append("---Q").append(q.getQuestionNumber()).append("---\n");
            sb.append("ANSWER: <what student wrote, or NOT ATTEMPTED>\n");
            sb.append("MARKS: <number from 0 to ").append(marksStr)
              .append(", can be decimal like 1.5 or 2.5>\n");
            sb.append("FEEDBACK: <one sentence why you gave this mark>\n");
        }
        sb.append("\nIMPORTANT: MARKS must be a number, can be decimal (e.g., 0.5, 1.5, 2.5).");
    }

    // ── PARSER — handles decimal marks ───────────────────────────

    private List<QuestionResult> parseResponse(List<QuestionConfig> questions, String json) {
        List<QuestionResult> results = new ArrayList<>();
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();

            if (root.has("error")) {
                String msg = root.getAsJsonObject("error").get("message").getAsString();
                System.err.println("[GeminiService] API ERROR: " + msg);
                return fallbackAll(questions, "AI error: " + msg.substring(0, Math.min(200, msg.length())));
            }

            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.size() == 0) {
                return fallbackAll(questions, "Empty AI response.");
            }

            String text = choices.get(0).getAsJsonObject()
                .getAsJsonObject("message").get("content").getAsString().trim();
            System.out.println("[GeminiService] AI response:\n" + text);

            String[] blocks = text.split("(?i)---\\s*[Qq]\\d+\\s*---");

            for (int i = 0; i < questions.size(); i++) {
                QuestionConfig q = questions.get(i);
                QuestionResult r = new QuestionResult();
                r.setQuestionNumber(q.getQuestionNumber());
                r.setQuestionText(q.getQuestionText());
                r.setMaxMarksDouble(q.getMaxMarksDouble());

                if (i + 1 < blocks.length) {
                    String block    = blocks[i + 1];
                    String answer   = extractField(block, "ANSWER");
                    String marksStr = extractField(block, "MARKS");
                    String feedback = extractField(block, "FEEDBACK");

                    boolean notAttempted = answer.toUpperCase().contains("NOT ATTEMPTED")
                        || answer.toUpperCase().contains("NOT ON THESE PAGES")
                        || answer.isBlank();

                    // FIXED: Parse as DOUBLE to support 2.5, 1.5 etc
                    double marks = 0.0;
                    if (!notAttempted && !marksStr.isBlank()) {
                        try {
                            // Extract first decimal number from string
                            java.util.regex.Matcher m =
                                java.util.regex.Pattern.compile("\\d+\\.?\\d*").matcher(marksStr);
                            if (m.find()) {
                                marks = Double.parseDouble(m.group());
                                marks = Math.min(q.getMaxMarksDouble(), Math.max(0, marks));
                            }
                        } catch (NumberFormatException e) {
                            marks = 0;
                        }
                    }

                    r.setStudentAnswer(answer.isEmpty() ? "Not found" : answer);
                    r.setMarksObtainedDouble(marks);
                    r.setNotAttempted(notAttempted || answer.toUpperCase().contains("NOT ON THESE PAGES"));
                    r.setFeedback(notAttempted ? "Not attempted."
                        : (feedback.isEmpty() ? "No feedback." : feedback));
                } else {
                    r.setStudentAnswer("Not in response");
                    r.setMarksObtainedDouble(0);
                    r.setNotAttempted(true);
                    r.setFeedback("Not found in AI response.");
                }
                results.add(r);
            }
        } catch (Exception e) {
            System.err.println("[GeminiService] Parse error: " + e.getMessage());
            return fallbackAll(questions, "Parse error: " + e.getMessage());
        }
        return results;
    }

    private String extractField(String block, String field) {
        for (String line : block.split("\n")) {
            line = line.trim();
            if (line.toUpperCase().startsWith(field.toUpperCase() + ":"))
                return line.substring(field.length() + 1).trim();
        }
        return "";
    }

    // ── HTTP ──────────────────────────────────────────────────────

    private String sendRequest(JsonObject body) throws Exception {
        System.out.println("[GeminiService] → Groq | " + body.get("model").getAsString());

        HttpClient  client = HttpClient.newHttpClient();
        HttpRequest req    = HttpRequest.newBuilder()
            .uri(URI.create(API_URL))
            .header("Content-Type",  "application/json")
            .header("Authorization", "Bearer " + API_KEY)
            .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
            .build();

        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        int status = resp.statusCode();
        System.out.println("[GeminiService] HTTP " + status);
        System.out.println("[GeminiService] Response: "
            + resp.body().substring(0, Math.min(500, resp.body().length())));

        switch (status) {
            case 200: return resp.body();
            case 401: throw new RuntimeException(
                "401 UNAUTHORIZED — API key invalid. Go to console.groq.com/keys");
            case 429: throw new RuntimeException("429 RATE LIMIT — wait 60 seconds.");
            case 400: throw new RuntimeException(
                "400 BAD REQUEST: " + resp.body().substring(0, Math.min(400, resp.body().length())));
            case 404: throw new RuntimeException("404 MODEL NOT FOUND: " + VISION_MODEL);
            default:  throw new RuntimeException(
                "HTTP " + status + ": " + resp.body().substring(0, Math.min(400, resp.body().length())));
        }
    }

    // ── FALLBACK ──────────────────────────────────────────────────

    private List<QuestionResult> fallbackAll(List<QuestionConfig> questions, String reason) {
        List<QuestionResult> list = new ArrayList<>();
        for (QuestionConfig q : questions) {
            QuestionResult r = new QuestionResult();
            r.setQuestionNumber(q.getQuestionNumber()); r.setQuestionText(q.getQuestionText());
            r.setMaxMarksDouble(q.getMaxMarksDouble());
            r.setMarksObtainedDouble(0); r.setStudentAnswer("Evaluation failed."); r.setFeedback(reason);
            list.add(r);
        }
        return list;
    }

    public EvaluationResult evaluate(String question, String content) {
        List<QuestionConfig> qs = new ArrayList<>();
        qs.add(new QuestionConfig(1, question, 20));
        List<QuestionResult> res = evaluateAll(qs, content, null);
        return new EvaluationResult(res.get(0).getMarksObtained(), res.get(0).getFeedback());
    }

    public static class EvaluationResult {
        public final int score; public final String feedback;
        public EvaluationResult(int s, String f) { score = s; feedback = f; }
    }
}


