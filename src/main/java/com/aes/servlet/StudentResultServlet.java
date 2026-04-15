package com.aes.servlet;

import com.aes.dao.QuestionResultDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionResult;
import com.aes.model.Submission;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;
import com.itextpdf.text.pdf.draw.LineSeparator;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.List;

/**
 * StudentResultServlet — Individual student result PDF with full Q&A breakdown.
 * URL: /studentresult?id=SUBMISSION_ID
 *
 * PDF contains:
 *  - Student name, roll, class, subject, date
 *  - Score, percentage, pass/fail
 *  - Per-question: question text, student's answer, marks, feedback
 *  - Summary at end
 */
@WebServlet("/studentresult")
public class StudentResultServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final SubmissionDAO     submissionDAO     = new SubmissionDAO();
    private final QuestionResultDAO questionResultDAO = new QuestionResultDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login.");
            return;
        }
        int userId = (int) session.getAttribute("userId");

        String idParam = req.getParameter("id");
        if (idParam == null || idParam.isBlank()) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing id.");
            return;
        }

        int submissionId;
        try { submissionId = Integer.parseInt(idParam.trim()); }
        catch (NumberFormatException e) {
            res.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid id."); return;
        }

        Submission sub = submissionDAO.getSubmissionById(submissionId, userId);
        if (sub == null) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "Access denied."); return;
        }

        List<QuestionResult> questions = questionResultDAO.getBySubmission(submissionId);

        // Generate PDF
        res.setContentType("application/pdf");
        String safeName = (sub.getStudentName() != null)
            ? sub.getStudentName().replaceAll("[^a-zA-Z0-9_\\-]", "_") : "student";
        String fileName = "Result_" + safeName + "_" + submissionId + ".pdf";
        res.setHeader("Content-Disposition", "attachment; filename=\"" + fileName + "\"");

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 40, 40, 50, 40);
            PdfWriter writer = PdfWriter.getInstance(doc, baos);
            writer.setPageEvent(new HeaderFooter(sub));
            doc.open();
            buildStudentPDF(doc, sub, questions);
            doc.close();
            res.getOutputStream().write(baos.toByteArray());
        } catch (DocumentException e) {
            throw new IOException("PDF error: " + e.getMessage(), e);
        }
    }

    // ─── PDF CONTENT ────────────────────────────────────────────────

    private void buildStudentPDF(Document doc, Submission sub, List<QuestionResult> questions)
            throws DocumentException, IOException {

        BaseFont bfN = BaseFont.createFont(BaseFont.HELVETICA,      BaseFont.CP1252, false);
        BaseFont bfB = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);

        Font fTitle   = new Font(bfB, 18, Font.NORMAL, new BaseColor(10, 20, 60));
        Font fSub     = new Font(bfN, 10, Font.NORMAL, new BaseColor(80, 95, 130));
        Font fLabel   = new Font(bfB,  9, Font.NORMAL, new BaseColor(80, 95, 130));
        Font fVal     = new Font(bfN,  9, Font.NORMAL, new BaseColor(20, 30, 60));
        Font fQNum    = new Font(bfB, 11, Font.NORMAL, new BaseColor(0, 100, 200));
        Font fQText   = new Font(bfB,  9, Font.NORMAL, new BaseColor(20, 30, 60));
        Font fQBody   = new Font(bfN,  9, Font.NORMAL, new BaseColor(40, 50, 80));
        Font fFB      = new Font(bfN,  8, Font.ITALIC, new BaseColor(80, 95, 130));
        Font fPass    = new Font(bfB, 13, Font.NORMAL, new BaseColor(0, 160, 80));
        Font fFail    = new Font(bfB, 13, Font.NORMAL, new BaseColor(200, 40, 40));
        Font fScore   = new Font(bfB, 22, Font.NORMAL, new BaseColor(0, 120, 220));

        BaseColor cLine  = new BaseColor(220, 228, 240);
        BaseColor cQBg   = new BaseColor(245, 248, 255);
        BaseColor cGreen = new BaseColor(230, 252, 238);
        BaseColor cRed   = new BaseColor(255, 238, 238);
        BaseColor cAmber = new BaseColor(255, 248, 225);

        String sn   = safe(sub.getStudentName(),   "Unknown Student");
        String roll = safe(sub.getStudentRollId(), "—");
        String cls  = safe(sub.getClassName(),     "—");
        String subj = safe(sub.getQuestionId(),    "—");
        int    sc   = sub.getScore()           != null ? sub.getScore()           : 0;
        int    mx   = sub.getDisplayMaxMarks() != null ? sub.getDisplayMaxMarks() : sc;
        double pct  = mx > 0 ? sc * 100.0 / mx : 0;
        String date = sub.getUploadTime() != null
            ? new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(sub.getUploadTime()) : "—";

        // ── Title ──────────────────────────────────────────────────
        Paragraph title = new Paragraph("evalAI — Student Evaluation Report", fTitle);
        title.setAlignment(Element.ALIGN_CENTER);
        title.setSpacingAfter(4);
        doc.add(title);

        addHRule(doc, cLine);

        // ── Student info table ─────────────────────────────────────
        PdfPTable info = new PdfPTable(4);
        info.setWidthPercentage(100);
        info.setWidths(new float[]{1.2f, 2f, 1.2f, 2f});
        info.setSpacingBefore(8); info.setSpacingAfter(8);

        addInfoCell(info, "Student Name",  fLabel, fVal, sn);
        addInfoCell(info, "Roll ID",       fLabel, fVal, roll);
        addInfoCell(info, "Class",         fLabel, fVal, cls);
        addInfoCell(info, "Subject",       fLabel, fVal, subj);
        addInfoCell(info, "Date",          fLabel, fVal, date);
        addInfoCell(info, "Pages",         fLabel, fVal,
            sub.getPdfPageCount() != null ? sub.getPdfPageCount() + " page(s)" : "—");
        if (sub.getOptionalRule() != null && !sub.getOptionalRule().isBlank()) {
            addInfoCell(info, "Exam Rule", fLabel, fVal, sub.getOptionalRule());
            addInfoCell(info, "",          fLabel, fVal, "");
        }
        doc.add(info);

        addHRule(doc, cLine);

        // ── Score hero ─────────────────────────────────────────────
        PdfPTable scoreRow = new PdfPTable(3);
        scoreRow.setWidthPercentage(100);
        scoreRow.setWidths(new float[]{2f, 2f, 2f});
        scoreRow.setSpacingBefore(6); scoreRow.setSpacingAfter(6);

        // Score
        PdfPCell scCell = new PdfPCell();
        scCell.setBorder(0); scCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        Paragraph scP = new Paragraph(sc + "/" + mx, fScore);
        scP.setAlignment(Element.ALIGN_CENTER);
        scCell.addElement(scP);
        Paragraph scLbl = new Paragraph("SCORE", fLabel);
        scLbl.setAlignment(Element.ALIGN_CENTER);
        scCell.addElement(scLbl);
        scoreRow.addCell(scCell);

        // Percentage
        PdfPCell pctCell = new PdfPCell();
        pctCell.setBorder(0); pctCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        Font fPct = new Font(bfB, 22, Font.NORMAL, new BaseColor(100, 50, 200));
        Paragraph pctP = new Paragraph(String.format("%.1f%%", pct), fPct);
        pctP.setAlignment(Element.ALIGN_CENTER);
        pctCell.addElement(pctP);
        Paragraph pctLbl = new Paragraph("PERCENTAGE", fLabel);
        pctLbl.setAlignment(Element.ALIGN_CENTER);
        pctCell.addElement(pctLbl);
        scoreRow.addCell(pctCell);

        // Pass/Fail
        PdfPCell pfCell = new PdfPCell();
        pfCell.setBorder(0);
        if (sub.getIsPass() != null) {
            boolean pass   = sub.getIsPass();
            Font pfFont    = pass ? fPass : fFail;
            BaseColor pfBg = pass ? cGreen : cRed;
            pfCell.setBackgroundColor(pfBg);
            pfCell.setBorderColor(pass ? new BaseColor(0,180,80) : new BaseColor(200,50,50));
            pfCell.setBorderWidth(1f); pfCell.setBorder(Rectangle.BOX);
            Paragraph pfP = new Paragraph(pass ? "✓ PASS" : "✗ FAIL", pfFont);
            pfP.setAlignment(Element.ALIGN_CENTER);
            pfCell.addElement(pfP);
            if (sub.getPassingMarks() > 0) {
                Paragraph pmP = new Paragraph("Pass marks: " + sub.getPassingMarks(), fLabel);
                pmP.setAlignment(Element.ALIGN_CENTER);
                pfCell.addElement(pmP);
            }
        } else {
            Paragraph pfP = new Paragraph("—", fSub);
            pfP.setAlignment(Element.ALIGN_CENTER);
            pfCell.addElement(pfP);
        }
        scoreRow.addCell(pfCell);
        doc.add(scoreRow);

        addHRule(doc, cLine);

        // ── Question breakdown ─────────────────────────────────────
        if (questions.isEmpty()) {
            Paragraph noQ = new Paragraph("No per-question breakdown available for this submission.", fFB);
            noQ.setSpacingBefore(10);
            doc.add(noQ);
            return;
        }

        Paragraph qTitle = new Paragraph("Question-wise Evaluation", new Font(bfB, 12, Font.NORMAL, new BaseColor(10,20,60)));
        qTitle.setSpacingBefore(8); qTitle.setSpacingAfter(6);
        doc.add(qTitle);

        int totalObt = 0, totalMax = 0;
        int qIdx = 0;
        for (QuestionResult qr : questions) {
            qIdx++;
            int mo  = qr.getMarksObtained();
            int mxq = qr.getMaxMarks();
            totalObt += mo; totalMax += mxq;
            boolean skipped = qr.isNotAttempted();
            double  qpct    = mxq > 0 ? mo * 100.0 / mxq : 0;
            BaseColor qBg   = skipped ? new BaseColor(248,248,248)
                             : mo == mxq ? cGreen : mo == 0 ? cRed : cAmber;

            PdfPTable qCard = new PdfPTable(1);
            qCard.setWidthPercentage(100);
            qCard.setSpacingBefore(5);

            PdfPCell card = new PdfPCell();
            card.setBackgroundColor(qBg);
            card.setBorderColor(cLine);
            card.setBorderWidth(0.5f);
            card.setPadding(8);

            // Q header: Q1 [1/1] CORRECT
            String statusText = skipped ? "NOT ATTEMPTED"
                : mo == mxq ? "FULL MARKS" : mo == 0 ? "INCORRECT" : "PARTIAL";
            BaseColor statusColor = skipped ? new BaseColor(120,120,120)
                : mo == mxq ? new BaseColor(0,140,60)
                : mo == 0   ? new BaseColor(180,30,30)
                :             new BaseColor(160,110,0);

            Font fStatus = new Font(bfB, 8, Font.NORMAL, statusColor);
            Chunk qLabel  = new Chunk("Q" + qr.getQuestionNumber() + "  ", fQNum);
            Chunk qScore  = new Chunk("[" + mo + "/" + mxq + " marks]  ", new Font(bfB, 9, Font.NORMAL, new BaseColor(60,60,80)));
            Chunk qStatus = new Chunk(statusText, fStatus);
            Paragraph qHeader = new Paragraph();
            qHeader.add(qLabel); qHeader.add(qScore); qHeader.add(qStatus);
            card.addElement(qHeader);

            // Question text
            if (qr.getQuestionText() != null && !qr.getQuestionText().isBlank()
                    && !qr.getQuestionText().startsWith("Question ")) {
                Paragraph qText = new Paragraph("Question: " + qr.getQuestionText(), fQText);
                qText.setSpacingBefore(4);
                card.addElement(qText);
            }

            // Student's answer
            String ans = safe(qr.getStudentAnswer(), "—");
            if (!skipped && !ans.equals("—") && !ans.equals("Not found") && !ans.equals("Evaluation failed.")) {
                Paragraph ansLbl = new Paragraph("Student's Answer:", fLabel);
                ansLbl.setSpacingBefore(4);
                card.addElement(ansLbl);
                Paragraph ansP = new Paragraph(ans, fQBody);
                card.addElement(ansP);
            }

            // Feedback
            String fb = safe(qr.getFeedback(), "");
            if (!fb.isBlank() && !fb.equals("Not attempted.")) {
                Paragraph fbLbl = new Paragraph("Evaluator's Feedback:", fLabel);
                fbLbl.setSpacingBefore(4);
                card.addElement(fbLbl);
                Paragraph fbP = new Paragraph(fb, fFB);
                card.addElement(fbP);
            }

            if (skipped) {
                Paragraph skipP = new Paragraph("This question was not attempted by the student.", fFB);
                skipP.setSpacingBefore(4);
                card.addElement(skipP);
            }

            qCard.addCell(card);
            doc.add(qCard);
        }

        // ── Total row ──────────────────────────────────────────────
        addHRule(doc, cLine);
        PdfPTable totalRow = new PdfPTable(2);
        totalRow.setWidthPercentage(100);
        totalRow.setSpacingBefore(4);

        PdfPCell tLbl = new PdfPCell(new Phrase("TOTAL SCORE", new Font(bfB, 11, Font.NORMAL, new BaseColor(20,30,60))));
        tLbl.setBorder(0); tLbl.setPadding(6);
        totalRow.addCell(tLbl);

        Font fTotScore = new Font(bfB, 14, Font.NORMAL, new BaseColor(0, 100, 200));
        PdfPCell tVal = new PdfPCell(new Phrase(
            totalObt + " / " + totalMax + "   (" + String.format("%.1f", (totalMax>0?(totalObt*100.0/totalMax):0)) + "%)",
            fTotScore));
        tVal.setBorder(0); tVal.setPadding(6);
        tVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
        totalRow.addCell(tVal);
        doc.add(totalRow);
    }

    // ─── HELPERS ────────────────────────────────────────────────────

    private void addHRule(Document doc, BaseColor color) throws DocumentException {
        LineSeparator ls = new LineSeparator();
        ls.setLineColor(color); ls.setLineWidth(0.5f);
        doc.add(new Chunk(ls));
    }

    private void addInfoCell(PdfPTable t, String label, Font fLabel, Font fVal, String value) {
        PdfPCell lc = new PdfPCell(new Phrase(label, fLabel));
        lc.setBorder(0); lc.setPadding(4); lc.setPaddingBottom(2);
        t.addCell(lc);
        PdfPCell vc = new PdfPCell(new Phrase(value, fVal));
        vc.setBorder(0); vc.setPadding(4); vc.setPaddingBottom(2);
        t.addCell(vc);
    }

    private String safe(String s, String def) {
        return (s != null && !s.isBlank()) ? s.trim() : def;
    }

    // ─── HEADER/FOOTER ──────────────────────────────────────────────

    private static class HeaderFooter extends PdfPageEventHelper {
        private final Submission sub;
        HeaderFooter(Submission s) { this.sub = s; }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            try {
                PdfContentByte cb = writer.getDirectContent();
                BaseFont bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, false);

                // Footer line
                cb.setColorStroke(new BaseColor(200, 210, 230));
                cb.moveTo(40, 30); cb.lineTo(555, 30); cb.stroke();

                // Footer text
                cb.setFontAndSize(bf, 7);
                cb.setColorFill(new BaseColor(140,150,170));
                cb.beginText();
                cb.showTextAligned(PdfContentByte.ALIGN_LEFT,
                    "evalAI Evaluation Report  |  " + safe(sub.getStudentName(),"") + "  |  " + safe(sub.getQuestionId(),""),
                    40, 20, 0);
                cb.showTextAligned(PdfContentByte.ALIGN_RIGHT,
                    "Page " + writer.getPageNumber(),
                    555, 20, 0);
                cb.endText();
            } catch (Exception ignored) {}
        }

        private String safe(String s, String d) {
            return (s != null && !s.isBlank()) ? s : d;
        }
    }
}
