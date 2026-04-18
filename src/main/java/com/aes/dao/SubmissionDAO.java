package com.aes.dao;

import com.aes.model.Submission;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * SubmissionDAO — FIXED version.
 *
 * ROOT CAUSE of "0/1" score in history:
 * Old submissions have wrong display_max_marks (1) stored in DB
 * because old UploadServlet had a bug in denominator calculation.
 *
 * FIX: When fetching submissions, if display_max_marks looks wrong
 * (score > display_max_marks, or display_max_marks = 0 but question_results exist),
 * recalculate from question_results table.
 */
public class SubmissionDAO {

    public int saveSubmission(Submission s) {
        String sql =
            "INSERT INTO submissions " +
            "(student_id, student_name, student_roll_id, class_name, question_id, " +
            " file_name, answer_pdf_path, question_pdf_path, extracted_text, " +
            " pdf_page_count, file_size_kb, optional_rule, passing_marks) " +
            "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt   (1,  s.getStudentId());
            ps.setString(2,  s.getStudentName());
            ps.setString(3,  s.getStudentRollId());
            ps.setString(4,  s.getClassName());
            ps.setString(5,  s.getQuestionId());
            ps.setString(6,  s.getFileName());
            ps.setString(7,  s.getAnswerPdfPath());
            ps.setString(8,  s.getQuestionPdfPath());
            ps.setString(9,  s.getExtractedText());
            if (s.getPdfPageCount() != null) ps.setInt(10, s.getPdfPageCount()); else ps.setNull(10, Types.INTEGER);
            if (s.getFileSizeKb()   != null) ps.setInt(11, s.getFileSizeKb());   else ps.setNull(11, Types.INTEGER);
            ps.setString(12, s.getOptionalRule());
            ps.setInt   (13, s.getPassingMarks());

            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return -1;
    }

    public boolean updateEvaluationResult(int id, int score, int displayMaxMarks, String feedback, boolean isPass) {
        String sql = "UPDATE submissions SET score=?, display_max_marks=?, feedback=?, " +
                     "is_pass = CASE WHEN passing_marks > 0 THEN (? >= passing_marks) ELSE NULL END " +
                     "WHERE id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, score);
            ps.setInt(2, displayMaxMarks);
            ps.setString(3, feedback);
            ps.setInt(4, score);
            ps.setInt(5, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) { e.printStackTrace(); return false; }
    }

    /**
     * Fetches all submissions for a teacher.
     * FIXED: Recalculates score/maxMarks from question_results when stored values are wrong.
     */
    public List<Submission> getSubmissionsByStudent(int studentId) {
        String sql = "SELECT * FROM submissions WHERE student_id=? ORDER BY upload_time DESC";
        List<Submission> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Submission s = mapRow(rs);

                    // FIX: Recalculate from question_results if scores look wrong
                    fixScoreIfNeeded(s, conn);

                    list.add(s);
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    /**
     * Detects and fixes wrong scores by recalculating from question_results.
     *
     * A score is "wrong" if:
     * 1. display_max_marks is null/0 but question_results exist
     * 2. score > display_max_marks (impossible — means denominator was saved wrong)
     * 3. display_max_marks = 1 but more than 1 question exists
     */
    private void fixScoreIfNeeded(Submission s, Connection conn) {
        try {
            Integer storedScore  = s.getScore();
            Integer storedMax    = s.getDisplayMaxMarks();

            boolean needsFix = false;

            // Check if fix is needed
            if (storedScore == null) return; // no evaluation done yet

            if (storedMax == null || storedMax == 0) needsFix = true;
            else if (storedScore > storedMax) needsFix = true;
            else if (storedMax == 1 && storedScore > 1) needsFix = true;

            if (!needsFix) return;

            // Recalculate from question_results
            String qSql = "SELECT SUM(marks_obtained) as total_obtained, " +
                          "       SUM(max_marks) as total_max, " +
                          "       SUM(CASE WHEN not_attempted=0 THEN max_marks ELSE 0 END) as attempted_max, " +
                          "       COUNT(*) as q_count " +
                          "FROM question_results WHERE submission_id = ?";

            try (PreparedStatement ps = conn.prepareStatement(qSql)) {
                ps.setInt(1, s.getId());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        int qCount = rs.getInt("q_count");
                        if (qCount == 0) return; // no question_results, can't fix

                        int calcObtained    = rs.getInt("total_obtained");
                        int calcTotalMax    = rs.getInt("total_max");
                        int calcAttemptedMax= rs.getInt("attempted_max");

                        // Use attempted_max if optional rule exists, else total_max
                        int displayMax = (s.getOptionalRule() != null && !s.getOptionalRule().isBlank()
                                          && calcAttemptedMax > 0)
                                         ? calcAttemptedMax : calcTotalMax;

                        if (displayMax > 0) {
                            System.out.println("[SubmissionDAO] Fixing score for submission " + s.getId()
                                + ": was " + storedScore + "/" + storedMax
                                + " → now " + calcObtained + "/" + displayMax
                                + " (from " + qCount + " question_results)");

                            // Fix in memory
                            s.setScore(calcObtained);
                            s.setDisplayMaxMarks(displayMax);

                            // Fix in DB (async update)
                            updateEvaluationResult(s.getId(), calcObtained, displayMax,
                                calcObtained + "/" + displayMax + " marks (recalculated)", needsFix);

                            // Recalculate pass/fail
                            if (s.getPassingMarks() > 0) {
                                s.setIsPass(calcObtained >= s.getPassingMarks());
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[SubmissionDAO] Score fix error for sub " + s.getId() + ": " + e.getMessage());
        }
    }

    public Submission getSubmissionById(int submissionId, int requestingUserId) {
        String sql = "SELECT * FROM submissions WHERE id=? AND student_id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, submissionId); ps.setInt(2, requestingUserId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    private Submission mapRow(ResultSet rs) throws SQLException {
        Submission s = new Submission();
        s.setId(rs.getInt("id"));
        s.setStudentId(rs.getInt("student_id"));
        s.setStudentName(rs.getString("student_name"));
        s.setStudentRollId(rs.getString("student_roll_id"));
        s.setClassName(rs.getString("class_name"));
        s.setQuestionId(rs.getString("question_id"));
        s.setFileName(rs.getString("file_name"));
        s.setAnswerPdfPath(rs.getString("answer_pdf_path"));
        s.setQuestionPdfPath(rs.getString("question_pdf_path"));
        s.setUploadTime(rs.getTimestamp("upload_time"));
        s.setExtractedText(rs.getString("extracted_text"));
        s.setScore(rs.getObject("score", Integer.class));
        s.setDisplayMaxMarks(rs.getObject("display_max_marks", Integer.class));
        s.setFeedback(rs.getString("feedback"));
        s.setPdfPageCount(rs.getObject("pdf_page_count", Integer.class));
        s.setFileSizeKb(rs.getObject("file_size_kb", Integer.class));
        s.setOptionalRule(rs.getString("optional_rule"));
        s.setPassingMarks(rs.getInt("passing_marks"));
        Integer isPassInt = rs.getObject("is_pass", Integer.class);
        if (isPassInt != null) s.setIsPass(isPassInt == 1);
        return s;
    }
}
