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
 * ExcelServlet — .xlsx generation.
 *
 * /excel?type=student&id=42      → Individual student result (with Q breakdown if available)
 * /excel?type=class&class=NAME   → Class report with all required columns
 *
 * Class report columns:
 *   S.No | Student Name | Roll ID | Subject1 | Subject2 | ... | Total | % | Pass/Fail
 *   Marks: "4/5" for pass, "4/5 (F)" for fail in that subject
 */
@WebServlet("/excel")
public class ExcelServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private final SubmissionDAO     subDAO = new SubmissionDAO();
    private final QuestionResultDAO qrDAO  = new QuestionResultDAO();
    private final ReportDAO         repDAO = new ReportDAO();

    // ─── Brand colors ─────────────────────────────────────────────
    private static final byte[] CLR_DARK   = {12, 22, 70};
    private static final byte[] CLR_CYAN   = {0, (byte)190, (byte)160};
    private static final byte[] CLR_WHITE  = {(byte)255, (byte)255, (byte)255};
    private static final byte[] CLR_GREEN  = {(byte)220, (byte)252, (byte)228};
    private static final byte[] CLR_RED    = {(byte)255, (byte)230, (byte)230};
    private static final byte[] CLR_AMBER  = {(byte)255, (byte)247, (byte)210};
    private static final byte[] CLR_GRAY   = {(byte)245, (byte)246, (byte)250};
    private static final byte[] CLR_PASS   = {0, (byte)140, 60};
    private static final byte[] CLR_FAIL   = {(byte)180, 30, 30};
    private static final byte[] CLR_LABEL  = {80, 100, (byte)145};
    private static final byte[] CLR_VAL    = {20, 35, 70};
    private static final byte[] CLR_BORDER = {(byte)210, (byte)220, (byte)238};

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("userId") == null) {
            res.sendError(401, "Please login."); return;
        }
        int    tid  = (int)    session.getAttribute("userId");
        String tname= (String) session.getAttribute("userName");
        if (tname == null) tname = "Teacher";

        String type = t(req.getParameter("type"));
        if ("class".equals(type)) classExcel(req, res, tid, tname);
        else                       studentExcel(req, res, tid);
    }

    // ══════════════════════════════════════════════════════════════
    // STUDENT EXCEL
    // ══════════════════════════════════════════════════════════════

    private void studentExcel(HttpServletRequest req, HttpServletResponse res, int tid)
            throws IOException {

        String idStr = t(req.getParameter("id"));
        if (idStr.isEmpty()) { res.sendError(400, "Missing id"); return; }

        Submission sub = subDAO.getSubmissionById(Integer.parseInt(idStr), tid);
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
        XSSFSheet    sh = wb.createSheet("Evaluation Result");

        sh.setColumnWidth(0, 3200);   // Q.No
        sh.setColumnWidth(1, 12000);  // Question
        sh.setColumnWidth(2, 12000);  // Answer
        sh.setColumnWidth(3, 3800);   // Marks Obtained
        sh.setColumnWidth(4, 3800);   // Max Marks
        sh.setColumnWidth(5, 3500);   // %
        sh.setColumnWidth(6, 12000);  // Feedback

        // Styles
        CellStyle titleSt = mkStyle(wb, CLR_DARK, CLR_WHITE, 16, true, false, false);
        CellStyle hdrSt   = mkStyle(wb, CLR_DARK, CLR_WHITE, 10, true,  true,  false);
        CellStyle lblSt   = mkStyle(wb, null,     CLR_LABEL,  9, true,  false, false);
        CellStyle valSt   = mkStyle(wb, null,     CLR_VAL,    9, false, false, false);
        CellStyle totSt   = mkStyle(wb, CLR_DARK, CLR_WHITE, 11, true,  true,  false);
        CellStyle numSt   = numStyle(wb);

        CellStyle greenSt = mkStyle(wb, CLR_GREEN, CLR_VAL,  9, false, true, false);
        CellStyle redSt   = mkStyle(wb, CLR_RED,   CLR_VAL,  9, false, true, false);
        CellStyle ambSt   = mkStyle(wb, CLR_AMBER, CLR_VAL,  9, false, true, false);
        CellStyle graySt  = mkStyle(wb, CLR_GRAY,  CLR_LABEL,9, false, true, false);
        CellStyle wGreen  = mkStyle(wb, CLR_GREEN, CLR_VAL,  9, false, true, true);
        CellStyle wRed    = mkStyle(wb, CLR_RED,   CLR_VAL,  9, false, true, true);
        CellStyle wAmb    = mkStyle(wb, CLR_AMBER, CLR_VAL,  9, false, true, true);
        CellStyle wGray   = mkStyle(wb, CLR_GRAY,  CLR_LABEL,9, false, true, true);

        int row = 0;

        // Title row
        Row r0 = sh.createRow(row++); r0.setHeight((short)700);
        Cell t0 = r0.createCell(0);
        t0.setCellValue("evalAI — Student Evaluation Result");
        t0.setCellStyle(titleSt);
        sh.addMergedRegion(new CellRangeAddress(0,0,0,6));

        row++; // blank

        // Info rows
        String[][] info = {
            {"Student Name", sn,   "Roll ID",    roll},
            {"Class",        cls,  "Subject",    subj},
            {"Score",  sc+"/"+mx,  "Percentage", String.format("%.1f%%",pct)},
            {"Status", sub.getIsPass()!=null?(sub.getIsPass()?"✓ PASS":"✗ FAIL"):"—",
             "Pass Marks", sub.getPassingMarks()>0?String.valueOf(sub.getPassingMarks()):"Not set"},
            {"Exam Date", sub.getUploadTime()!=null
                ?new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(sub.getUploadTime()):"—",
             "Pages", sub.getPdfPageCount()!=null?sub.getPdfPageCount()+" page(s)":"1 page"},
        };
        if (sub.getOptionalRule()!=null&&!sub.getOptionalRule().isBlank()) {
            Row or = sh.createRow(row++);
            setC(or,0,"Exam Rule",lblSt); setC(or,1,sub.getOptionalRule(),valSt);
            sh.addMergedRegion(new CellRangeAddress(row-1,row-1,1,6));
        }
        for (String[] f : info) {
            Row ri = sh.createRow(row++);
            setC(ri,0,f[0],lblSt); setC(ri,1,f[1],valSt);
            setC(ri,2,f[2],lblSt); setC(ri,3,f[3],valSt);
        }
        row++; // blank

        // Column headers
        Row hr = sh.createRow(row++); hr.setHeight((short)530);
        String[] cols = {"Q.No","Question Text","Student's Answer","Obtained","Max Marks","%","Evaluator Feedback"};
        for (int i=0;i<cols.length;i++){Cell c=hr.createCell(i);c.setCellValue(cols[i]);c.setCellStyle(hdrSt);}

        // Q rows
        if (qs.isEmpty()) {
            Row nr = sh.createRow(row++); nr.setHeight((short)500);
            // Show summary info even when no Q breakdown
            Cell nc = nr.createCell(0);
            nc.setCellValue("This submission was evaluated before per-question tracking was enabled. "
                + "Overall score: " + sc + "/" + mx + " (" + String.format("%.1f",pct) + "%) "
                + (sub.getIsPass()!=null?(sub.getIsPass()?"PASS":"FAIL"):""));
            CellStyle noteSt = mkStyle(wb, CLR_AMBER, new byte[]{100,70,0}, 9, false, false, true);
            nc.setCellStyle(noteSt);
            sh.addMergedRegion(new CellRangeAddress(row-1,row-1,0,6));
        } else {
            int totO=0,totM=0;
            for (QuestionResult qr : qs) {
                Row qRow = sh.createRow(row++); qRow.setHeight((short)700);
                boolean skip= qr.isNotAttempted();
                int mo=qr.getMarksObtained(), mxq=qr.getMaxMarks();
                totO+=mo; totM+=mxq;
                double qpct = mxq>0?mo*100.0/mxq:0;
                CellStyle bg  = skip?graySt:mo==mxq?greenSt:mo==0?redSt:ambSt;
                CellStyle wbg = skip?wGray :mo==mxq?wGreen :mo==0?wRed :wAmb;

                setC(qRow,0,"Q"+qr.getQuestionNumber(),bg);
                String qt = safe(qr.getQuestionText(),"Q"+qr.getQuestionNumber());
                if (qt.matches("Question \\d+")) qt="—";
                setC(qRow,1,qt,wbg);
                setC(qRow,2,skip?"NOT ATTEMPTED":safe(qr.getStudentAnswer(),"—"),wbg);
                Cell mc=qRow.createCell(3);mc.setCellValue(mo);mc.setCellStyle(numSt);
                Cell mxC=qRow.createCell(4);mxC.setCellValue(mxq);mxC.setCellStyle(numSt);
                setC(qRow,5,String.format("%.0f%%",qpct),bg);
                setC(qRow,6,safe(qr.getFeedback(),"—"),wbg);
            }
            // Total
            Row tot=sh.createRow(row); tot.setHeight((short)530);
            Cell tl=tot.createCell(0);tl.setCellValue("TOTAL");tl.setCellStyle(totSt);
            sh.addMergedRegion(new CellRangeAddress(row,row,0,2));
            Cell tv=tot.createCell(3);tv.setCellValue(totO);tv.setCellStyle(totSt);
            Cell tm=tot.createCell(4);tm.setCellValue(totM);tm.setCellStyle(totSt);
            setC(tot,5,String.format("%.1f%%",totM>0?totO*100.0/totM:0),totSt);
            setC(tot,6,sub.getIsPass()!=null?(sub.getIsPass()?"✓ PASS":"✗ FAIL"):"—",totSt);
        }

        res.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fn=sn.replaceAll("[^a-zA-Z0-9_\\-]","_");
        res.setHeader("Content-Disposition","attachment; filename=\"Result_"+fn+"_"+sub.getId()+".xlsx\"");
        wb.write(res.getOutputStream()); wb.close();
    }

    // ══════════════════════════════════════════════════════════════
    // CLASS REPORT EXCEL
    // ══════════════════════════════════════════════════════════════

    private void classExcel(HttpServletRequest req, HttpServletResponse res, int tid, String tname)
            throws IOException {

        String className = t(req.getParameter("class"));
        String subject   = t(req.getParameter("subject"));
        if (className.isEmpty()) { res.sendError(400,"Missing class"); return; }

        System.out.println("[ExcelServlet] Class='" + className + "' Subject='" + subject + "'");

        List<StudentReport> students = repDAO.getClassReport(
            tid, className, subject.isEmpty() ? null : subject);

        System.out.println("[ExcelServlet] Students found: " + students.size());

        if (students.isEmpty()) {
            res.setContentType("text/html;charset=UTF-8");
            PrintWriter pw = res.getWriter();
            pw.println("<!DOCTYPE html><html><head><title>No Data</title></head>");
            pw.println("<body style='font-family:sans-serif;padding:2rem;background:#0d1117;color:#f0f4f8'>");
            pw.println("<h3 style='color:#00f5d4'>No data found for class: <b>" + className + "</b></h3>");
            pw.println("<p>Try running the debug tool first: "
                + "<a href='debug' style='color:#00f5d4'>/debug</a> to see exact DB values.</p>");
            pw.println("<a href='javascript:history.back()' style='color:#00f5d4'>← Go Back</a>");
            pw.println("</body></html>");
            return;
        }

        // Collect unique subjects
        LinkedHashSet<String> sSet = new LinkedHashSet<>();
        for (StudentReport sr : students) sSet.addAll(sr.getSubjectScores().keySet());
        String[] subjs = sSet.toArray(new String[0]);

        XSSFWorkbook wb = new XSSFWorkbook();
        XSSFSheet    sh = wb.createSheet("Class Report");

        // Column widths
        sh.setColumnWidth(0, 1800);   // S.No
        sh.setColumnWidth(1, 8500);   // Name
        sh.setColumnWidth(2, 5500);   // Roll
        for (int i=0;i<subjs.length;i++) sh.setColumnWidth(3+i,5500);
        int lc = 3+subjs.length;
        sh.setColumnWidth(lc,   5000); // Total
        sh.setColumnWidth(lc+1, 4500); // %
        sh.setColumnWidth(lc+2, 4000); // Status
        int totalCols = lc+3;

        CellStyle titleSt  = mkStyle(wb,CLR_DARK, CLR_WHITE, 16, true,  false, false);
        CellStyle infoSt   = mkStyle(wb,null,     CLR_LABEL,  9, false, false, false);
        CellStyle legendSt = mkStyle(wb,new byte[]{(byte)255,(byte)248,(byte)210},new byte[]{100,70,0},9,false,false,false);
        CellStyle hdrSt    = mkStyle(wb,CLR_DARK, CLR_WHITE, 10, true,  true,  false);
        CellStyle numSt    = numStyle(wb);

        CellStyle evenSt   = mkStyle(wb,new byte[]{(byte)248,(byte)250,(byte)255},CLR_VAL,9,false,true,false);
        CellStyle oddSt    = mkStyle(wb,CLR_WHITE, CLR_VAL,  9,false,true,false);
        CellStyle passBgSt = mkStyle(wb,CLR_GREEN, CLR_VAL,  9,false,true,false);
        CellStyle failBgSt = mkStyle(wb,CLR_RED,   CLR_VAL,  9,false,true,false);

        CellStyle mPassSt  = mkStyle(wb,CLR_GREEN,CLR_PASS,  9, true, true, false);
        CellStyle mFailSt  = mkStyle(wb,CLR_RED,  CLR_FAIL,  9, true, true, false);
        CellStyle mNeutSt  = mkStyle(wb,new byte[]{(byte)248,(byte)250,(byte)255},CLR_VAL,9,true,true,false);

        CellStyle pfPassSt = mkStyle(wb,CLR_GREEN,CLR_PASS, 10, true, true, false);
        CellStyle pfFailSt = mkStyle(wb,CLR_RED,  CLR_FAIL, 10, true, true, false);

        CellStyle sumSt    = mkStyle(wb,CLR_DARK,CLR_WHITE, 10, true, false, false);

        int row = 0;

        // Title
        Row r0=sh.createRow(row++); r0.setHeight((short)750);
        Cell tc=r0.createCell(0); tc.setCellValue("evalAI — Class Report Card"); tc.setCellStyle(titleSt);
        sh.addMergedRegion(new CellRangeAddress(0,0,0,totalCols-1));

        row++; // blank

        // Info
        Row ir=sh.createRow(row++);
        Cell ic=ir.createCell(0);
        String sl = subject.isEmpty()?"All Subjects":subject;
        ic.setCellValue("Class: " + className + "   |   Subject: " + sl
            + "   |   Teacher: " + tname
            + "   |   Students: " + students.size()
            + "   |   Generated: " + new SimpleDateFormat("dd MMM yyyy, hh:mm a").format(new Date()));
        ic.setCellStyle(infoSt);
        sh.addMergedRegion(new CellRangeAddress(row-1,row-1,0,totalCols-1));

        // Legend
        Row lr=sh.createRow(row++);
        Cell lc2=lr.createCell(0);
        lc2.setCellValue("📌 Note: Marks shown as 'obtained/max'. (F) = Failed in that subject.  Percentage = Total Obtained ÷ Total Max × 100");
        lc2.setCellStyle(legendSt);
        sh.addMergedRegion(new CellRangeAddress(row-1,row-1,0,totalCols-1));

        row++; // blank

        // Header row
        Row hr=sh.createRow(row++); hr.setHeight((short)600);
        int col=0;
        hdrC(hr,col++,"S.No",     hdrSt);
        hdrC(hr,col++,"Student Name",hdrSt);
        hdrC(hr,col++,"Roll ID",  hdrSt);
        for (String s:subjs) {
            String lbl=s.length()>14?s.substring(0,14)+".":s;
            hdrC(hr,col++,lbl,hdrSt);
        }
        hdrC(hr,col++,"Total Marks",hdrSt);
        hdrC(hr,col++,"Percentage", hdrSt);
        hdrC(hr,col,  "Pass / Fail",hdrSt);

        // Data rows
        int sno=0, totPassed=0, totFailed=0;
        double pctSum=0;

        for (StudentReport sr : students) {
            sno++;
            boolean hasThresh= sr.getPassingMarks()>0;
            boolean overPass = sr.isPassing();
            if (hasThresh&&overPass)  totPassed++;
            if (hasThresh&&!overPass) totFailed++;

            Row dr=sh.createRow(row++); dr.setHeight((short)520);
            CellStyle rowBg = hasThresh
                ? (overPass?passBgSt:failBgSt)
                : (sno%2==0?evenSt:oddSt);
            col=0;

            Cell snC=dr.createCell(col++); snC.setCellValue(sno); snC.setCellStyle(numSt);
            setC(dr,col++,safe(sr.getStudentName(),"—"),rowBg);
            setC(dr,col++,safe(sr.getStudentRollId(),"—"),rowBg);

            // Subject columns
            for (String s : subjs) {
                StudentReport.SubjectScore ss=sr.getSubjectScores().get(s);
                if (ss!=null) {
                    int pm=sr.getPassingMarks();
                    boolean sFail = pm>0 && ss.obtained<pm;
                    // Format: "4/5" or "4/5 (F)" for failed subject
                    String mk = ss.obtained+"/"+ss.maxMarks+(sFail?" (F)":"");
                    setC(dr,col++,mk,sFail?mFailSt:(pm>0?mPassSt:mNeutSt));
                } else {
                    setC(dr,col++,"—",rowBg);
                }
            }

            // Total
            int tO=sr.getTotalObtained(), tM=sr.getTotalMax();
            double p= tM>0?tO*100.0/tM:0;
            pctSum+=p;
            setC(dr,col++,tO+"/"+tM,rowBg);
            setC(dr,col++,String.format("%.1f%%",p),rowBg);

            // Pass/Fail
            if (hasThresh) {
                setC(dr,col,overPass?"✓ PASS":"✗ FAIL",overPass?pfPassSt:pfFailSt);
            } else {
                setC(dr,col,"—",rowBg);
            }
        }

        row++; // blank

        // Summary
        Row sumRow=sh.createRow(row); sumRow.setHeight((short)520);
        double avgPct = students.size()>0?pctSum/students.size():0;
        String sumTxt = "Summary  →  Class Average: "+String.format("%.1f%%",avgPct)
            +(totPassed+totFailed>0?"   |   Passed: "+totPassed+"   |   Failed: "+totFailed:"")
            +"   |   Total Students: "+students.size();
        Cell sc2=sumRow.createCell(0); sc2.setCellValue(sumTxt); sc2.setCellStyle(sumSt);
        sh.addMergedRegion(new CellRangeAddress(row,row,0,totalCols-1));

        // Freeze header
        sh.createFreezePane(0, 7);

        res.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        String fn=className.replaceAll("[^a-zA-Z0-9_\\-]","_");
        res.setHeader("Content-Disposition","attachment; filename=\"ClassReport_"+fn+".xlsx\"");
        wb.write(res.getOutputStream()); wb.close();
    }

    // ── Style factory ─────────────────────────────────────────────

    private CellStyle mkStyle(XSSFWorkbook wb, byte[] bg, byte[] fg, int sz,
                               boolean bold, boolean border, boolean wrap) {
        CellStyle s = wb.createCellStyle();
        if (bg != null) {
            s.setFillForegroundColor(new XSSFColor(bg, null));
            s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        XSSFFont f = wb.createFont();
        if (fg != null) f.setColor(new XSSFColor(fg, null));
        f.setFontHeightInPoints((short)sz);
        if (bold) f.setBold(true);
        s.setFont(f);
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        if (border) {
            s.setBorderBottom(BorderStyle.THIN);
            ((XSSFCellStyle) s).setBottomBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
        }
        if (wrap) s.setWrapText(true);
        return s;
    }

    private CellStyle numStyle(XSSFWorkbook wb) {
        CellStyle s = wb.createCellStyle();
        s.setAlignment(HorizontalAlignment.CENTER);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setBorderBottom(BorderStyle.THIN);
        ((XSSFCellStyle) s).setBottomBorderColor(IndexedColors.GREY_50_PERCENT.getIndex());
        return s;
    }

    private void hdrC(Row row, int col, String val, CellStyle st) {
        Cell c=row.createCell(col); c.setCellValue(val); c.setCellStyle(st);
    }
    private void setC(Row row, int col, String val, CellStyle st) {
        Cell c=row.createCell(col); c.setCellValue(val!=null?val:"—"); c.setCellStyle(st);
    }
    private String t(String s)          { return s==null?"":s.trim(); }
    private String safe(String s,String d){ return (s!=null&&!s.isBlank())?s.trim():d; }
}


//((XSSFCellStyle) s).setBottomBorderColor(
//	    new XSSFColor(new java.awt.Color(210,218,235), null)
//	);