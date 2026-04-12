package com.aes.dao;

import com.aes.model.StudentReport;
import com.aes.util.DBConnection;

import java.sql.*;
import java.util.*;

/**
 * DAO for generating class-level report cards.
 * Groups submissions by student, then by subject, showing latest score per subject.
 */
public class ReportDAO {

    /**
     * Gets all students in a class with their subject-wise scores.
     * @param teacherId  teacher who uploaded the submissions
     * @param className  e.g. "CS-3A"
     * @param subject    null = all subjects; non-null = filter to one subject
     */
    public List<StudentReport> getClassReport(int teacherId, String className, String subject) {

        // Query: latest submission per student+subject combination
        String sql = "SELECT s.student_name, s.student_roll_id, s.question_id AS subject, " +
                     "       s.score, s.display_max_marks, s.total_paper_marks, " +
                     "       s.passing_marks, s.is_pass, s.upload_time " +
                     "FROM submissions s " +
                     "INNER JOIN ( " +
                     "    SELECT student_roll_id, question_id, MAX(upload_time) AS latest " +
                     "    FROM submissions " +
                     "    WHERE student_id = ? AND class_name = ? AND score IS NOT NULL " +
                     (subject != null ? "    AND question_id = ? " : "") +
                     "    GROUP BY student_roll_id, question_id " +
                     ") latest ON s.student_roll_id = latest.student_roll_id " +
                     "         AND s.question_id = latest.question_id " +
                     "         AND s.upload_time  = latest.latest " +
                     "WHERE s.student_id = ? AND s.class_name = ? " +
                     (subject != null ? "AND s.question_id = ? " : "") +
                     "ORDER BY s.student_name, s.student_roll_id, s.question_id";

        // Map: rollId → StudentReport
        Map<String, StudentReport> reportMap = new LinkedHashMap<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            int param = 1;
            ps.setInt(param++, teacherId);
            ps.setString(param++, className);
            if (subject != null) ps.setString(param++, subject);
            ps.setInt(param++, teacherId);
            ps.setString(param++, className);
            if (subject != null) ps.setString(param++, subject);

            ResultSet rs = ps.executeQuery();
            while (rs.next()) {
                String rollId     = rs.getString("student_roll_id");
                String name       = rs.getString("student_name");
                String subj       = rs.getString("subject");
                Integer obtained  = rs.getObject("score", Integer.class);
                Integer displayMax = rs.getObject("display_max_marks", Integer.class);
                Integer paperMax  = rs.getObject("total_paper_marks", Integer.class);
                int passMk        = rs.getInt("passing_marks");
                Integer isPass    = rs.getObject("is_pass", Integer.class);

                String key = (rollId != null ? rollId : name);
                StudentReport sr = reportMap.computeIfAbsent(key, k -> {
                    StudentReport r = new StudentReport();
                    r.setStudentName(name);
                    r.setStudentRollId(rollId != null ? rollId : "—");
                    r.setPassingMarks(passMk);
                    return r;
                });

                // Add subject score
                int obt = obtained != null ? obtained : 0;
                int mx  = displayMax != null ? displayMax : (paperMax != null ? paperMax : 0);
                sr.addSubjectScore(subj, obt, mx);

                // Determine pass status
                if (isPass != null) {
                    sr.setPassStatus(isPass == 1);
                } else if (passMk > 0) {
                    sr.setPassStatus(sr.getTotalObtained() >= passMk);
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        // Sort by student name
        List<StudentReport> list = new ArrayList<>(reportMap.values());
        list.sort(Comparator.comparing(StudentReport::getStudentName));
        return list;
    }
}
