package com.aes.dao;

import com.aes.model.StudentReport;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.*;

/**
 * ReportDAO — Fixed version.
 *
 * ROOT CAUSES of "no data" bug:
 *
 * 1. INNER JOIN on student_roll_id FAILS when roll_id is NULL
 *    → Changed to use submission id-based latest lookup (no NULL issues)
 *
 * 2. class_name = ? is case-sensitive for values like '4th sem "B"'
 *    → Changed to LOWER(class_name) = LOWER(?)
 *
 * 3. subject matching was exact → changed to LOWER(question_id) = LOWER(?)
 */
public class ReportDAO {

    /**
     * Gets all students in a class with their subject-wise scores (latest per subject).
     * Works correctly even when student_roll_id is NULL.
     */
    public List<StudentReport> getClassReport(int teacherId, String className, String subject) {

        System.out.println("[ReportDAO] Fetching class report for teacher=" + teacherId
            + " class='" + className + "'"
            + (subject != null ? " subject='" + subject + "'" : ""));

        // FIXED QUERY:
        // - Uses id-based subquery (avoids NULL roll_id join issue)
        // - LOWER() for case-insensitive class and subject matching
        // - Gets the LATEST submission per student+subject combination
        String sql =
            "SELECT s.student_name, s.student_roll_id, s.question_id AS subject, " +
            "       s.score, s.display_max_marks, s.total_paper_marks, " +
            "       s.passing_marks, s.is_pass " +
            "FROM submissions s " +
            "WHERE s.student_id = ? " +
            "  AND LOWER(TRIM(s.class_name)) = LOWER(TRIM(?)) " +
            "  AND s.score IS NOT NULL " +
            (subject != null && !subject.isBlank()
                ? "  AND LOWER(TRIM(s.question_id)) = LOWER(TRIM(?)) " : "") +
            "  AND s.id = ( " +
            "      SELECT MAX(s2.id) " +
            "      FROM submissions s2 " +
            "      WHERE s2.student_id       = s.student_id " +
            "        AND LOWER(TRIM(s2.class_name))  = LOWER(TRIM(s.class_name)) " +
            "        AND LOWER(TRIM(s2.question_id)) = LOWER(TRIM(s.question_id)) " +
            "        AND COALESCE(s2.student_roll_id,'__none__') " +
            "          = COALESCE(s.student_roll_id,'__none__') " +
            "        AND s2.score IS NOT NULL " +
            "  ) " +
            "ORDER BY s.student_name, s.student_roll_id, s.question_id";

        Map<String, StudentReport> reportMap = new LinkedHashMap<String, StudentReport>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            int param = 1;
            ps.setInt   (param++, teacherId);
            ps.setString(param++, className.trim());
            if (subject != null && !subject.isBlank())
                ps.setString(param++, subject.trim());

            ResultSet rs = ps.executeQuery();
            int rowCount = 0;
            while (rs.next()) {
                rowCount++;
                String rollId    = rs.getString("student_roll_id");
                String name      = rs.getString("student_name");
                String subj      = rs.getString("subject");
                Integer obtained = rs.getObject("score",            Integer.class);
                Integer dispMax  = rs.getObject("display_max_marks",Integer.class);
                Integer paperMax = rs.getObject("total_paper_marks",Integer.class);
                int    passMk    = rs.getInt("passing_marks");
                Integer isPass   = rs.getObject("is_pass",          Integer.class);

                // Key by rollId if present, else by name — avoids NULL join issues
                String key = (rollId != null && !rollId.isBlank()) ? rollId.trim() : ("name::" + name);

                StudentReport sr = reportMap.get(key);
                if (sr == null) {
                    sr = new StudentReport();
                    sr.setStudentName(name != null ? name : "Unknown");
                    sr.setStudentRollId(rollId != null && !rollId.isBlank() ? rollId : "—");
                    sr.setPassingMarks(passMk);
                    reportMap.put(key, sr);
                }

                int obt = obtained != null ? obtained : 0;
                int mx  = dispMax  != null ? dispMax  : (paperMax != null ? paperMax : 0);
                sr.addSubjectScore(subj != null ? subj : "Unknown", obt, mx);

                if (isPass != null) {
                    sr.setPassStatus(isPass == 1);
                } else if (passMk > 0) {
                    sr.setPassStatus(sr.getTotalObtained() >= passMk);
                }
            }
            System.out.println("[ReportDAO] Rows fetched: " + rowCount + " → Students: " + reportMap.size());

        } catch (SQLException e) {
            System.err.println("[ReportDAO] SQL error: " + e.getMessage());
            e.printStackTrace();
        }

        List<StudentReport> list = new ArrayList<StudentReport>(reportMap.values());
        list.sort(Comparator.comparing(StudentReport::getStudentName,
                  String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    /**
     * Gets all unique class names for a teacher (for dropdown).
     * Returns them normalized (trimmed, original case).
     */
    public List<String> getClassNames(int teacherId) {
        List<String> list = new ArrayList<String>();
        String sql = "SELECT DISTINCT TRIM(class_name) AS cn FROM submissions " +
                     "WHERE student_id = ? AND class_name IS NOT NULL AND class_name != '' " +
                     "ORDER BY cn";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, teacherId);
            ResultSet rs = ps.executeQuery();
            while (rs.next()) list.add(rs.getString("cn"));
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }
}
