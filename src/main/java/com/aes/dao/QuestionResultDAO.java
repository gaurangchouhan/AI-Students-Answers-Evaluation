package com.aes.dao;

import com.aes.model.QuestionResult;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** DAO for per-question evaluation results — all in a single transaction. */
public class QuestionResultDAO {

    public boolean saveAll(int submissionId, List<QuestionResult> results) {
        String sql =
            "INSERT INTO question_results " +
            "(submission_id, question_number, question_text, student_answer, " +
            " marks_obtained, max_marks, feedback, not_attempted) " +
            "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (QuestionResult r : results) {
                    ps.setInt   (1, submissionId);
                    ps.setInt   (2, r.getQuestionNumber());
                    ps.setString(3, r.getQuestionText());
                    ps.setString(4, r.getStudentAnswer());
                    ps.setInt   (5, r.getMarksObtained());
                    ps.setInt   (6, r.getMaxMarks());
                    ps.setString(7, r.getFeedback());
                    ps.setInt   (8, r.isNotAttempted() ? 1 : 0);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
            return true;

        } catch (SQLException e) {
            if (conn != null) { try { conn.rollback(); } catch (SQLException ex) { ex.printStackTrace(); } }
            e.printStackTrace();
            return false;
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(true); conn.close(); } catch (SQLException e) { e.printStackTrace(); }
            }
        }
    }

    public List<QuestionResult> getBySubmission(int submissionId) {
        String sql =
            "SELECT * FROM question_results WHERE submission_id = ? ORDER BY question_number ASC";
        List<QuestionResult> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, submissionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    QuestionResult r = new QuestionResult();
                    r.setQuestionNumber(rs.getInt("question_number"));
                    r.setQuestionLabel(rs.getString("question_label"));
                    r.setQuestionText(rs.getString("question_text"));
                    r.setStudentAnswer(rs.getString("student_answer"));
                    r.setMarksObtained(rs.getInt("marks_obtained"));
                    r.setMaxMarks(rs.getInt("max_marks"));
                    r.setFeedback(rs.getString("feedback"));
                    r.setNotAttempted(rs.getInt("not_attempted") == 1);
                    list.add(r);
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }
}
