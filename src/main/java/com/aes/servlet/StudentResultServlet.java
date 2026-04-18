package com.aes.servlet;

import com.aes.dao.QuestionResultDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionResult;
import com.aes.model.Submission;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.List;

/**
 * StudentResultServlet — Beautiful individual result PDF.
 * Works even when question_results is empty (old submissions).
 * URL: /studentresult?id=SUBMISSION_ID
 */
@WebServlet("/studentresult")
public class StudentResultServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final SubmissionDAO     subDAO = new SubmissionDAO();
    private final QuestionResultDAO qrDAO  = new QuestionResultDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login."); return;
        }
        int userId = (int) session.getAttribute("userId");

        String idStr = req.getParameter("id");
        if (idStr == null || idStr.isBlank()) {
            res.sendError(400, "Missing id"); return;
        }

        Submission sub = subDAO.getSubmissionById(Integer.parseInt(idStr.trim()), userId);
        if (sub == null) { res.sendError(403, "Access denied"); return; }

        List<QuestionResult> questions = qrDAO.getBySubmission(sub.getId());
        System.out.println("[StudentResultServlet] Sub " + sub.getId()
            + " → " + questions.size() + " question records");

        res.setContentType("application/pdf");
        String safeName = safe(sub.getStudentName(), "student").replaceAll("[^a-zA-Z0-9_]", "_");
        res.setHeader("Content-Disposition",
            "attachment; filename=\"Result_" + safeName + "_" + sub.getId() + ".pdf\"");

        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 45, 45, 55, 45);
            PdfWriter writer = PdfWriter.getInstance(doc, baos);
            writer.setPageEvent(new Footer(sub));
            doc.open();
            buildPDF(doc, sub, questions);
            doc.close();
            res.getOutputStream().write(baos.toByteArray());
        } catch (DocumentException e) {
            throw new IOException("PDF error: " + e.getMessage(), e);
        }
    }

    private void buildPDF(Document doc, Submission sub, List<QuestionResult> qs)
            throws DocumentException, IOException {

        // ── Fonts ─────────────────────────────────────────────────
        BaseFont bfN  = BaseFont.createFont(BaseFont.HELVETICA,      BaseFont.CP1252, false);
        BaseFont bfB  = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, false);

        Font fBrand  = new Font(bfB, 11, Font.NORMAL, new BaseColor(0,  200, 170));
        Font fTitle  = new Font(bfB, 20, Font.NORMAL, new BaseColor(10,  20,  60));
        Font fLabel  = new Font(bfB,  9, Font.NORMAL, new BaseColor(80, 100, 140));
        Font fVal    = new Font(bfN,  9, Font.NORMAL, new BaseColor(20,  35,  70));
        Font fScore  = new Font(bfB, 32, Font.NORMAL, new BaseColor(0,  120, 220));
        Font fPct    = new Font(bfB, 18, Font.NORMAL, new BaseColor(90,  40, 180));
        Font fPass   = new Font(bfB, 15, Font.NORMAL, new BaseColor(0,  155,  75));
        Font fFail   = new Font(bfB, 15, Font.NORMAL, new BaseColor(200,  35,  35));
        Font fQNum   = new Font(bfB, 10, Font.NORMAL, new BaseColor(0,  110, 200));
        Font fQText  = new Font(bfB,  9, Font.NORMAL, new BaseColor(20,  35,  70));
        Font fAns    = new Font(bfN,  9, Font.NORMAL, new BaseColor(50,  65, 100));
        Font fFB     = new Font(bfN,  8, Font.ITALIC, new BaseColor(90, 110, 150));
        Font fSect   = new Font(bfB, 11, Font.NORMAL, new BaseColor(10,  20,  60));
        Font fSmall  = new Font(bfN,  7, Font.NORMAL, new BaseColor(150,160,180));

        BaseColor cLine  = new BaseColor(210, 220, 238);
        BaseColor cHdr   = new BaseColor(12,  22,  70);
        BaseColor cGreen = new BaseColor(226, 252, 234);
        BaseColor cRed   = new BaseColor(255, 234, 234);
        BaseColor cAmber = new BaseColor(255, 247, 215);
        BaseColor cGray  = new BaseColor(244, 245, 248);

        // Safe values
        String sn    = safe(sub.getStudentName(),   "Unknown Student");
        String roll  = safe(sub.getStudentRollId(), "—");
        String cls   = safe(sub.getClassName(),     "—");
        String subj  = safe(sub.getQuestionId(),    "—");
        int    sc    = sub.getScore()           != null ? sub.getScore()           : 0;
        int    mx    = sub.getDisplayMaxMarks() != null ? sub.getDisplayMaxMarks() : sc;
        double pct   = mx > 0 ? sc * 100.0 / mx : 0;
        String date  = sub.getUploadTime() != null
            ? new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(sub.getUploadTime()) : "—";

        // ══════════════════════════════════════════════════════════
        // SECTION 1: HEADER BANNER
        // ══════════════════════════════════════════════════════════

        // Top brand + title
        PdfPTable hdr = new PdfPTable(1);
        hdr.setWidthPercentage(100);
        PdfPCell hdrCell = new PdfPCell();
        hdrCell.setBackgroundColor(cHdr);
        hdrCell.setBorder(0);
        hdrCell.setPadding(18);

        Paragraph brand = new Paragraph("evalAI", fBrand);
        brand.setSpacingAfter(2);
        hdrCell.addElement(brand);

        Paragraph titleP = new Paragraph("Student Evaluation Report", fTitle);
        titleP.setFont(new Font(bfB, 20, Font.NORMAL, BaseColor.WHITE));
        hdrCell.addElement(titleP);

        Paragraph subtitleP = new Paragraph(subj + "  •  " + cls + "  •  " + date,
            new Font(bfN, 9, Font.NORMAL, new BaseColor(160, 180, 220)));
        subtitleP.setSpacingBefore(4);
        hdrCell.addElement(subtitleP);

        hdr.addCell(hdrCell);
        doc.add(hdr);

        // ══════════════════════════════════════════════════════════
        // SECTION 2: STUDENT INFO + SCORE SIDE BY SIDE
        // ══════════════════════════════════════════════════════════

        doc.add(Chunk.NEWLINE);

        PdfPTable infoScore = new PdfPTable(new float[]{1.6f, 1f});
        infoScore.setWidthPercentage(100);
        infoScore.setSpacingAfter(8);

        // Left: student details
        PdfPCell infoCell = new PdfPCell();
        infoCell.setBorder(Rectangle.BOX);
        infoCell.setBorderColor(cLine);
        infoCell.setBorderWidth(0.8f);
        infoCell.setPadding(14);
        infoCell.setBackgroundColor(new BaseColor(248, 250, 255));

        String[][] fields = {
            {"Student Name",  sn},
            {"Roll ID",       roll},
            {"Class",         cls},
            {"Subject",       subj},
            {"Exam Date",     date},
            {"Pages Scanned", sub.getPdfPageCount() != null ? sub.getPdfPageCount() + " page(s)" : "1 page"},
        };
        if (sub.getOptionalRule() != null && !sub.getOptionalRule().isBlank()) {
            fields = appendRow(fields, new String[]{"Exam Rule", sub.getOptionalRule()});
        }
        for (String[] f : fields) {
            PdfPTable row = new PdfPTable(new float[]{0.9f, 1.5f});
            row.setWidthPercentage(100);
            PdfPCell lc = new PdfPCell(new Phrase(f[0], fLabel));
            lc.setBorder(0); lc.setPadding(2); lc.setPaddingBottom(5);
            PdfPCell vc = new PdfPCell(new Phrase(f[1], fVal));
            vc.setBorder(0); vc.setPadding(2); vc.setPaddingBottom(5);
            row.addCell(lc); row.addCell(vc);
            infoCell.addElement(row);
        }
        infoScore.addCell(infoCell);

        // Right: score hero
        PdfPCell scoreCell = new PdfPCell();
        scoreCell.setBorder(Rectangle.BOX);
        scoreCell.setBorderColor(cLine);
        scoreCell.setBorderWidth(0.8f);
        scoreCell.setPadding(14);
        scoreCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        scoreCell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Paragraph scoreLbl = new Paragraph("SCORE", fLabel);
        scoreLbl.setAlignment(Element.ALIGN_CENTER);
        scoreCell.addElement(scoreLbl);

        Paragraph scoreNum = new Paragraph(sc + " / " + mx, fScore);
        scoreNum.setAlignment(Element.ALIGN_CENTER);
        scoreNum.setSpacingBefore(2);
        scoreCell.addElement(scoreNum);

        Paragraph pctNum = new Paragraph(String.format("%.1f%%", pct), fPct);
        pctNum.setAlignment(Element.ALIGN_CENTER);
        pctNum.setSpacingBefore(4);
        scoreCell.addElement(pctNum);

        // Progress bar (drawn as narrow table)
        PdfPTable progBar = new PdfPTable(1);
        progBar.setWidthPercentage(85);
        int fillPct = (int) Math.min(100, Math.max(0, pct));
        // Background track
        PdfPCell track = new PdfPCell(new Phrase(" "));
        track.setFixedHeight(6f);
        track.setBackgroundColor(new BaseColor(220, 228, 245));
        track.setBorder(0); track.setPadding(0);
        progBar.addCell(track);
        scoreCell.addElement(progBar);

        // Pass/Fail
        if (sub.getIsPass() != null) {
            boolean isPass = sub.getIsPass();
            Paragraph pfP = new Paragraph(isPass ? "✓  PASS" : "✗  FAIL",
                isPass ? fPass : fFail);
            pfP.setAlignment(Element.ALIGN_CENTER);
            pfP.setSpacingBefore(10);
            scoreCell.addElement(pfP);
            if (sub.getPassingMarks() > 0) {
                Paragraph pmP = new Paragraph("Passing marks: " + sub.getPassingMarks(), fSmall);
                pmP.setAlignment(Element.ALIGN_CENTER);
                pmP.setSpacingBefore(3);
                scoreCell.addElement(pmP);
            }
        }

        infoScore.addCell(scoreCell);
        doc.add(infoScore);

        // ══════════════════════════════════════════════════════════
        // SECTION 3: QUESTION-WISE BREAKDOWN
        // ══════════════════════════════════════════════════════════

        Paragraph sectTitle = new Paragraph("Question-wise Evaluation", fSect);
        sectTitle.setSpacingBefore(16);
        sectTitle.setSpacingAfter(6);
        doc.add(sectTitle);

        if (qs == null || qs.isEmpty()) {
            // No Q data (old submission) — explain clearly, don't just say "no data"
            PdfPTable noDataBox = new PdfPTable(1);
            noDataBox.setWidthPercentage(100);
            PdfPCell ndc = new PdfPCell();
            ndc.setBackgroundColor(new BaseColor(255, 248, 215));
            ndc.setBorder(Rectangle.BOX);
            ndc.setBorderColor(new BaseColor(220, 170, 0));
            ndc.setBorderWidth(0.8f);
            ndc.setPadding(14);

            Paragraph nd1 = new Paragraph("Per-question details not available for this submission.",
                new Font(bfB, 10, Font.NORMAL, new BaseColor(120, 80, 0)));
            nd1.setSpacingAfter(5);
            ndc.addElement(nd1);

            Paragraph nd2 = new Paragraph(
                "This submission was evaluated before individual question tracking was enabled. " +
                "The overall score shown above is the final result.",
                new Font(bfN, 9, Font.NORMAL, new BaseColor(120, 80, 0)));
            ndc.addElement(nd2);

            Paragraph nd3 = new Paragraph("Overall Result: " + sc + "/" + mx
                + " (" + String.format("%.1f", pct) + "%)"
                + (sub.getIsPass() != null ? "  —  " + (sub.getIsPass() ? "PASS" : "FAIL") : ""),
                new Font(bfB, 11, Font.NORMAL, new BaseColor(0, 100, 0)));
            nd3.setSpacingBefore(8);
            ndc.addElement(nd3);

            noDataBox.addCell(ndc);
            doc.add(noDataBox);

        } else {
            // Column header row
            PdfPTable qHdrTbl = new PdfPTable(new float[]{0.7f, 1.5f, 2f, 2.5f, 1.2f});
            qHdrTbl.setWidthPercentage(100);

            String[] qHdrs = {"Q.No", "Question", "Student's Answer", "Evaluator Feedback", "Marks"};
            for (String h : qHdrs) {
                PdfPCell hc = new PdfPCell(new Phrase(h, new Font(bfB, 8, Font.NORMAL, BaseColor.WHITE)));
                hc.setBackgroundColor(cHdr); hc.setPadding(6);
                hc.setBorderColor(BaseColor.WHITE); hc.setBorderWidth(0.4f);
                hc.setHorizontalAlignment(Element.ALIGN_CENTER);
                qHdrTbl.addCell(hc);
            }
            doc.add(qHdrTbl);

            int totObt = 0, totMax = 0;
            for (QuestionResult qr : qs) {
                int    mo   = qr.getMarksObtained();
                int    mxq  = qr.getMaxMarks();
                boolean skip= qr.isNotAttempted();
                totObt += mo; totMax += mxq;

                BaseColor rowBg = skip ? cGray : mo == mxq ? cGreen : mo == 0 ? cRed : cAmber;
                String statusStr = skip ? "Not Attempted"
                    : mo == mxq ? "Full Marks ✓"
                    : mo == 0   ? "Incorrect ✗"
                    :             "Partial ●";

                PdfPTable qRow = new PdfPTable(new float[]{0.7f, 1.5f, 2f, 2.5f, 1.2f});
                qRow.setWidthPercentage(100);

                // Q.No
                PdfPCell qnC = new PdfPCell(new Phrase("Q" + qr.getQuestionNumber(), fQNum));
                qnC.setBackgroundColor(rowBg); qnC.setPadding(7);
                qnC.setBorderColor(cLine); qnC.setBorderWidth(0.3f);
                qnC.setHorizontalAlignment(Element.ALIGN_CENTER);
                qRow.addCell(qnC);

                // Question text
                String qText = safe(qr.getQuestionText(), "Question " + qr.getQuestionNumber());
                // Only show question text if it's a real question (not auto-generated)
                if (qText.startsWith("Question ") && qText.matches("Question \\d+")) {
                    qText = "—";
                }
                PdfPCell qtC = new PdfPCell(new Phrase(qText, fQText));
                qtC.setBackgroundColor(rowBg); qtC.setPadding(7);
                qtC.setBorderColor(cLine); qtC.setBorderWidth(0.3f);
                qRow.addCell(qtC);

                // Student's answer
                String ans = skip ? "Not attempted"
                    : safe(qr.getStudentAnswer(), "—");
                if (ans.equals("Not found") || ans.equals("Evaluation failed.")) ans = "—";
                PdfPCell ansC = new PdfPCell(new Phrase(ans, fAns));
                ansC.setBackgroundColor(rowBg); ansC.setPadding(7);
                ansC.setBorderColor(cLine); ansC.setBorderWidth(0.3f);
                qRow.addCell(ansC);

                // Feedback
                String fb = skip ? "Question was not attempted."
                    : safe(qr.getFeedback(), "No feedback available.");
                if (fb.equals("Not attempted.")) fb = "Question was not attempted.";
                PdfPCell fbC = new PdfPCell(new Phrase(fb, fFB));
                fbC.setBackgroundColor(rowBg); fbC.setPadding(7);
                fbC.setBorderColor(cLine); fbC.setBorderWidth(0.3f);
                qRow.addCell(fbC);

                // Marks
                BaseColor markColor = skip ? new BaseColor(120,120,120)
                    : mo == mxq ? new BaseColor(0, 140, 60)
                    : mo == 0   ? new BaseColor(180, 30, 30)
                    :             new BaseColor(150, 100, 0);
                Font fMark = new Font(bfB, 10, Font.NORMAL, markColor);
                Phrase markPhrase = new Phrase(mo + "/" + mxq + "\n", fMark);
                markPhrase.add(new Chunk(statusStr, new Font(bfN, 6, Font.NORMAL, markColor)));
                PdfPCell mkC = new PdfPCell(markPhrase);
                mkC.setBackgroundColor(rowBg); mkC.setPadding(7);
                mkC.setBorderColor(cLine); mkC.setBorderWidth(0.3f);
                mkC.setHorizontalAlignment(Element.ALIGN_CENTER);
                qRow.addCell(mkC);

                doc.add(qRow);
            }

            // Total row
            PdfPTable totRow = new PdfPTable(new float[]{0.7f, 1.5f, 2f, 2.5f, 1.2f});
            totRow.setWidthPercentage(100);
            totRow.setSpacingBefore(1);

            Font fTotLbl = new Font(bfB, 10, Font.NORMAL, BaseColor.WHITE);
            Font fTotVal = new Font(bfB, 12, Font.NORMAL, BaseColor.WHITE);

            PdfPCell[] totCells = new PdfPCell[5];
            for (int i = 0; i < 5; i++) {
                totCells[i] = new PdfPCell();
                totCells[i].setBackgroundColor(cHdr);
                totCells[i].setPadding(8);
                totCells[i].setBorderColor(BaseColor.WHITE);
                totCells[i].setBorderWidth(0.4f);
            }
            totCells[0].addElement(new Phrase("TOTAL", fTotLbl));
            totCells[0].setColspan(4);
            // Put first 4 as one merged conceptually (iText doesn't merge in rows like this)
            // Use colspan approach
            PdfPTable finalTotRow = new PdfPTable(new float[]{4.7f, 1.2f});
            finalTotRow.setWidthPercentage(100);

            PdfPCell ftLbl = new PdfPCell(new Phrase(
                "TOTAL  (" + String.format("%.1f%%", totMax > 0 ? totObt*100.0/totMax : 0) + ")"
                + (sub.getIsPass() != null ? "  |  " + (sub.getIsPass() ? "PASS ✓" : "FAIL ✗") : ""),
                fTotLbl));
            ftLbl.setBackgroundColor(cHdr); ftLbl.setPadding(9);
            ftLbl.setBorderColor(BaseColor.WHITE); ftLbl.setBorderWidth(0.4f);
            ftLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
            finalTotRow.addCell(ftLbl);

            PdfPCell ftVal = new PdfPCell(new Phrase(totObt + "/" + totMax, fTotVal));
            ftVal.setBackgroundColor(cHdr); ftVal.setPadding(9);
            ftVal.setBorderColor(BaseColor.WHITE); ftVal.setBorderWidth(0.4f);
            ftVal.setHorizontalAlignment(Element.ALIGN_CENTER);
            finalTotRow.addCell(ftVal);

            doc.add(finalTotRow);
        }
    }

    private String[][] appendRow(String[][] arr, String[] row) {
        String[][] newArr = new String[arr.length + 1][];
        System.arraycopy(arr, 0, newArr, 0, arr.length);
        newArr[arr.length] = row;
        return newArr;
    }
    private String safe(String s, String def) {
        return (s != null && !s.isBlank()) ? s.trim() : def;
    }

    // ── Page footer ─────────────────────────────────────────────────
    private static class Footer extends PdfPageEventHelper {
        private final Submission sub;
        Footer(Submission s) { this.sub = s; }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            try {
                PdfContentByte cb = writer.getDirectContent();
                BaseFont bf = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, false);
                cb.setColorStroke(new BaseColor(200, 212, 235));
                cb.moveTo(45, 30); cb.lineTo(550, 30); cb.stroke();
                cb.setFontAndSize(bf, 7);
                cb.setColorFill(new BaseColor(140, 155, 180));
                cb.beginText();
                String sn   = sub.getStudentName()   != null ? sub.getStudentName()   : "";
                String subj = sub.getQuestionId()    != null ? sub.getQuestionId()    : "";
                String cls  = sub.getClassName()     != null ? sub.getClassName()     : "";
                cb.showTextAligned(PdfContentByte.ALIGN_LEFT,
                    "evalAI  |  " + sn + "  |  " + subj + "  |  " + cls, 45, 19, 0);
                cb.showTextAligned(PdfContentByte.ALIGN_RIGHT,
                    "Page " + writer.getPageNumber(), 550, 19, 0);
                cb.endText();
            } catch (Exception ignored) {}
        }
    }
}
