package com.aes.dao;

import com.aes.model.StudentReport;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.*;

/**
 * ReportDAO — Final fixed version.
 *
 * Uses the SIMPLEST possible approach:
 * 1. Fetch ALL matching submissions for the class (no complex JOINs)
 * 2. Group by student in Java code
 * 3. For each student+subject, keep only the latest submission
 *
 * This avoids ALL SQL JOIN issues with NULL values.
 */
public class ReportDAO {

    public List<StudentReport> getClassReport(int teacherId, String className, String subject) {

        System.out.println("[ReportDAO] Query: teacherId=" + teacherId
            + " class='" + className + "'"
            + (subject != null && !subject.isBlank() ? " subject='" + subject + "'" : " (all subjects)"));

        // Simplest possible query — no JOINs, just fetch all matching rows
        // Group in Java to avoid NULL join issues
        StringBuilder sql = new StringBuilder(
            "SELECT id, student_name, student_roll_id, question_id, " +
            "       score, display_max_marks, total_paper_marks, " +
            "       passing_marks, is_pass, upload_time " +
            "FROM submissions " +
            "WHERE student_id = ? " +
            "  AND score IS NOT NULL " +
            "  AND LOWER(TRIM(COALESCE(class_name,''))) = LOWER(TRIM(?)) "
        );
        if (subject != null && !subject.isBlank()) {
            sql.append("  AND LOWER(TRIM(COALESCE(question_id,''))) = LOWER(TRIM(?)) ");
        }
        sql.append("ORDER BY upload_time DESC");

        // studentKey → subjectName → latest submission row
        Map<String, Map<String, Row>> data = new LinkedHashMap<>();
        // studentKey → StudentReport (for metadata)
        Map<String, StudentReport> meta = new LinkedHashMap<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            int p = 1;
            ps.setInt   (p++, teacherId);
            ps.setString(p++, className.trim());
            if (subject != null && !subject.isBlank()) {
                ps.setString(p++, subject.trim());
            }

            ResultSet rs = ps.executeQuery();
            int rowsFetched = 0;

            while (rs.next()) {
                rowsFetched++;
                int     id       = rs.getInt("id");
                String  name     = rs.getString("student_name");
                String  rollId   = rs.getString("student_roll_id");
                String  subj     = rs.getString("question_id");
                Integer obtained = rs.getObject("score",             Integer.class);
                Integer dispMax  = rs.getObject("display_max_marks", Integer.class);
                Integer paperMax = rs.getObject("total_paper_marks", Integer.class);
                int     passMk   = rs.getInt("passing_marks");
                Integer isPass   = rs.getObject("is_pass",           Integer.class);

                if (name  == null) name  = "Unknown";
                if (subj  == null) subj  = "Unknown";
                if (rollId == null) rollId = "";

                // Student key: prefer rollId, fall back to name
                String studentKey = rollId.isBlank() ? ("n::" + name.trim()) : rollId.trim();
                String subjKey    = subj.trim().toLowerCase(); // normalize subject key

                // Initialize student if first time seen
                if (!meta.containsKey(studentKey)) {
                    StudentReport sr = new StudentReport();
                    sr.setStudentName(name.trim());
                    sr.setStudentRollId(rollId.isBlank() ? "—" : rollId.trim());
                    sr.setPassingMarks(passMk);
                    meta.put(studentKey, sr);
                    data.put(studentKey, new LinkedHashMap<>());
                }

                // Keep LATEST submission per subject (query is ORDER BY upload_time DESC)
                // So first row we see per student+subject = latest
                if (!data.get(studentKey).containsKey(subjKey)) {
                    int obt = obtained != null ? obtained : 0;
                    int mx  = dispMax  != null ? dispMax  :
                             (paperMax != null ? paperMax : 0);
                    data.get(studentKey).put(subjKey, new Row(subj.trim(), obt, mx, passMk, isPass));
                }
            }

            System.out.println("[ReportDAO] Rows fetched: " + rowsFetched
                + " → Students: " + meta.size());

        } catch (SQLException e) {
            System.err.println("[ReportDAO] SQL Error: " + e.getMessage());
            e.printStackTrace();
        }

        // Build StudentReport objects
        List<StudentReport> result = new ArrayList<>();
        for (String key : meta.keySet()) {
            StudentReport sr = meta.get(key);
            Map<String, Row> subjRows = data.get(key);

            for (Row row : subjRows.values()) {
                sr.addSubjectScore(row.subject, row.obtained, row.maxMarks);

                // Determine overall pass status
                if (row.isPass != null) {
                    sr.setPassStatus(row.isPass == 1);
                } else if (row.passMk > 0) {
                    sr.setPassStatus(sr.getTotalObtained() >= row.passMk);
                }
            }
            result.add(sr);
        }

        result.sort(Comparator.comparing(
            StudentReport::getStudentName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    // Simple data holder
    private static class Row {
        String  subject;
        int     obtained;
        int     maxMarks;
        int     passMk;
        Integer isPass;
        Row(String s, int o, int m, int pm, Integer ip) {
            subject=s; obtained=o; maxMarks=m; passMk=pm; isPass=ip;
        }
    }

    public List<String> getClassNames(int teacherId) {
        List<String> list = new ArrayList<>();
        String sql = "SELECT DISTINCT TRIM(class_name) AS cn FROM submissions " +
                     "WHERE student_id=? AND class_name IS NOT NULL " +
                     "AND TRIM(class_name) != '' ORDER BY cn";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, teacherId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(rs.getString("cn"));
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }
}
