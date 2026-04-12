package com.aes.model;

/**
 * Represents one question group (e.g. Q1-Q7, 1 mark each).
 * A group can have its own optional rule: "Attempt any 5 of 7"
 * This allows multi-section papers like:
 *   Section A: Q1-Q5 (2m each) — all compulsory
 *   Section B: Q6-Q12 (5m each) — attempt any 4
 */
public class QuestionGroup {

    private int    id;
    private int    submissionId;
    private String groupLabel;
    private int    fromQ;
    private int    toQ;
    private int    marksEach;
    private String optionalRule;   // e.g. "Attempt any 5 of 7" — null if compulsory

    public QuestionGroup() {}

    public int    getId()                      { return id; }
    public void   setId(int id)                { this.id = id; }
    public int    getSubmissionId()            { return submissionId; }
    public void   setSubmissionId(int s)       { this.submissionId = s; }
    public String getGroupLabel()              { return groupLabel; }
    public void   setGroupLabel(String l)      { this.groupLabel = l; }
    public int    getFromQ()                   { return fromQ; }
    public void   setFromQ(int f)              { this.fromQ = f; }
    public int    getToQ()                     { return toQ; }
    public void   setToQ(int t)                { this.toQ = t; }
    public int    getMarksEach()               { return marksEach; }
    public void   setMarksEach(int m)          { this.marksEach = m; }
    public String getOptionalRule()            { return optionalRule; }
    public void   setOptionalRule(String r)    { this.optionalRule = r; }

    public int groupTotalMarks() { return (toQ - fromQ + 1) * marksEach; }
    public int questionCount()   { return toQ - fromQ + 1; }
    public boolean isOptional()  { return optionalRule != null && !optionalRule.isBlank(); }
}
