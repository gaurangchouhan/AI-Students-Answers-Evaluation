package com.aes.servlet;

import com.aes.util.DBConnection;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.sql.*;

/**
 * DebugServlet — shows exact DB values for diagnosis.
 * URL: /debug
 * REMOVE AFTER FIXING — for debugging only!
 */
@WebServlet("/debug")
public class DebugServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendRedirect(req.getContextPath() + "/login.html"); return;
        }
        int userId = (int) session.getAttribute("userId");

        res.setContentType("text/html;charset=UTF-8");
        PrintWriter out = res.getWriter();
        out.println("<!DOCTYPE html><html><head><title>Debug</title>");
        out.println("<style>body{font-family:monospace;background:#0d1117;color:#f0f4f8;padding:2rem}");
        out.println("table{border-collapse:collapse;width:100%}");
        out.println("th,td{border:1px solid #2a3a55;padding:8px 12px;text-align:left}");
        out.println("th{background:#1a2235;color:#00f5d4}");
        out.println("tr:nth-child(even){background:#1a2235}");
        out.println(".val{color:#b84fff;font-weight:bold}");
        out.println("</style></head><body>");

        out.println("<h2 style='color:#00f5d4'>evalAI — DB Debug</h2>");

        try (Connection conn = DBConnection.getConnection()) {
            // Show all submissions with exact values
            out.println("<h3>Submissions table (your data):</h3>");
            out.println("<table><tr><th>ID</th><th>student_name</th><th>student_roll_id</th>"
                + "<th>class_name (EXACT)</th><th>question_id</th><th>score</th>"
                + "<th>display_max_marks</th><th>is_pass</th></tr>");

            PreparedStatement ps = conn.prepareStatement(
                "SELECT id, student_name, student_roll_id, class_name, question_id, " +
                "score, display_max_marks, is_pass FROM submissions " +
                "WHERE student_id = ? ORDER BY id DESC");
            ps.setInt(1, userId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                String cls = rs.getString("class_name");
                out.println("<tr><td>" + rs.getInt("id") + "</td>"
                    + "<td>" + rs.getString("student_name") + "</td>"
                    + "<td>" + rs.getString("student_roll_id") + "</td>"
                    + "<td class='val'>[" + cls + "]</td>"  // brackets to show spaces
                    + "<td class='val'>" + rs.getString("question_id") + "</td>"
                    + "<td>" + rs.getObject("score") + "</td>"
                    + "<td>" + rs.getObject("display_max_marks") + "</td>"
                    + "<td>" + rs.getObject("is_pass") + "</td></tr>");
            }
            out.println("</table>");

            // Show question_results counts
            out.println("<h3 style='margin-top:2rem'>question_results per submission:</h3>");
            out.println("<table><tr><th>submission_id</th><th>count</th></tr>");
            PreparedStatement ps2 = conn.prepareStatement(
                "SELECT submission_id, COUNT(*) as cnt FROM question_results " +
                "WHERE submission_id IN (SELECT id FROM submissions WHERE student_id=?) " +
                "GROUP BY submission_id ORDER BY submission_id DESC");
            ps2.setInt(1, userId);
            ResultSet rs2 = ps2.executeQuery();
            while (rs2.next()) {
                out.println("<tr><td>" + rs2.getInt("submission_id")
                    + "</td><td>" + rs2.getInt("cnt") + "</td></tr>");
            }
            out.println("</table>");

        } catch (SQLException e) {
            out.println("<p style='color:red'>SQL Error: " + e.getMessage() + "</p>");
        }

        out.println("<br><a href='history' style='color:#00f5d4'>← Back to History</a>");
        out.println("</body></html>");
    }
}
