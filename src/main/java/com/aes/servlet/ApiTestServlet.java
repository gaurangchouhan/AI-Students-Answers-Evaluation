package com.aes.servlet;

import com.aes.service.GeminiService;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;

/**
 * API Test Servlet — use this to verify Groq API key is working.
 *
 * HOW TO USE:
 * 1. Start Tomcat
 * 2. Open browser: http://localhost:8080/answerEvaluation/apitest
 * 3. See the result on screen
 *
 * No login required — remove this servlet from production!
 */
@WebServlet("/apitest")
public class ApiTestServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

	@Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        res.setContentType("text/html;charset=UTF-8");
        PrintWriter out = res.getWriter();

        out.println("<!DOCTYPE html><html><head>");
        out.println("<title>API Test — evalAI</title>");
        out.println("<style>");
        out.println("body{font-family:monospace;background:#0d1117;color:#f0f4f8;padding:2rem;line-height:1.7}");
        out.println(".ok{color:#00e676;font-weight:bold;font-size:1.5rem}");
        out.println(".fail{color:#ff5252;font-weight:bold;font-size:1.5rem}");
        out.println(".box{background:#1a2235;border:1px solid #2a3a55;border-radius:8px;padding:1.2rem;margin:1rem 0}");
        out.println("a{color:#00f5d4}");
        out.println("</style></head><body>");

        out.println("<h2>&#128640; evalAI — Groq API Key Test</h2>");

        GeminiService service = new GeminiService();
        boolean ok = false;

        try {
            ok = service.testConnection();
        } catch (Exception e) {
            ok = false;
        }

        if (ok) {
            out.println("<div class='box'><span class='ok'>&#10003; API KEY IS WORKING!</span>");
            out.println("<br><br>Your Groq API key is valid and connected.");
            out.println("<br>You can now upload answer sheets and evaluate them.");
            out.println("<br><br><a href='upload.html'>&#128196; Go to Upload Page</a></div>");
        } else {
            out.println("<div class='box'><span class='fail'>&#10007; API KEY FAILED</span>");
            out.println("<br><br><strong>What to do:</strong>");
            out.println("<ol>");
            out.println("<li>Open <a href='https://console.groq.com/keys' target='_blank'>console.groq.com/keys</a></li>");
            out.println("<li>Delete any old keys</li>");
            out.println("<li>Click <strong>Create API Key</strong></li>");
            out.println("<li>Copy the new key (starts with <code>gsk_</code>)</li>");
            out.println("<li>Open <code>GeminiService.java</code> in Eclipse</li>");
            out.println("<li>Replace the value of <code>API_KEY</code> with your new key</li>");
            out.println("<li>Save file → Restart Tomcat → Come back here</li>");
            out.println("</ol>");
            out.println("<br>Also check <strong>Eclipse Console</strong> for the exact error message.</div>");
        }

        out.println("<hr style='border-color:#2a3a55;margin:2rem 0'>");
        out.println("<small style='color:#5a6a82'>Check Eclipse Console tab for detailed logs.</small>");
        out.println("</body></html>");
    }
}
