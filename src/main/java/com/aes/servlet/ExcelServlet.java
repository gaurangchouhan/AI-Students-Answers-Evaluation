package com.aes.servlet;

import com.aes.dao.QuestionResultDAO;
import com.aes.dao.ReportDAO;
import com.aes.dao.SubmissionDAO;
import com.aes.model.QuestionResult;
import com.aes.model.StudentReport;
import com.aes.model.Submission;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * ExcelServlet — Generates .xlsx files.
 *
 * /excel?type=student&id=42           → Individual student Q-wise result
 * /excel?type=class&class=4th+sem+B   → Class report with all columns
 *
 * Class report columns:
 *   S.No | Student Name | Roll ID | Subject1 | Subject2 | ... | Total | % | Pass/Fail
 *
 *   Marks format:
 *     - Pass: "4/5"
 *     - Fail: "4/5 (F)"   ← F in brackets for failed subjects
 */
@WebServlet("/excel")
public class ExcelServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final SubmissionDAO     subDAO  = new SubmissionDAO();
    private final QuestionResultDAO qrDAO   = new QuestionResultDAO();
    private final ReportDAO         repDAO  = new ReportDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res)
            throws IOException {

        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Please login."); return;
        }
        int    teacherId   = (int)    session.getAttribute("userId");
        String teacherName = (String) session.getAttribute("userName");
        if (teacherName == null) teacherName = "Teacher";

        String type = t(req.getParameter("type"));
        if ("class".equals(type)) {
            classExcel(req, res, teacherId, teacherName);
        } else {
            studentExcel(req, res, teacherId);
        }
    }

    // ════════════════════════════════════════════════════════════════
    // INDIVIDUAL STUDENT EXCEL
    // ════════════════════════════════════════════════════════════════

    private void studentExcel(HttpServletRequest req, HttpServletResponse res, int teacherId)
            throws IOException {

        String idStr = t(req.getParameter("id"));
        if (idStr.isEmpty()) { res.sendError(400, "Missing id"); return; }

        Submission sub = subDAO.getSubmissionById(Integer.parseInt(idStr), teacherId);
        if (sub == null) { res.sendError(403, "Access denied"); return; }

        List<QuestionResult> qs = qrDAO.getBySubmission(sub.getId());

        String sn   = safe(sub.getStudentName(),   "Unknown");
        String roll = safe(sub.getStudentRollId(), "—");
        String cls  = safe(sub.getClassName(),     "—");
        String subj = safe(sub.getQuestionId(),    "—");
        int    sc   = sub.getScore()           != null ? sub.getScore()           : 0;
        int    mx   = sub.getDisplayMaxMarks() != null ? sub.getDisplayMaxMarks() : sc;
        double pct  = mx > 0 ? sc * 100.0 / mx : 0;

        XSSFWorkbook wb = new XSSFWorkbook();
        XSSFSheet    sh = wb.createSheet("Result");

        sh.setColumnWidth(0, 3500);   // Q.No
        sh.setColumnWidth(1, 13000);  // Question
        sh.setColumnWidth(2, 13000);  // Answer
        sh.setColumnWidth(3, 3800);   // Marks
        sh.setColumnWidth(4, 3800);   // Max
        sh.setColumnWidth(5, 3500);   // %
        sh.setColumnWidth(6, 13000);  // Feedback

        // Styles
        CellStyle titleSt = titleStyle(wb);
        CellStyle hdrSt   = headerStyle(wb);
        CellStyle lblSt   = labelStyle(wb);
        CellStyle valSt   = valueStyle(wb);
        CellStyle numSt   = numStyle(wb);
        CellStyle wrapSt  = wrapStyle(wb);

        CellStyle greenSt  = colorStyle(wb, new byte[]{(byte)220,(byte)250,(byte)230}, false);
        CellStyle redSt    = colorStyle(wb, new byte[]{(byte)255,(byte)232,(byte)232}, false);
        CellStyle amberSt  = colorStyle(wb, new byte[]{(byte)255,(byte)245,(byte)210}, false);
        CellStyle graySt   = colorStyle(wb, new byte[]{(byte)245,(byte)245,(byte)245}, false);
        CellStyle wrapGrn  = colorStyle(wb, new byte[]{(byte)220,(byte)250,(byte)230}, true);
        CellStyle wrapRed  = colorStyle(wb, new byte[]{(byte)255,(byte)232,(byte)232}, true);
        CellStyle wrapAmb  = colorStyle(wb, new byte[]{(byte)255,(byte)245,(byte)210}, true);
        CellStyle wrapGry  = colorStyle(wb, new byte[]{(byte)245,(byte)245,(byte)245}, true);

        int row = 0;

        // Title
        sh.createRow(row).setHeight((short)700);
        Cell tc = sh.getRow(row).createCell(0);
        tc.setCellValue("evalAI — Student Evaluation Result");
        tc.setCellStyle(titleSt);
        sh.addMergedRegion(new CellRangeAddress(row, row, 0, 6));
        row += 2;

        // Info
        String[][] info = {
            {"Student Name", sn,   "Roll ID",    roll},
            {"Class",        cls,  "Subject",    subj},
            {"Score",  sc+"/"+mx,  "Percentage", String.format("%.1f%%",pct)},
            {"Status", sub.getIsPass()!=null?(sub.getIsPass()?"PASS":"FAIL"):"—",
             "Pass Marks", sub.getPassingMarks()>0?sub.getPassingMarks()+"":"Not set"},
            {"Date", sub.getUploadTime()!=null?new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(sub.getUploadTime()):"—",
             "Pages", sub.getPdfPageCount()!=null?sub.getPdfPageCount()+" page(s)":"1"},
        };
        for (String[] inf : info) {
            Row ri = sh.createRow(row++);
            setCell(ri, 0, inf[0], lblSt);  setCell(ri, 1, inf[1], valSt);
            setCell(ri, 2, inf[2], lblSt);  setCell(ri, 3, inf[3], valSt);
        }
        if (sub.getOptionalRule()!=null&&!sub.getOptionalRule().isBlank()) {
            Row or2 = sh.createRow(row++);
            setCell(or2, 0, "Exam Rule", lblSt);
            setCell(or2, 1, sub.getOptionalRule(), valSt);
            sh.addMergedRegion(new CellRangeAddress(row-1,row-1,1,6));
        }
        row++;

        // Column headers
        Row hRow = sh.createRow(row++); hRow.setHeight((short)520);
        String[] hdrs = {"Q.No","Question Text","Student's Answer","Marks Obtained","Max Marks","%","Evaluator Feedback"};
        for (int i = 0; i < hdrs.length; i++) { Cell hc = hRow.createCell(i); hc.setCellValue(hdrs[i]); hc.setCellStyle(hdrSt); }

        // Q rows
        if (qs.isEmpty()) {
            Row nr = sh.createRow(row++);
            setCell(nr, 0, "No per-question breakdown available.", wrapSt);
            sh.addMergedRegion(new CellRangeAddress(row-1,row-1,0,6));
        } else {
            for (QuestionResult qr : qs) {
                Row qRow = sh.createRow(row++); qRow.setHeight((short)650);
                boolean skip = qr.isNotAttempted();
                int mo = qr.getMarksObtained(), mxq = qr.getMaxMarks();
                double qpct = mxq > 0 ? mo*100.0/mxq : 0;
                CellStyle bg   = skip?graySt :mo==mxq?greenSt:mo==0?redSt:amberSt;
                CellStyle wbg  = skip?wrapGry:mo==mxq?wrapGrn:mo==0?wrapRed:wrapAmb;

                setCell(qRow, 0, "Q"+qr.getQuestionNumber(), bg);
                setCell(qRow, 1, safe(qr.getQuestionText(),"Question "+qr.getQuestionNumber()), wbg);
                setCell(qRow, 2, skip?"NOT ATTEMPTED":safe(qr.getStudentAnswer(),"—"), wbg);
                qRow.createCell(3).setCellValue(mo); qRow.getCell(3).setCellStyle(numSt);
                qRow.createCell(4).setCellValue(mxq); qRow.getCell(4).setCellStyle(numSt);
                setCell(qRow, 5, String.format("%.0f%%",qpct), bg);
                setCell(qRow, 6, safe(qr.getFeedback(),"—"), wbg);
            }
        }
        row++;

        // Total
        Row tot = sh.createRow(row); tot.setHeight((short)520);
        CellStyle totSt = totStyle(wb);
        setCell(tot, 0, "TOTAL", totSt);
        sh.addMergedRegion(new CellRangeAddress(row,row,0,2));
        tot.createCell(3).setCellValue(sc);   tot.getCell(3).setCellStyle(totSt);
        tot.createCell(4).setCellValue(mx);   tot.getCell(4).setCellStyle(totSt);
        setCell(tot, 5, String.format("%.1f%%",pct), totSt);
        setCell(tot, 6, sub.getIsPass()!=null?(sub.getIsPass()?"PASS":"FAIL"):"—", totSt);

        // Send
        res.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fn = sn.replaceAll("[^a-zA-Z0-9_\\-]","_");
        res.setHeader("Content-Disposition","attachment; filename=\"Result_"+fn+"_"+sub.getId()+".xlsx\"");
        wb.write(res.getOutputStream()); wb.close();
    }

    // ════════════════════════════════════════════════════════════════
    // CLASS REPORT EXCEL  (COMPLETELY REWRITTEN)
    // ════════════════════════════════════════════════════════════════

    private void classExcel(HttpServletRequest req, HttpServletResponse res,
            int teacherId, String teacherName) throws IOException {

        String className = t(req.getParameter("class"));
        String subject   = t(req.getParameter("subject"));
        if (className.isEmpty()) { res.sendError(400, "Missing class"); return; }

        System.out.println("[ExcelServlet] Class report for: '" + className + "' subject: '" + subject + "'");

        List<StudentReport> students = repDAO.getClassReport(
            teacherId, className, subject.isEmpty() ? null : subject);

        System.out.println("[ExcelServlet] Students found: " + students.size());

        if (students.isEmpty()) {
            res.setContentType("text/html;charset=UTF-8");
            PrintWriter pw = res.getWriter();
            pw.println("<!DOCTYPE html><html><head><title>No Data</title></head>");
            pw.println("<body style='font-family:sans-serif;padding:2rem;background:#0d1117;color:#f0f4f8'>");
            pw.println("<h3>No data found for class: <b>" + className + "</b></h3>");
            pw.println("<p>Possible reasons:</p><ul>");
            pw.println("<li>No submissions have been evaluated for this class</li>");
            pw.println("<li>Class name in submissions doesn't match exactly</li>");
            pw.println("<li>All submissions have null scores</li>");
            pw.println("</ul>");
            pw.println("<a href='javascript:history.back()' style='color:#00f5d4'>&#8592; Go Back</a>");
            pw.println("</body></html>");
            return;
        }

        // Collect all unique subjects in order
        LinkedHashSet<String> subjSet = new LinkedHashSet<String>();
        for (StudentReport sr : students)
            subjSet.addAll(sr.getSubjectScores().keySet());
        String[] subjArr = subjSet.toArray(new String[0]);

        XSSFWorkbook wb = new XSSFWorkbook();
        XSSFSheet    sh = wb.createSheet("Class Report");

        // Column widths
        sh.setColumnWidth(0, 1800);   // S.No
        sh.setColumnWidth(1, 8000);   // Name
        sh.setColumnWidth(2, 5000);   // Roll ID
        for (int i = 0; i < subjArr.length; i++) sh.setColumnWidth(3+i, 5500); // Subject cols
        int lastCols = 3 + subjArr.length;
        sh.setColumnWidth(lastCols,   5000); // Total
        sh.setColumnWidth(lastCols+1, 4500); // Percentage
        sh.setColumnWidth(lastCols+2, 3800); // Status
        int totalCols = lastCols + 3;

        // ── Styles ─────────────────────────────────────────────────
        CellStyle titleSt   = titleStyle(wb);
        CellStyle subTitleSt= subTitleStyle(wb);
        CellStyle hdrSt     = headerStyle(wb);
        CellStyle numSt     = numStyle(wb);

        // Row background styles
        CellStyle evenSt    = colorStyle(wb, new byte[]{(byte)248,(byte)250,(byte)255}, false);
        CellStyle oddSt     = colorStyle(wb, new byte[]{(byte)255,(byte)255,(byte)255}, false);
        CellStyle passSt    = colorStyle(wb, new byte[]{(byte)225,(byte)250,(byte)232}, false);
        CellStyle failSt    = colorStyle(wb, new byte[]{(byte)255,(byte)232,(byte)232}, false);

        // Marks cell styles — bold centered
        CellStyle mPassSt   = marksStyle(wb, new byte[]{(byte)225,(byte)250,(byte)232}, new byte[]{0,120,50});
        CellStyle mFailSt   = marksStyle(wb, new byte[]{(byte)255,(byte)232,(byte)232}, new byte[]{(byte)180,30,30});
        CellStyle mNeutSt   = marksStyle(wb, new byte[]{(byte)248,(byte)250,(byte)255}, new byte[]{40,60,100});

        // Status bold styles
        CellStyle passTextSt = statusStyle(wb, new byte[]{(byte)225,(byte)250,(byte)232}, new byte[]{0,(byte)140,60});
        CellStyle failTextSt = statusStyle(wb, new byte[]{(byte)255,(byte)232,(byte)232}, new byte[]{(byte)180,30,30});
        CellStyle neutTextSt = colorStyle(wb, new byte[]{(byte)248,(byte)250,(byte)255}, false);

        // Summary row
        CellStyle sumSt     = totStyle(wb);

        int row = 0;

        // ── Title ──────────────────────────────────────────────────
        Row r0 = sh.createRow(row++); r0.setHeight((short)700);
        Cell tc = r0.createCell(0);
        tc.setCellValue("evalAI — Class Report Card");
        tc.setCellStyle(titleSt);
        sh.addMergedRegion(new CellRangeAddress(0, 0, 0, totalCols-1));

        row++; // blank

        // ── Sub-title info ─────────────────────────────────────────
        Row infoRow = sh.createRow(row++);
        String subjLabel = subject.isEmpty() ? "All Subjects" : subject;
        Cell infoCell = infoRow.createCell(0);
        infoCell.setCellValue(
            "Class: " + className
            + "   |   Subject: " + subjLabel
            + "   |   Teacher: " + teacherName
            + "   |   Students: " + students.size()
            + "   |   Generated: " + new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(new Date())
        );
        infoCell.setCellStyle(subTitleSt);
        sh.addMergedRegion(new CellRangeAddress(row-1, row-1, 0, totalCols-1));

        // ── Marks format legend ────────────────────────────────────
        Row legendRow = sh.createRow(row++);
        Cell legCell = legendRow.createCell(0);
        legCell.setCellValue("Note: Marks shown as 'obtained/max'. (F) = Failed in that subject.");
        CellStyle legSt = wb.createCellStyle();
        XSSFFont legFont = wb.createFont();
        legFont.setItalic(true); legFont.setColor(new XSSFColor(new byte[]{120,80,0}, null));
        legSt.setFont(legFont);
        legCell.setCellStyle(legSt);
        sh.addMergedRegion(new CellRangeAddress(row-1, row-1, 0, totalCols-1));

        row++; // blank

        // ── Column headers ─────────────────────────────────────────
        Row hRow = sh.createRow(row++); hRow.setHeight((short)560);
        int col = 0;
        hdrCell(hRow, col++, "S.No",        hdrSt);
        hdrCell(hRow, col++, "Student Name", hdrSt);
        hdrCell(hRow, col++, "Roll ID",      hdrSt);
        for (String s : subjArr) {
            String label = s.length() > 14 ? s.substring(0,14)+"." : s;
            hdrCell(hRow, col++, label, hdrSt);
        }
        hdrCell(hRow, col++, "Total Marks", hdrSt);
        hdrCell(hRow, col++, "Percentage",  hdrSt);
        hdrCell(hRow, col,   "Pass / Fail", hdrSt);

        // ── Data rows ──────────────────────────────────────────────
        int sno = 0, totalPassed = 0, totalFailed = 0;
        double totalPctSum = 0;

        for (StudentReport sr : students) {
            sno++;
            boolean overallPass = sr.isPassing();
            boolean hasThreshold = sr.getPassingMarks() > 0;
            if (hasThreshold && overallPass)  totalPassed++;
            if (hasThreshold && !overallPass) totalFailed++;

            Row dRow = sh.createRow(row++); dRow.setHeight((short)500);
            CellStyle rowBg = hasThreshold
                ? (overallPass ? passSt : failSt)
                : (sno % 2 == 0 ? evenSt : oddSt);

            col = 0;

            // S.No
            Cell snCell = dRow.createCell(col++); snCell.setCellValue(sno); snCell.setCellStyle(numSt);

            // Name
            setCell(dRow, col++, safe(sr.getStudentName(), "—"), rowBg);

            // Roll ID
            setCell(dRow, col++, safe(sr.getStudentRollId(), "—"), rowBg);

            // Subject marks — with (F) badge if failed
            for (String s : subjArr) {
                StudentReport.SubjectScore ss = sr.getSubjectScores().get(s);
                if (ss != null) {
                    int    obt    = ss.obtained;
                    int    maxMk  = ss.maxMarks;
                    int    pm     = sr.getPassingMarks();
                    // Subject-level pass/fail: fail if obtained < passing_marks for that subject
                    // If no per-subject passing marks, use overall pass status
                    boolean subjFail = pm > 0 && obt < pm;

                    // Format: "4/5" or "4/5 (F)"
                    String marksStr = obt + "/" + maxMk + (subjFail ? " (F)" : "");
                    CellStyle mSt = subjFail ? mFailSt : (pm > 0 ? mPassSt : mNeutSt);
                    setCell(dRow, col++, marksStr, mSt);
                } else {
                    setCell(dRow, col++, "—", rowBg);
                }
            }

            // Total Marks
            int totObt = sr.getTotalObtained();
            int totMax = sr.getTotalMax();
            String totalStr = totObt + "/" + totMax;
            setCell(dRow, col++, totalStr, rowBg);

            // Percentage
            double pct = totMax > 0 ? totObt * 100.0 / totMax : 0;
            totalPctSum += pct;
            setCell(dRow, col++, String.format("%.1f%%", pct), rowBg);

            // Pass / Fail
            String statusStr = hasThreshold ? (overallPass ? "PASS" : "FAIL") : "—";
            CellStyle stSt   = hasThreshold ? (overallPass ? passTextSt : failTextSt) : neutTextSt;
            setCell(dRow, col, statusStr, stSt);
        }

        row++; // blank

        // ── Summary row ────────────────────────────────────────────
        Row sumRow = sh.createRow(row); sumRow.setHeight((short)500);
        double classAvg = students.size() > 0 ? totalPctSum / students.size() : 0;
        String sumText = "Summary → Class Avg: " + String.format("%.1f%%", classAvg)
            + (totalPassed + totalFailed > 0
                ? "   |   Passed: " + totalPassed + "   |   Failed: " + totalFailed : "")
            + "   |   Total Students: " + students.size();
        Cell sumCell = sumRow.createCell(0);
        sumCell.setCellValue(sumText);
        sumCell.setCellStyle(sumSt);
        sh.addMergedRegion(new CellRangeAddress(row, row, 0, totalCols-1));

        // ── Freeze header ──────────────────────────────────────────
        sh.createFreezePane(0, 7); // freeze above data rows

        // ── Auto-filter on header row ──────────────────────────────
        sh.setAutoFilter(new CellRangeAddress(row-sno-2, row-sno-2, 0, totalCols-1));

        // Send
        res.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fn = className.replaceAll("[^a-zA-Z0-9_\\-]","_");
        res.setHeader("Content-Disposition","attachment; filename=\"ClassReport_"+fn+".xlsx\"");
        wb.write(res.getOutputStream()); wb.close();
    }

    // ════════════════════════════════════════════════════════════════
    // STYLE HELPERS
    // ════════════════════════════════════════════════════════════════

    private CellStyle titleStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        XSSFFont f  = wb.createFont();
        f.setBold(true); f.setFontHeightInPoints((short)16);
        f.setColor(new XSSFColor(new byte[]{10,20,60}, null));
        s.setFont(f);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        return s;
    }
    private CellStyle subTitleStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        XSSFFont f  = wb.createFont();
        f.setFontHeightInPoints((short)9);
        f.setColor(new XSSFColor(new byte[]{80,95,(byte)130}, null));
        s.setFont(f);
        return s;
    }
    private CellStyle headerStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        s.setFillForegroundColor(new XSSFColor(new byte[]{15,25,80}, null));
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont f = wb.createFont();
        f.setBold(true); f.setColor(IndexedColors.WHITE.getIndex());
        f.setFontHeightInPoints((short)10);
        s.setFont(f);
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBottomBorderColor(IndexedColors.WHITE.getIndex());
        s.setWrapText(true);
        return s;
    }
    private CellStyle labelStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        XSSFFont f  = wb.createFont(); f.setBold(true);
        f.setColor(new XSSFColor(new byte[]{80,95,(byte)130}, null));
        s.setFont(f); return s;
    }
    private CellStyle valueStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        XSSFFont f  = wb.createFont();
        f.setColor(new XSSFColor(new byte[]{20,30,60}, null));
        s.setFont(f); return s;
    }
    private CellStyle colorStyle(XSSFWorkbook wb, byte[] rgb, boolean wrap) {
        CellStyle s = wb.createCellStyle();
        s.setFillForegroundColor(new XSSFColor(rgb, null));
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setBorderBottom(BorderStyle.THIN);
        ((XSSFCellStyle) s).setBottomBorderColor(
        	    new XSSFColor(new java.awt.Color(210,218,235), null)
        	);
        if (wrap) s.setWrapText(true);
        return s;
        
    }
    private CellStyle marksStyle(XSSFWorkbook wb, byte[] bg, byte[] textColor) {
        CellStyle s = wb.createCellStyle();
        s.setFillForegroundColor(new XSSFColor(bg, null));
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont f = wb.createFont(); f.setBold(true);
        f.setColor(new XSSFColor(textColor, null));
        s.setFont(f);
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setBorderBottom(BorderStyle.THIN);
        ((XSSFCellStyle) s).setBottomBorderColor(
        	    new XSSFColor(new java.awt.Color(210,218,235), null)
        	);
        return s;
    }
    private CellStyle statusStyle(XSSFWorkbook wb, byte[] bg, byte[] textColor) {
        CellStyle s = marksStyle(wb, bg, textColor);
        return s;
    }
    private CellStyle numStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setBorderBottom(BorderStyle.THIN);
        ((XSSFCellStyle) s).setBottomBorderColor(
        	    new XSSFColor(new java.awt.Color(210,218,235), null)
        	);
        return s;
        
    }
    private CellStyle wrapStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        s.setWrapText(true); s.setVerticalAlignment(VerticalAlignment.TOP);
        return s;
    }
    private CellStyle totStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        s.setFillForegroundColor(new XSSFColor(new byte[]{15,25,80}, null));
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        XSSFFont f = wb.createFont(); f.setBold(true);
        f.setColor(IndexedColors.WHITE.getIndex());
        s.setFont(f);
        s.setAlignment(HorizontalAlignment.LEFT);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        return s;
    }

    private void hdrCell(Row row, int col, String val, CellStyle st) {
        Cell c = row.createCell(col); c.setCellValue(val); c.setCellStyle(st);
    }
    private void setCell(Row row, int col, String val, CellStyle st) {
        Cell c = row.createCell(col);
        c.setCellValue(val != null ? val : "—");
        c.setCellStyle(st);
    }
    private String t(String s)           { return s == null ? "" : s.trim(); }
    private String safe(String s, String d) { return (s!=null&&!s.isBlank()) ? s.trim() : d; }
}
