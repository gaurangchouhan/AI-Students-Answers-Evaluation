package com.aes.servlet;

import com.aes.dao.ReportDAO;
import com.aes.model.StudentReport;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.util.List;

/**
 * ReportCardServlet — Generates class report card as PDF.
 *
 * URL: /report?class=4th sem B
 * URL: /report?class=4th sem B&subject=Mathematics
 *
 * FIX: DocumentException is now wrapped in RuntimeException
 * so doGet signature stays as throws IOException only.
 * This removes the compile error shown in Eclipse.
 */
@WebServlet("/report")
public class ReportCardServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final ReportDAO reportDAO = new ReportDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        // 1. Session check
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login.");
            return;
        }
        int    teacherId   = (int)    session.getAttribute("userId");
        String teacherName = (String) session.getAttribute("userName");
        if (teacherName == null) teacherName = "Teacher";

        // 2. Parameters
        String className = req.getParameter("class");
        String subject   = req.getParameter("subject");

        if (className == null || className.isBlank()) {
            res.setContentType("text/html;charset=UTF-8");
            res.getWriter().println("<h3>Missing class parameter.</h3><a href='history'>Back</a>");
            return;
        }
        className = className.trim();

        // 3. Fetch data
        List<StudentReport> students = reportDAO.getClassReport(teacherId, className, subject);

        if (students.isEmpty()) {
            res.setContentType("text/html;charset=UTF-8");
            PrintWriter pw = res.getWriter();
            pw.println("<!DOCTYPE html><html><head><title>No Data</title></head><body style='font-family:sans-serif;padding:2rem'>");
            pw.println("<h3>No submissions found for class: <b>" + className + "</b></h3>");
            pw.println("<p>Make sure you have evaluated at least one student in this class and the class name matches exactly.</p>");
            pw.println("<a href='history'>&#8592; Back to History</a>");
            pw.println("</body></html>");
            return;
        }

        // 4. Generate PDF
        res.setContentType("application/pdf");
        String safeClass = className.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        String safeSubj  = (subject != null && !subject.isBlank())
                           ? "_" + subject.replaceAll("[^a-zA-Z0-9]", "_") : "";
        String fileName  = "ReportCard_" + safeClass + safeSubj + ".pdf";
        res.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // Landscape A4
            Document doc = new Document(PageSize.A4.rotate(), 28, 28, 36, 28);
            PdfWriter.getInstance(doc, baos);
            doc.open();
            buildPDF(doc, students, className, subject, teacherName);
            doc.close();
            res.getOutputStream().write(baos.toByteArray());

        } catch (DocumentException e) {
            // Wrap — keeps doGet signature as throws IOException
            System.err.println("[ReportCardServlet] PDF error: " + e.getMessage());
            throw new IOException("PDF generation failed: " + e.getMessage(), e);
        }
    }

    // ─────────────────────────────────────────────────────────────────────

    private void buildPDF(Document doc, List<StudentReport> students,
            String className, String subject, String teacherName)
            throws DocumentException, IOException {

        // Fonts
        BaseFont bfNorm = BaseFont.createFont(BaseFont.HELVETICA,      BaseFont.CP1252, false);
        BaseFont bfBold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);

        Font fTitle  = new Font(bfBold, 15, Font.NORMAL, new BaseColor(10,  20, 50));
        Font fSub    = new Font(bfNorm,  9, Font.NORMAL, new BaseColor(80, 100, 130));
        Font fHdr    = new Font(bfBold,  8, Font.NORMAL, BaseColor.WHITE);
        Font fCell   = new Font(bfNorm,  8, Font.NORMAL, new BaseColor(30,  40, 60));
        Font fBold   = new Font(bfBold,  8, Font.NORMAL, new BaseColor(30,  40, 60));
        Font fPass   = new Font(bfBold,  8, Font.NORMAL, new BaseColor(0,  160, 80));
        Font fFail   = new Font(bfBold,  8, Font.NORMAL, new BaseColor(200, 40, 40));

        BaseColor cHdr  = new BaseColor(15, 25, 55);
        BaseColor cAlt  = new BaseColor(245, 248, 252);
        BaseColor cPass = new BaseColor(232, 252, 240);
        BaseColor cFail = new BaseColor(255, 238, 238);

        // Title
        Paragraph title = new Paragraph("evalAI — Class Report Card", fTitle);
        title.setAlignment(Element.ALIGN_CENTER);
        doc.add(title);

        String subjLabel = (subject != null && !subject.isBlank()) ? subject : "All Subjects";
        Paragraph info = new Paragraph(
            "Class: " + className + "   |   Subject: " + subjLabel
            + "   |   Teacher: " + teacherName
            + "   |   Students: " + students.size()
            + "   |   Date: " + new java.text.SimpleDateFormat("dd MMM yyyy").format(new java.util.Date()),
            fSub);
        info.setAlignment(Element.ALIGN_CENTER);
        info.setSpacingBefore(3); info.setSpacingAfter(12);
        doc.add(info);

        // Collect unique subjects
        java.util.Set<String> subjSet = new java.util.LinkedHashSet<String>();
        for (StudentReport sr : students)
            subjSet.addAll(sr.getSubjectScores().keySet());
        String[] subjArr = subjSet.toArray(new String[0]);

        // Column count: Name + Roll + (subjects) + Total + Status
        int nCols = 2 + subjArr.length + 2;
        float[] widths = new float[nCols];
        widths[0] = 3.2f;
        widths[1] = 2.0f;
        for (int i = 0; i < subjArr.length; i++) widths[2 + i] = 2.0f;
        widths[nCols - 2] = 2.0f;
        widths[nCols - 1] = 1.4f;

        PdfPTable table = new PdfPTable(nCols);
        table.setWidthPercentage(100);
        table.setWidths(widths);

        // Header row
        hCell(table, "Student Name", fHdr, cHdr);
        hCell(table, "Roll ID",      fHdr, cHdr);
        for (String s : subjArr) {
            String label = s.length() > 13 ? s.substring(0, 13) + "." : s;
            hCell(table, label, fHdr, cHdr);
        }
        hCell(table, "Total",  fHdr, cHdr);
        hCell(table, "Status", fHdr, cHdr);

        // Data rows
        int passed = 0, failed = 0;
        long sumScore = 0;

        for (int r = 0; r < students.size(); r++) {
            StudentReport sr  = students.get(r);
            BaseColor rowBg   = (r % 2 == 0) ? BaseColor.WHITE : cAlt;
            boolean   isPass  = sr.isPassing();
            BaseColor statBg  = sr.getPassingMarks() > 0 ? (isPass ? cPass : cFail) : rowBg;
            if (sr.getPassingMarks() > 0) { if (isPass) passed++; else failed++; }

            dCell(table, sr.getStudentName(),   fCell, rowBg, Element.ALIGN_LEFT);
            dCell(table, sr.getStudentRollId(), fCell, rowBg, Element.ALIGN_CENTER);

            for (String s : subjArr) {
                StudentReport.SubjectScore ss = sr.getSubjectScores().get(s);
                if (ss != null) {
                    dCell(table, ss.obtained + "/" + ss.maxMarks, fBold, rowBg, Element.ALIGN_CENTER);
                } else {
                    dCell(table, "—", fCell, rowBg, Element.ALIGN_CENTER);
                }
            }

            dCell(table, sr.getTotalObtained() + "/" + sr.getTotalMax(), fBold, rowBg, Element.ALIGN_CENTER);

            if (sr.getPassingMarks() > 0) {
                dCell(table, isPass ? "PASS" : "FAIL", isPass ? fPass : fFail, statBg, Element.ALIGN_CENTER);
            } else {
                dCell(table, "—", fCell, rowBg, Element.ALIGN_CENTER);
            }

            sumScore += sr.getTotalObtained();
        }

        doc.add(table);

        // Summary footer
        double avg = students.size() > 0 ? (double) sumScore / students.size() : 0;
        String summaryText = "Class Average: " + String.format("%.1f", avg);
        if (passed + failed > 0) summaryText += "   |   Passed: " + passed + "   |   Failed: " + failed;
        summaryText += "   |   Total: " + students.size() + " students";

        Paragraph summary = new Paragraph(summaryText, fSub);
        summary.setSpacingBefore(10);
        summary.setAlignment(Element.ALIGN_RIGHT);
        doc.add(summary);

        Paragraph footer = new Paragraph(
            "Generated by evalAI  —  " + new java.util.Date(),
            new Font(bfNorm, 6, Font.NORMAL, new BaseColor(160, 160, 160)));
        footer.setAlignment(Element.ALIGN_CENTER);
        footer.setSpacingBefore(6);
        doc.add(footer);
    }

    private void hCell(PdfPTable t, String text, Font f, BaseColor bg) {
        PdfPCell c = new PdfPCell(new Phrase(text, f));
        c.setBackgroundColor(bg);
        c.setHorizontalAlignment(Element.ALIGN_CENTER);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(6); c.setPaddingBottom(7);
        c.setBorderColor(BaseColor.WHITE);
        c.setBorderWidth(0.5f);
        t.addCell(c);
    }

    private void dCell(PdfPTable t, String text, Font f, BaseColor bg, int align) {
        PdfPCell c = new PdfPCell(new Phrase(text != null ? text : "—", f));
        c.setBackgroundColor(bg);
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(5);
        c.setBorderColor(new BaseColor(215, 222, 235));
        c.setBorderWidth(0.3f);
        t.addCell(c);
    }
}
