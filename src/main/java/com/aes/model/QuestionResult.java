package com.aes.model;

/** Stores AI evaluation result for one question. */
public class QuestionResult {

    private int     questionNumber;
    private String  questionText;
    private String  studentAnswer;
    private int     marksObtained;
    private int     maxMarks;
    private String  feedback;
    private boolean notAttempted     = false; // true if student skipped this question
    private int     attemptedCount   = -1;    // set on first result if optional rule used
    private int     attemptedMaxMarks = -1;   // total marks of attempted questions only

    public QuestionResult() {}

    public int     getQuestionNumber()                   { return questionNumber; }
    public void    setQuestionNumber(int n)              { this.questionNumber = n; }
    public String  getQuestionText()                     { return questionText; }
    public void    setQuestionText(String t)             { this.questionText = t; }
    public String  getStudentAnswer()                    { return studentAnswer; }
    public void    setStudentAnswer(String a)            { this.studentAnswer = a; }
    public int     getMarksObtained()                    { return marksObtained; }
    public void    setMarksObtained(int m)               { this.marksObtained = m; }
    public int     getMaxMarks()                         { return maxMarks; }
    public void    setMaxMarks(int m)                    { this.maxMarks = m; }
    public String  getFeedback()                         { return feedback; }
    public void    setFeedback(String f)                 { this.feedback = f; }
    public boolean isNotAttempted()                      { return notAttempted; }
    public void    setNotAttempted(boolean b)            { this.notAttempted = b; }
    public int     getAttemptedCount()                   { return attemptedCount; }
    public void    setAttemptedCount(int c)              { this.attemptedCount = c; }
    public int     getAttemptedMaxMarks()                { return attemptedMaxMarks; }
    public void    setAttemptedMaxMarks(int m)           { this.attemptedMaxMarks = m; }

	public void setQuestionLabel(String string) {
		// TODO Auto-generated method stub
		
	}

	public String getQuestionLabel() {
		// TODO Auto-generated method stub
		return null;
	}

	
}
