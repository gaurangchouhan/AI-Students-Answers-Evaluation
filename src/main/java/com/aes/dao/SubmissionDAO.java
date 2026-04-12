package com.aes.dao;

import com.aes.model.Submission;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** DAO for submissions — all PreparedStatements, no SQL injection possible. */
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

    /** Updates submission with score, FIXED display denominator, and pass/fail. */
    public boolean updateEvaluationResult(
            int id,
            int score,
            int displayMaxMarks,
            String feedback,
            Boolean isPass
    ) {
        String sql = "UPDATE submissions SET score=?, display_max_marks=?, feedback=?, is_pass=? WHERE id=?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, score);
            ps.setInt(2, displayMaxMarks);
            ps.setString(3, feedback);

            if (isPass != null) {
                ps.setBoolean(4, isPass);
            } else {
                ps.setNull(4, Types.BOOLEAN);
            }

            ps.setInt(5, id);

            return ps.executeUpdate() > 0;

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    public List<Submission> getSubmissionsByStudent(int studentId) {
        String sql = "SELECT * FROM submissions WHERE student_id=? ORDER BY upload_time DESC";
        List<Submission> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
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
