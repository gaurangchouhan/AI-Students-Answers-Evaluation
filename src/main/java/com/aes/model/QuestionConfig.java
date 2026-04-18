package com.aes.model;

/**
 * QuestionConfig — one question configuration.
 * FIXED: maxMarks stored as double to support 2.5, 1.5 etc.
 */
public class QuestionConfig {

    private int    questionNumber;
    private String questionText;
    private double maxMarks;  // FIXED: double for decimal marks

    public QuestionConfig() {}

    public QuestionConfig(int questionNumber, String questionText, int maxMarks) {
        this.questionNumber = questionNumber;
        this.questionText   = questionText;
        this.maxMarks       = maxMarks;
    }

    // New constructor for decimal marks
    public QuestionConfig(int questionNumber, String questionText, double maxMarks) {
        this.questionNumber = questionNumber;
        this.questionText   = questionText;
        this.maxMarks       = maxMarks;
    }

    public int    getQuestionNumber()             { return questionNumber; }
    public void   setQuestionNumber(int n)        { this.questionNumber = n; }
    public String getQuestionText()               { return questionText; }
    public void   setQuestionText(String t)       { this.questionText = t; }

    // Double getter (primary)
    public double getMaxMarksDouble()             { return maxMarks; }
    public void   setMaxMarksDouble(double m)     { this.maxMarks = m; }

    // Int getter (backward compat)
    public int    getMaxMarks()                   { return (int) Math.round(maxMarks); }
    public void   setMaxMarks(int m)              { this.maxMarks = m; }
}
