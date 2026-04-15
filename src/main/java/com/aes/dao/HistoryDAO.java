package com.aes.dao;

import com.aes.model.QuestionResult;
import com.aes.model.Submission;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * HistoryDAO.java
 * ───────────────
 * Complete data access for the History module.
 *
 * Supports:
 *  - Paginated listing with search / class / date-range filters
 *  - Sorting by name, score, date
 *  - Class list for dropdown
 *  - Single submission + question results for detail view
 *  - Full export (CSV / PDF source data)
 */
public class HistoryDAO {

    public static final int PAGE_SIZE = 10;

    // ── Inner record class ────────────────────────────────────────────
    /**
     * Lightweight record used for the history table.
     * Avoids loading question results on every list row.
     */
    public static class HistoryRecord {
        public int      id;
        public String   studentName;
        public String   rollId;
        public String   className;
        public String   subject;
        public int      score;
        public int      maxMarks;
        public double   percentage;
        public boolean  hasPassFail;
        public boolean  isPass;
        public String   optionalRule;
        public int      pageCount;
        public int      questionCount;
        public String   uploadTime;   // formatted "yyyy-MM-dd HH:mm"

        public String scoreDisplay() {
            return score + "/" + maxMarks;
        }

        public String pctDisplay() {
            return String.format("%.1f%%", percentage);
        }

        public String scoreChipClass() {
            if (percentage >= 75) return "sc-hi";
            if (percentage >= 40) return "sc-mid";
            return "sc-lo";
        }
    }

    // ── Filter container ──────────────────────────────────────────────
    public static class Filters {
        public int    userId;
        public String search    = "";    // student name LIKE
        public String className = "";    // exact class
        public String subject   = "";    // exact subject
        public String dateFrom  = "";    // yyyy-MM-dd
        public String dateTo    = "";    // yyyy-MM-dd
        public String sortBy    = "date";   // date | name | score | pct
        public String sortDir   = "desc";   // asc | desc
        public int    page      = 1;
    }

    // ═════════════════════════════════════════════════════════════════
    // LIST
    // ═════════════════════════════════════════════════════════════════

    /** Returns one page of history records matching the filters. */
    public List<HistoryRecord> getPage(Filters f) {
        StringBuilder sql = new StringBuilder(baseSelect());
        addWhere(sql, f);
        sql.append(" GROUP BY s.id ");
        sql.append(orderClause(f));
        sql.append(" LIMIT ? OFFSET ?");

        List<HistoryRecord> list = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            int idx = bindWhere(ps, f, 1);
            ps.setInt(idx++, PAGE_SIZE);
            ps.setInt(idx,   (f.page - 1) * PAGE_SIZE);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRecord(rs));
            }
            
          

        } catch (SQLException e) { e.printStackTrace(); }

        return list;
    }

    /** Total record count for pagination. */
    public int getCount(Filters f) {
        StringBuilder sql = new StringBuilder(
            "SELECT COUNT(*) FROM (SELECT s.id " + fromJoins() + " ");
        addWhere(sql, f);
        sql.append(" GROUP BY s.id) sub");

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            bindWhere(ps, f, 1);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }

        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    // ═════════════════════════════════════════════════════════════════
    // STATS (summary strip above table)
    // ═════════════════════════════════════════════════════════════════

    public static class Stats {
        public int    total;
        public double avgScore;
        public double avgPct;
        public int    passed;
        public int    failed;
        public int    best;
    }

    public Stats getStats(Filters f) {
        StringBuilder sql = new StringBuilder(
            "SELECT COUNT(*) total," +
            " COALESCE(AVG(s.score),0) avgScore," +
            " COALESCE(AVG(CASE WHEN s.display_max_marks>0 THEN s.score*100.0/s.display_max_marks ELSE 0 END),0) avgPct," +
            " SUM(CASE WHEN s.is_pass=1 THEN 1 ELSE 0 END) passed," +
            " SUM(CASE WHEN s.is_pass=0 THEN 1 ELSE 0 END) failed," +
            " COALESCE(MAX(s.score),0) best " +
            fromJoins() + " ");

        addWhere(sql, f);

        Stats st = new Stats();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            bindWhere(ps, f, 1);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    st.total    = rs.getInt("total");
                    st.avgScore = rs.getDouble("avgScore");
                    st.avgPct   = rs.getDouble("avgPct");
                    st.passed   = rs.getInt("passed");
                    st.failed   = rs.getInt("failed");
                    st.best     = rs.getInt("best");
                }
            }

        } catch (SQLException e) { e.printStackTrace(); }
        return st;
    }

    // ═════════════════════════════════════════════════════════════════
    // DETAIL (single submission + question results)
    // ═════════════════════════════════════════════════════════════════

    public HistoryRecord getById(int submissionId, int userId) {
        String sql = baseSelect() + fromJoins() +
            " WHERE s.id=? AND s.student_id=? GROUP BY s.id";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, submissionId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRecord(rs);
            }

        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public List<QuestionResult> getQuestions(int submissionId) {
        String sql =
            "SELECT question_number, question_label, question_text," +
            " student_answer, marks_obtained, max_marks, feedback, not_attempted" +
            " FROM question_results WHERE submission_id=? ORDER BY question_number";

        List<QuestionResult> list = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, submissionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    QuestionResult qr = new QuestionResult();
                    qr.setQuestionNumber(rs.getInt("question_number"));
                    qr.setQuestionLabel (rs.getString("question_label"));
                    qr.setQuestionText  (rs.getString("question_text"));
                    qr.setStudentAnswer (rs.getString("student_answer"));
                    qr.setMarksObtained (rs.getInt("marks_obtained"));
                    qr.setMaxMarks      (rs.getInt("max_marks"));
                    qr.setFeedback      (rs.getString("feedback"));
                    qr.setNotAttempted  (rs.getBoolean("not_attempted"));
                    list.add(qr);
                }
            }

        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    // ═════════════════════════════════════════════════════════════════
    // DROPDOWN DATA
    // ═════════════════════════════════════════════════════════════════

    public Set<String> getClasses(int userId) {
        String sql = "SELECT DISTINCT class_name FROM submissions" +
            " WHERE student_id=? AND class_name IS NOT NULL AND class_name<>''" +
            " ORDER BY class_name";
        Set<String> set = new LinkedHashSet<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) set.add(rs.getString(1));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return set;
    }

    public Set<String> getSubjects(int userId) {
        String sql = "SELECT DISTINCT question_id FROM submissions" +
            " WHERE student_id=? AND question_id IS NOT NULL AND question_id<>''" +
            " ORDER BY question_id";
        Set<String> set = new LinkedHashSet<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) set.add(rs.getString(1));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return set;
    }

    // ═════════════════════════════════════════════════════════════════
    // EXPORT — all records (no pagination) for download
    // ═════════════════════════════════════════════════════════════════

    public List<HistoryRecord> getAllForExport(Filters f) {
        StringBuilder sql = new StringBuilder(baseSelect());
        addWhere(sql, f);
        sql.append(" GROUP BY s.id ");
        sql.append(orderClause(f));

        List<HistoryRecord> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            bindWhere(ps, f, 1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRecord(rs));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    // ═════════════════════════════════════════════════════════════════
    // SQL helpers
    // ═════════════════════════════════════════════════════════════════

    private String baseSelect() {
        return "SELECT s.id, s.student_name, s.student_roll_id, s.class_name," +
               " s.question_id subject, s.score, s.display_max_marks max_marks," +
               " s.total_max_marks, s.is_pass, s.optional_rule, s.pdf_page_count," +
               " s.upload_time," +
               " COUNT(qr.id) question_count " + fromJoins() + " ";
    }

    private String fromJoins() {
        return "FROM submissions s" +
               " LEFT JOIN question_results qr ON qr.submission_id = s.id";
    }

    private void addWhere(StringBuilder sql, Filters f) {
        sql.append(" WHERE s.student_id=?");
        if (!f.search.isBlank())    sql.append(" AND s.student_name LIKE ?");
        if (!f.className.isBlank()) sql.append(" AND s.class_name=?");
        if (!f.subject.isBlank())   sql.append(" AND s.question_id=?");
        if (!f.dateFrom.isBlank())  sql.append(" AND DATE(s.upload_time)>=?");
        if (!f.dateTo.isBlank())    sql.append(" AND DATE(s.upload_time)<=?");
    }

    private int bindWhere(PreparedStatement ps, Filters f, int idx)
            throws SQLException {
        ps.setInt(idx++, f.userId);
        if (!f.search.isBlank())    ps.setString(idx++, "%" + f.search + "%");
        if (!f.className.isBlank()) ps.setString(idx++, f.className);
        if (!f.subject.isBlank())   ps.setString(idx++, f.subject);
        if (!f.dateFrom.isBlank())  ps.setString(idx++, f.dateFrom);
        if (!f.dateTo.isBlank())    ps.setString(idx++, f.dateTo);
        return idx;
    }

    private String orderClause(Filters f) {
        String dir = "asc".equalsIgnoreCase(f.sortDir) ? "ASC" : "DESC";
        switch (f.sortBy) {
            case "name":  return "ORDER BY s.student_name " + dir;
            case "score": return "ORDER BY s.score " + dir;
            case "pct":   return "ORDER BY (s.score/NULLIF(s.display_max_marks,0)) " + dir;
            default:      return "ORDER BY s.upload_time " + dir;
        }
    }

    // ═════════════════════════════════════════════════════════════════
    // Row mapper
    // ═════════════════════════════════════════════════════════════════

    private HistoryRecord mapRecord(ResultSet rs) throws SQLException {
        HistoryRecord r = new HistoryRecord();
        r.id            = rs.getInt("id");
        r.studentName   = nvl(rs.getString("student_name"),   "Unknown");
        r.rollId        = nvl(rs.getString("student_roll_id"),"—");
        r.className     = nvl(rs.getString("class_name"),     "—");
        r.subject       = nvl(rs.getString("subject"),        "—");
        r.score         = rs.getInt("score");
        r.maxMarks      = rs.getInt("max_marks");
        if (r.maxMarks == 0) r.maxMarks = rs.getInt("total_max_marks");
        r.percentage    = r.maxMarks > 0 ? (double) r.score / r.maxMarks * 100.0 : 0;
        r.optionalRule  = rs.getString("optional_rule");
        r.pageCount     = rs.getInt("pdf_page_count");
        r.questionCount = rs.getInt("question_count");

        // is_pass
        boolean ip = rs.getBoolean("is_pass");
        r.hasPassFail   = !rs.wasNull();
        r.isPass        = ip;

        // Format timestamp
        Timestamp ts = rs.getTimestamp("upload_time");
        r.uploadTime = (ts != null) ? ts.toString().substring(0, 16).replace('T', ' ') : "—";

        return r;
    }

    private String nvl(String s, String def) {
        return (s == null || s.isBlank()) ? def : s;
    }
}
