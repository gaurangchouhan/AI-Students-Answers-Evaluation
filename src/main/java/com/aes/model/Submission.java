package com.aes.model;

import java.sql.Timestamp;

/** Represents one answer sheet submission with all evaluation fields. */
public class Submission {

    private int       id;
    private int       studentId;
    private String    studentName;
    private String    studentRollId;
    private String    className;           // NEW: e.g. "CS-3A"
    private String    questionId;          // subject name
    private String    fileName;
    private String    answerPdfPath;
    private String    questionPdfPath;
    private Timestamp uploadTime;
    private String    extractedText;
    private Integer   score;              // obtained marks
    private Integer   displayMaxMarks;    // FIXED denominator (attempted only)
    private Integer   totalPaperMarks;    // full paper max marks
    private String    feedback;
    private Integer   pdfPageCount;
    private Integer   fileSizeKb;
    private String    optionalRule;       // e.g. "Attempt any 5 of 7"
    private int       passingMarks;       // 0 = not set
    private Boolean   isPass;             // null = not determined

    public Submission() {}

    public int       getId()                          { return id; }
    public void      setId(int id)                    { this.id = id; }
    public int       getStudentId()                   { return studentId; }
    public void      setStudentId(int s)              { this.studentId = s; }
    public String    getStudentName()                 { return studentName; }
    public void      setStudentName(String n)         { this.studentName = n; }
    public String    getStudentRollId()               { return studentRollId; }
    public void      setStudentRollId(String r)       { this.studentRollId = r; }
    public String    getClassName()                   { return className; }
    public void      setClassName(String c)           { this.className = c; }
    public String    getQuestionId()                  { return questionId; }
    public void      setQuestionId(String q)          { this.questionId = q; }
    public String    getFileName()                    { return fileName; }
    public void      setFileName(String f)            { this.fileName = f; }
    public String    getAnswerPdfPath()               { return answerPdfPath; }
    public void      setAnswerPdfPath(String p)       { this.answerPdfPath = p; }
    public String    getQuestionPdfPath()             { return questionPdfPath; }
    public void      setQuestionPdfPath(String p)     { this.questionPdfPath = p; }
    public Timestamp getUploadTime()                  { return uploadTime; }
    public void      setUploadTime(Timestamp t)       { this.uploadTime = t; }
    public String    getExtractedText()               { return extractedText; }
    public void      setExtractedText(String t)       { this.extractedText = t; }
    public Integer   getScore()                       { return score; }
    public void      setScore(Integer s)              { this.score = s; }
    public Integer   getDisplayMaxMarks()             { return displayMaxMarks; }
    public void      setDisplayMaxMarks(Integer m)    { this.displayMaxMarks = m; }
    public Integer   getTotalPaperMarks()             { return totalPaperMarks; }
    public void      setTotalPaperMarks(Integer m)    { this.totalPaperMarks = m; }
    public String    getFeedback()                    { return feedback; }
    public void      setFeedback(String f)            { this.feedback = f; }
    public Integer   getPdfPageCount()                { return pdfPageCount; }
    public void      setPdfPageCount(Integer p)       { this.pdfPageCount = p; }
    public Integer   getFileSizeKb()                  { return fileSizeKb; }
    public void      setFileSizeKb(Integer s)         { this.fileSizeKb = s; }
    public String    getOptionalRule()                { return optionalRule; }
    public void      setOptionalRule(String r)        { this.optionalRule = r; }
    public int       getPassingMarks()                { return passingMarks; }
    public void      setPassingMarks(int p)           { this.passingMarks = p; }
    public Boolean   getIsPass()                      { return isPass; }
    public void      setIsPass(Boolean p)             { this.isPass = p; }
}
