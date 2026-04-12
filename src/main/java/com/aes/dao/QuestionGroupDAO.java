package com.aes.dao;

import com.aes.model.QuestionGroup;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO for question_groups table.
 * Stores how teacher configured the question groups including per-group optional rules.
 */
public class QuestionGroupDAO {

    public boolean saveAll(int submissionId, List<QuestionGroup> groups) {
        String sql =
            "INSERT INTO question_groups (submission_id, group_label, from_q, to_q, marks_each, optional_rule) " +
            "VALUES (?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (QuestionGroup g : groups) {
                    ps.setInt   (1, submissionId);
                    ps.setString(2, g.getGroupLabel());
                    ps.setInt   (3, g.getFromQ());
                    ps.setInt   (4, g.getToQ());
                    ps.setInt   (5, g.getMarksEach());
                    ps.setString(6, g.getOptionalRule()); // null if compulsory
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            conn.commit();
            System.out.println("[QuestionGroupDAO] Saved " + groups.size() + " groups for submission " + submissionId);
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

    public List<QuestionGroup> getBySubmission(int submissionId) {
        String sql = "SELECT * FROM question_groups WHERE submission_id = ? ORDER BY from_q ASC";
        List<QuestionGroup> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, submissionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    QuestionGroup g = new QuestionGroup();
                    g.setId(rs.getInt("id"));
                    g.setSubmissionId(rs.getInt("submission_id"));
                    g.setGroupLabel(rs.getString("group_label"));
                    g.setFromQ(rs.getInt("from_q"));
                    g.setToQ(rs.getInt("to_q"));
                    g.setMarksEach(rs.getInt("marks_each"));
                    g.setOptionalRule(rs.getString("optional_rule"));
                    list.add(g);
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }
}
