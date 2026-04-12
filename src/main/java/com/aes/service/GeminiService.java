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
 * GeminiService — Groq AI evaluation.
 *
 * KEY FIXES based on console logs:
 *
 * 1. OCR was extracting garbled text → PDFService now sends images directly
 * 2. Vision model receives JPEG images (image/jpeg not image/png)
 * 3. Vision prompt explicitly handles Indian handwriting styles
 * 4. Score denominator = attempted questions only (4/5 not 4/7)
 */
public class GeminiService {

    // ╔══════════════════════════════════════════════════════╗
    // ║  PASTE YOUR GROQ API KEY HERE                        ║
    // ║  https://console.groq.com/keys → Create API Key      ║
    // ╚══════════════════════════════════════════════════════╝
    private static final String API_KEY = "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";

    private static final String API_URL      = "https://api.groq.com/openai/v1/chat/completions";
    private static final String TEXT_MODEL   = "llama-3.3-70b-versatile";
    private static final String VISION_MODEL = "meta-llama/llama-4-scout-17b-16e-instruct";

    // ─────────────────────────────────────────────────────────────────

    /** Quick API key test — call from /apitest endpoint. */
    public boolean testConnection() {
        System.out.println("[GeminiService] Testing API connection...");
        if (API_KEY.startsWith("YOUR_GROQ") || API_KEY.isBlank()) {
            System.err.println("[GeminiService] API_KEY not set!");
            return false;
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
            System.out.println("[GeminiService] API connection: OK");
            return true;
        } catch (Exception e) {
            System.err.println("[GeminiService] API test FAILED: " + e.getMessage());
            return false;
        }
    }

    // ─────────────────────────────────────────────────────────────────

    /**
     * Main evaluation entry.
     * Handles both typed text and handwritten images.
     * optionalInfo: e.g. "Attempt any 5 of 7 questions"
     */
    public List<QuestionResult> evaluateAll(
            List<QuestionConfig> questions,
            String answerContent,
            String optionalInfo) {

        if (answerContent == null || answerContent.isBlank()) {
            System.err.println("[GeminiService] answerContent is empty!");
            return fallbackAll(questions, "No content extracted from PDF.");
        }

        if (API_KEY.startsWith("YOUR_GROQ") || API_KEY.isBlank()) {
            System.err.println("[GeminiService] API_KEY not configured!");
            return fallbackAll(questions, "API key not set in GeminiService.java.");
        }

        System.out.println("[GeminiService] Evaluating " + questions.size()
            + " questions | optional: " + (optionalInfo != null ? optionalInfo : "none"));

        boolean isImages = answerContent.startsWith("MULTIPAGE_IMAGES:");
        System.out.println("[GeminiService] Mode: " + (isImages ? "VISION (images)" : "TEXT"));

        try {
            List<QuestionResult> results;

            if (isImages) {
                String[] pages = answerContent.substring("MULTIPAGE_IMAGES:".length()).split("\\|\\|\\|");
                System.out.println("[GeminiService] Sending " + pages.length + " page(s) to Vision AI...");
                results = evaluateWithVision(questions, pages, optionalInfo);
            } else {
                results = evaluateWithText(questions, answerContent, optionalInfo);
            }

            // Fix score denominator for optional questions
            if (optionalInfo != null && !optionalInfo.isBlank()) {
                int attemptedCount    = (int) results.stream().filter(r -> !r.isNotAttempted()).count();
                int attemptedMaxMarks = results.stream()
                    .filter(r -> !r.isNotAttempted())
                    .mapToInt(QuestionResult::getMaxMarks)
                    .sum();
                System.out.println("[GeminiService] Attempted: " + attemptedCount
                    + " questions, total marks: " + attemptedMaxMarks);
                if (!results.isEmpty()) {
                    results.get(0).setAttemptedCount(attemptedCount);
                    results.get(0).setAttemptedMaxMarks(attemptedMaxMarks);
                }
            }

            return results;

        } catch (Exception e) {
            System.err.println("[GeminiService] Exception: " + e.getMessage());
            e.printStackTrace();
            return fallbackAll(questions, e.getMessage());
        }
    }

    public List<QuestionResult> evaluateAll(List<QuestionConfig> questions, String answerContent) {
        return evaluateAll(questions, answerContent, null);
    }

    // ── TEXT PATH ─────────────────────────────────────────────────────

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

        return parseMultiResponse(questions, sendRequest(body));
    }

    // ── VISION PATH ───────────────────────────────────────────────────

    private List<QuestionResult> evaluateWithVision(
            List<QuestionConfig> questions, String[] pages, String optionalInfo) throws Exception {

        JsonArray contentArr = new JsonArray();

        // Add all page images
        for (int i = 0; i < pages.length; i++) {
            // Page label
            JsonObject lbl = new JsonObject();
            lbl.addProperty("type", "text");
            lbl.addProperty("text", "=== PAGE " + (i + 1) + " of " + pages.length + " ===");
            contentArr.add(lbl);

            // Image — MUST use "image/jpeg" since PDFService saves as JPEG
            JsonObject imageUrlObj = new JsonObject();
            imageUrlObj.addProperty("url", "data:image/jpeg;base64," + pages[i]);

            JsonObject imgBlock = new JsonObject();
            imgBlock.addProperty("type", "image_url");
            imgBlock.add("image_url", imageUrlObj);
            contentArr.add(imgBlock);
        }

        // Evaluation prompt at the end
        JsonObject promptBlock = new JsonObject();
        promptBlock.addProperty("type", "text");
        promptBlock.addProperty("text", buildVisionPrompt(questions, pages.length, optionalInfo));
        contentArr.add(promptBlock);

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

        return parseMultiResponse(questions, sendRequest(body));
    }

    // ── PROMPTS ───────────────────────────────────────────────────────

    private String buildTextPrompt(List<QuestionConfig> questions, String text, String optionalInfo) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are an examiner evaluating a student's typed answer sheet.\n\n");

        if (optionalInfo != null && !optionalInfo.isBlank()) {
            sb.append("EXAM RULE: ").append(optionalInfo).append("\n");
            sb.append("For questions the student did NOT attempt: write ANSWER: NOT ATTEMPTED\n\n");
        }

        sb.append("Recognise all question number formats:\n");
        sb.append("Q1(a), Ans(a), Ans a, 1.a, 1(a), Q1 then a) b) c) below — all mean sub-parts of Q1.\n");
        sb.append("Combine ALL sub-parts when evaluating one question.\n\n");

        sb.append("=== ANSWER SHEET ===\n").append(text).append("\n=== END ===\n\n");

        sb.append("=== QUESTIONS ===\n");
        for (QuestionConfig q : questions) {
            sb.append("Q").append(q.getQuestionNumber())
              .append(" [max ").append(q.getMaxMarks()).append(" marks]: ")
              .append(q.getQuestionText()).append("\n");
        }

        sb.append("\n=== OUTPUT FORMAT (use EXACTLY this) ===\n");
        for (QuestionConfig q : questions) {
            sb.append("---Q").append(q.getQuestionNumber()).append("---\n");
            sb.append("ANSWER: <what student wrote, or NOT ATTEMPTED>\n");
            sb.append("MARKS: <0 to ").append(q.getMaxMarks()).append(">\n");
            sb.append("FEEDBACK: <one sentence>\n");
        }
        return sb.toString();
    }

    private String buildVisionPrompt(List<QuestionConfig> questions, int pages, String optionalInfo) {
        StringBuilder sb = new StringBuilder();

        sb.append("You are an examiner. The image(s) above show a student's HANDWRITTEN answer sheet.\n\n");

        sb.append("IMPORTANT READING INSTRUCTIONS:\n");
        sb.append("- The handwriting may be in Indian English style — read carefully\n");
        sb.append("- Even if handwriting is messy or unclear, do your BEST to interpret it\n");
        sb.append("- Do NOT give 0 marks just because handwriting is hard to read\n");
        sb.append("- Look for the intent and key concepts, not perfect spelling\n");
        sb.append("- Search EVERY page before marking any question as NOT ATTEMPTED\n\n");

        sb.append("QUESTION NUMBER FORMATS to recognise:\n");
        sb.append("  Ans(a), Ans a, Q1(a), 1.a, 1(a), 'Q1' then a) b) c) on next lines\n");
        sb.append("  Combine ALL sub-parts (a,b,c...) for the same question number.\n\n");

        if (optionalInfo != null && !optionalInfo.isBlank()) {
            sb.append("EXAM RULE: ").append(optionalInfo).append("\n");
            sb.append("Only write NOT ATTEMPTED if there is truly NO answer on ANY page.\n\n");
        }

        sb.append("QUESTIONS TO EVALUATE:\n");
        for (QuestionConfig q : questions) {
            sb.append("Q").append(q.getQuestionNumber())
              .append(" [max ").append(q.getMaxMarks()).append(" marks]: ")
              .append(q.getQuestionText()).append("\n");
        }

        sb.append("\nOUTPUT FORMAT — use EXACTLY this, one block per question:\n");
        for (QuestionConfig q : questions) {
            sb.append("---Q").append(q.getQuestionNumber()).append("---\n");
            sb.append("ANSWER: <brief summary of what student wrote, or NOT ATTEMPTED>\n");
            sb.append("MARKS: <0 to ").append(q.getMaxMarks()).append(">\n");
            sb.append("FEEDBACK: <one sentence of constructive feedback>\n");
        }
        return sb.toString();
    }

    // ── PARSER ────────────────────────────────────────────────────────

    private List<QuestionResult> parseMultiResponse(List<QuestionConfig> questions, String json) {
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
                .getAsJsonObject("message")
                .get("content").getAsString().trim();

            System.out.println("[GeminiService] AI response:\n" + text);

            // Split by ---Q1--- markers
            String[] blocks = text.split("(?i)---\\s*[Qq]\\d+\\s*---");

            for (int i = 0; i < questions.size(); i++) {
                QuestionConfig q = questions.get(i);
                QuestionResult r = new QuestionResult();
                r.setQuestionNumber(q.getQuestionNumber());
                r.setQuestionText(q.getQuestionText());
                r.setMaxMarks(q.getMaxMarks());

                if (i + 1 < blocks.length) {
                    String block    = blocks[i + 1];
                    String answer   = extractField(block, "ANSWER");
                    String marksStr = extractField(block, "MARKS");
                    String feedback = extractField(block, "FEEDBACK");

                    boolean notAttempted =
                        answer.toUpperCase().contains("NOT ATTEMPTED") ||
                        answer.isBlank();

                    int marks = 0;
                    if (!notAttempted) {
                        java.util.regex.Matcher m =
                            java.util.regex.Pattern.compile("\\d+").matcher(marksStr);
                        if (m.find()) {
                            marks = Integer.parseInt(m.group());
                            marks = Math.min(q.getMaxMarks(), Math.max(0, marks));
                        }
                    }

                    r.setStudentAnswer(answer.isEmpty() ? "Not found" : answer);
                    r.setMarksObtained(marks);
                    r.setNotAttempted(notAttempted);
                    r.setFeedback(notAttempted ? "Not attempted." :
                        (feedback.isEmpty() ? "No feedback." : feedback));
                } else {
                    r.setStudentAnswer("Not in response");
                    r.setMarksObtained(0);
                    r.setNotAttempted(true);
                    r.setFeedback("Question not found in AI response.");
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

    // ── HTTP ──────────────────────────────────────────────────────────

    private String sendRequest(JsonObject body) throws Exception {
        System.out.println("[GeminiService] POST → Groq | model: " + body.get("model").getAsString());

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
        System.out.println("[GeminiService] Response (first 500): "
            + resp.body().substring(0, Math.min(500, resp.body().length())));

        switch (status) {
            case 200: return resp.body();
            case 401: throw new RuntimeException(
                "401 UNAUTHORIZED — API key invalid or revoked.\n" +
                "Go to console.groq.com/keys → Create NEW key → paste in GeminiService.java");
            case 429: throw new RuntimeException(
                "429 RATE LIMIT — wait 60 seconds and retry.");
            case 400: throw new RuntimeException(
                "400 BAD REQUEST: " + resp.body().substring(0, Math.min(400, resp.body().length())));
            case 404: throw new RuntimeException(
                "404 MODEL NOT FOUND — check model names at console.groq.com/docs/models");
            default: throw new RuntimeException(
                "HTTP " + status + ": " + resp.body().substring(0, Math.min(400, resp.body().length())));
        }
    }

    // ── FALLBACK ──────────────────────────────────────────────────────

    private List<QuestionResult> fallbackAll(List<QuestionConfig> questions, String reason) {
        List<QuestionResult> list = new ArrayList<>();
        for (QuestionConfig q : questions) {
            QuestionResult r = new QuestionResult();
            r.setQuestionNumber(q.getQuestionNumber()); r.setQuestionText(q.getQuestionText());
            r.setMaxMarks(q.getMaxMarks());             r.setMarksObtained(0);
            r.setStudentAnswer("Evaluation failed.");   r.setFeedback(reason);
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
