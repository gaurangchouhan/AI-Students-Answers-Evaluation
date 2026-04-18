package com.aes.model;

/**
 * QuestionResult — stores AI evaluation for one question.
 * FIXED: marks stored as double to support 2.5, 1.5 etc.
 */
public class QuestionResult {

    private int     questionNumber;
    private String  questionText;
    private String  studentAnswer;
    private double  marksObtained    = 0.0;  // FIXED: double for 2.5 marks
    private double  maxMarks         = 0.0;  // FIXED: double for 2.5 marks
    private String  feedback;
    private boolean notAttempted     = false;
    private int     attemptedCount   = -1;
    private int     attemptedMaxMarks = -1;

    public QuestionResult() {}

    // ── Question number / text ──────────────────────────────────
    public int    getQuestionNumber()             { return questionNumber; }
    public void   setQuestionNumber(int n)        { this.questionNumber = n; }
    public String getQuestionText()               { return questionText; }
    public void   setQuestionText(String t)       { this.questionText = t; }

    // ── Student answer / feedback ───────────────────────────────
    public String getStudentAnswer()              { return studentAnswer; }
    public void   setStudentAnswer(String a)      { this.studentAnswer = a; }
    public String getFeedback()                   { return feedback; }
    public void   setFeedback(String f)           { this.feedback = f; }

    // ── Marks — DOUBLE for decimal support ──────────────────────
    public double getMarksObtainedDouble()        { return marksObtained; }
    public void   setMarksObtainedDouble(double m){ this.marksObtained = m; }
    public double getMaxMarksDouble()             { return maxMarks; }
    public void   setMaxMarksDouble(double m)     { this.maxMarks = m; }

    // Integer getters (for backward compatibility with old code)
    public int    getMarksObtained()              { return (int) Math.round(marksObtained); }
    public void   setMarksObtained(int m)         { this.marksObtained = m; }
    public int    getMaxMarks()                   { return (int) Math.round(maxMarks); }
    public void   setMaxMarks(int m)              { this.maxMarks = m; }

    // String getter for display (shows "2.5" not "2")
    public String getMarksDisplay() {
        if (marksObtained == Math.floor(marksObtained)) {
            return String.valueOf((int) marksObtained);
        }
        return String.valueOf(marksObtained);
    }
    public String getMaxMarksDisplay() {
        if (maxMarks == Math.floor(maxMarks)) {
            return String.valueOf((int) maxMarks);
        }
        return String.valueOf(maxMarks);
    }

    // ── Optional / attempted ────────────────────────────────────
    public boolean isNotAttempted()               { return notAttempted; }
    public void    setNotAttempted(boolean b)     { this.notAttempted = b; }
    public int     getAttemptedCount()            { return attemptedCount; }
    public void    setAttemptedCount(int c)       { this.attemptedCount = c; }
    public int     getAttemptedMaxMarks()         { return attemptedMaxMarks; }
    public void    setAttemptedMaxMarks(int m)    { this.attemptedMaxMarks = m; }

	public String getQuestionLabel() {
		// TODO Auto-generated method stub
		return null;
	}

	public void setQuestionLabel(String string) {
		// TODO Auto-generated method stub
		
	}
}
