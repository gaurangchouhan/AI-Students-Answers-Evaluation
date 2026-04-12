package com.aes.servlet;

import com.aes.dao.ReportDAO;
import com.aes.model.StudentReport;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.util.List;
import java.util.Map;

/**
 * Generates a class report card PDF.
 * URL: /report?class=CS-3A  OR  /report?class=CS-3A&subject=Mathematics
 *
 * Report contains:
 *  - Student name, roll ID
 *  - Subject-wise marks (obtained / max)
 *  - Total marks
 *  - Pass / Fail status
 *  - Class averages
 */
@WebServlet("/report")
public class ReportCardServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
	private final ReportDAO reportDAO = new ReportDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login."); return;
        }
        int teacherId = (int) session.getAttribute("userId");
        String teacherName = (String) session.getAttribute("userName");

        String className = req.getParameter("class");
        String subject   = req.getParameter("subject"); // optional filter

        if (className == null || className.isBlank()) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing class parameter."); return;
        }
        className = className.trim();

        List<StudentReport> students = reportDAO.getClassReport(teacherId, className, subject);

        if (students.isEmpty()) {
            res.setContentType("text/html;charset=UTF-8");
            PrintWriter pw = res.getWriter();
            pw.println("<h3>No submissions found for class: " + className + "</h3>");
            pw.println("<a href='history'>Back to History</a>");
            return;
        }

        // Generate PDF
        res.setContentType("application/pdf");
        String safeClass = className.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        String fileName  = "ReportCard_" + safeClass + (subject != null ? "_" + subject.replaceAll("[^a-zA-Z0-9]","_") : "") + ".pdf";
        res.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4.rotate(), 30, 30, 40, 30);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            generateReportPDF(doc, students, className, subject, teacherName);

            doc.close();
            res.getOutputStream().write(baos.toByteArray());

        } catch (DocumentException e) {
            System.err.println("[ReportCardServlet] PDF error: " + e.getMessage());
            res.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "PDF generation failed.");
        }
    }

    private void generateReportPDF(Document doc, List<StudentReport> students,
            String className, String subject, String teacherName) throws DocumentException, IOException {

        // ── Fonts ─────────────────────────────────────────────────
        BaseFont   bf      = BaseFont.createFont(BaseFont.HELVETICA,      BaseFont.CP1252, false);
        BaseFont   bfBold  = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);
        Font titleFont  = new Font(bfBold, 16, Font.NORMAL, new BaseColor(15, 23, 42));
        Font subFont    = new Font(bf,     10, Font.NORMAL, new BaseColor(90, 106, 130));
        Font headerFont = new Font(bfBold,  9, Font.NORMAL, BaseColor.WHITE);
        Font cellFont   = new Font(bf,      9, Font.NORMAL, new BaseColor(30, 40, 60));
        Font boldCell   = new Font(bfBold,  9, Font.NORMAL, new BaseColor(30, 40, 60));
        Font passFont   = new Font(bfBold,  9, Font.NORMAL, new BaseColor(0, 168, 89));
        Font failFont   = new Font(bfBold,  9, Font.NORMAL, new BaseColor(220, 50, 50));

        BaseColor headerBg   = new BaseColor(15, 23, 42);
        BaseColor altRowBg   = new BaseColor(248, 250, 252);
        BaseColor passBg     = new BaseColor(236, 253, 245);
        BaseColor failBg     = new BaseColor(255, 241, 242);

        // ── Header ────────────────────────────────────────────────
        Paragraph title = new Paragraph("evalAI — Class Report Card", titleFont);
        title.setAlignment(Element.ALIGN_CENTER);
        doc.add(title);

        Paragraph info = new Paragraph(
            "Class: " + className
            + (subject != null ? "   |   Subject: " + subject : "   |   All Subjects")
            + "   |   Teacher: " + teacherName
            + "   |   Students: " + students.size(),
            subFont
        );
        info.setAlignment(Element.ALIGN_CENTER);
        info.setSpacingBefore(4); info.setSpacingAfter(14);
        doc.add(info);

        // ── Collect all unique subjects ───────────────────────────
        java.util.Set<String> subjectSet = new java.util.LinkedHashSet<>();
        for (StudentReport sr : students)
            subjectSet.addAll(sr.getSubjectScores().keySet());
        String[] subjects = subjectSet.toArray(new String[0]);

        // ── Table columns: Name | Roll | Sub1 | Sub2 | ... | Total | Status ──
        int numCols = 2 + subjects.length + 2;
        float[] colWidths = new float[numCols];
        colWidths[0] = 3.5f; // Name
        colWidths[1] = 2.0f; // Roll
        for (int i = 0; i < subjects.length; i++) colWidths[2 + i] = 2.0f;
        colWidths[numCols - 2] = 2.0f; // Total
        colWidths[numCols - 1] = 1.5f; // Status

        PdfPTable table = new PdfPTable(numCols);
        table.setWidthPercentage(100);
        table.setWidths(colWidths);
        table.setSpacingBefore(4);

        // Header row
        addHeaderCell(table, "Student Name", headerFont, headerBg);
        addHeaderCell(table, "Roll ID",      headerFont, headerBg);
        for (String sub : subjects) {
            String shortSub = sub.length() > 12 ? sub.substring(0, 12) + "." : sub;
            addHeaderCell(table, shortSub, headerFont, headerBg);
        }
        addHeaderCell(table, "Total",  headerFont, headerBg);
        addHeaderCell(table, "Status", headerFont, headerBg);

        // Data rows
        int passed = 0, failed = 0;
        long totalScoreSum = 0, count = 0;

        for (int row = 0; row < students.size(); row++) {
            StudentReport sr    = students.get(row);
            BaseColor rowBg     = (row % 2 == 0) ? BaseColor.WHITE : altRowBg;
            boolean isPassing   = sr.isPassing();
            BaseColor statusBg  = isPassing ? passBg : failBg;
            if (isPassing) passed++; else if (sr.getPassingMarks() > 0) failed++;

            // Name
            addCell(table, sr.getStudentName(),   cellFont, rowBg, Element.ALIGN_LEFT);
            addCell(table, sr.getStudentRollId(), cellFont, rowBg, Element.ALIGN_CENTER);

            // Subjects
            for (String sub : subjects) {
                StudentReport.SubjectScore ss = sr.getSubjectScores().get(sub);
                if (ss != null) {
                    String score = ss.obtained + "/" + ss.maxMarks;
                    addCell(table, score, boldCell, rowBg, Element.ALIGN_CENTER);
                } else {
                    addCell(table, "—", cellFont, rowBg, Element.ALIGN_CENTER);
                }
            }

            // Total
            addCell(table, sr.getTotalObtained() + "/" + sr.getTotalMax(), boldCell, rowBg, Element.ALIGN_CENTER);

            // Status
            if (sr.getPassingMarks() > 0) {
                Font sf = isPassing ? passFont : failFont;
                addCell(table, isPassing ? "PASS" : "FAIL", sf, statusBg, Element.ALIGN_CENTER);
            } else {
                addCell(table, "—", cellFont, rowBg, Element.ALIGN_CENTER);
            }

            totalScoreSum += sr.getTotalObtained();
            count++;
        }

        doc.add(table);

        // ── Summary ────────────────────────────────────────────────
        double classAvg = count > 0 ? (double) totalScoreSum / count : 0;
        Paragraph summary = new Paragraph(
            "Class Average: " + String.format("%.1f", classAvg)
            + "   |   Passed: " + passed
            + "   |   Failed: " + failed
            + "   |   Total Students: " + students.size(),
            subFont
        );
        summary.setSpacingBefore(12);
        summary.setAlignment(Element.ALIGN_RIGHT);
        doc.add(summary);

        Paragraph generated = new Paragraph(
            "Generated by evalAI  |  " + new java.util.Date(),
            new Font(bf, 7, Font.NORMAL, new BaseColor(150, 150, 150))
        );
        generated.setAlignment(Element.ALIGN_CENTER);
        generated.setSpacingBefore(8);
        doc.add(generated);
    }

    private void addHeaderCell(PdfPTable table, String text, Font font, BaseColor bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(Element.ALIGN_CENTER);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(6); cell.setPaddingBottom(7);
        cell.setBorderColor(new BaseColor(255, 255, 255));
        cell.setBorderWidth(0.5f);
        table.addCell(cell);
    }

    private void addCell(PdfPTable table, String text, Font font, BaseColor bg, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "—", font));
        cell.setBackgroundColor(bg);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setPadding(5);
        cell.setBorderColor(new BaseColor(220, 226, 235));
        cell.setBorderWidth(0.3f);
        table.addCell(cell);
    }
}
