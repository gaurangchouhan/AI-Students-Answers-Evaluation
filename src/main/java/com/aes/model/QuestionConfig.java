package com.aes.model;

/** Represents one question's number, text, and maximum marks. */
public class QuestionConfig {

    private int    questionNumber;
    private String questionText;
    private int    maxMarks;

    public QuestionConfig() {}

    public QuestionConfig(int questionNumber, String questionText, int maxMarks) {
        this.questionNumber = questionNumber;
        this.questionText   = questionText;
        this.maxMarks       = maxMarks;
    }

    public int    getQuestionNumber()               { return questionNumber; }
    public void   setQuestionNumber(int n)          { this.questionNumber = n; }
    public String getQuestionText()                 { return questionText; }
    public void   setQuestionText(String t)         { this.questionText = t; }
    public int    getMaxMarks()                     { return maxMarks; }
    public void   setMaxMarks(int m)                { this.maxMarks = m; }
}
