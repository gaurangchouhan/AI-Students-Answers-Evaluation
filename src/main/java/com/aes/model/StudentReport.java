package com.aes.model;

import java.util.LinkedHashMap;
import java.util.Map;

/** Represents one student's complete report across all subjects. */
public class StudentReport {

    private String  studentName;
    private String  studentRollId;
    private int     passingMarks;
    private Boolean passStatus; // null = not determined

    /** Subject name → SubjectScore */
    private final Map<String, SubjectScore> subjectScores = new LinkedHashMap<>();

    public void addSubjectScore(String subject, int obtained, int maxMarks) {
        subjectScores.merge(subject, new SubjectScore(obtained, maxMarks),
            (existing, newVal) -> {
                existing.obtained += newVal.obtained;
                existing.maxMarks  = Math.max(existing.maxMarks, newVal.maxMarks);
                return existing;
            });
    }

    public int getTotalObtained() {
        return subjectScores.values().stream().mapToInt(s -> s.obtained).sum();
    }

    public int getTotalMax() {
        return subjectScores.values().stream().mapToInt(s -> s.maxMarks).sum();
    }

    public boolean isPassing() {
        if (passStatus != null) return passStatus;
        if (passingMarks > 0) return getTotalObtained() >= passingMarks;
        return true; // no threshold set
    }

    // ── Getters / Setters ──────────────────────────────────────────
    public String getStudentName()                    { return studentName; }
    public void   setStudentName(String n)            { this.studentName = n; }
    public String getStudentRollId()                  { return studentRollId; }
    public void   setStudentRollId(String r)          { this.studentRollId = r; }
    public int    getPassingMarks()                   { return passingMarks; }
    public void   setPassingMarks(int p)              { this.passingMarks = p; }
    public void   setPassStatus(boolean p)            { this.passStatus = p; }
    public Map<String, SubjectScore> getSubjectScores() { return subjectScores; }

    // ── Inner class ────────────────────────────────────────────────
    public static class SubjectScore {
        public int obtained;
        public int maxMarks;
        public SubjectScore(int o, int m) { obtained = o; maxMarks = m; }
    }
}
