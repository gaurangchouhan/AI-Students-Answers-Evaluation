<%@ page session="true" %>
<%@ page import="com.aes.model.Submission, com.aes.model.QuestionResult, com.aes.dao.QuestionResultDAO, java.util.List, java.util.Set, java.util.LinkedHashSet" %>
<%
  if (session == null || session.getAttribute("userId") == null) {
    response.sendRedirect(request.getContextPath() + "/login.html"); return;
  }
  String userName = (String) session.getAttribute("userName");
  String init     = (userName != null && userName.length() > 0) ? String.valueOf(userName.charAt(0)).toUpperCase() : "T";

  @SuppressWarnings("unchecked")
  List<Submission> submissions = (List<Submission>) request.getAttribute("submissions");
  QuestionResultDAO qrDAO = new QuestionResultDAO();

  // Collect unique classes for filter
  Set<String> classes = new LinkedHashSet<>();
  if (submissions != null) {
    for (Submission s : submissions) {
      if (s.getClassName() != null && !s.getClassName().isBlank()) classes.add(s.getClassName());
    }
  }

  String filterClass = request.getParameter("class");
  String filterSubj  = request.getParameter("subject");

  int total = 0, totalScore = 0, evaluated = 0, best = 0, passed = 0, failed = 0;
  if (submissions != null) {
    for (Submission s : submissions) {
      // Apply filters
      if (filterClass != null && !filterClass.isBlank() && !filterClass.equals(s.getClassName())) continue;
      if (filterSubj  != null && !filterSubj.isBlank()  && !filterSubj.equals(s.getQuestionId())) continue;
      total++;
      if (s.getScore() != null) {
        totalScore += s.getScore(); evaluated++;
        if (s.getScore() > best) best = s.getScore();
      }
      if (s.getIsPass() != null) { if (s.getIsPass()) passed++; else failed++; }
    }
  }
  int avg = evaluated > 0 ? totalScore / evaluated : 0;
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Evaluation History — evalAI</title>
<link rel="stylesheet" href="css/style.css">
<style>
.filter-bar { display:flex;align-items:center;gap:.6rem;margin-bottom:1.5rem;flex-wrap:wrap; }
.filter-sel {
  background:var(--surface);border:1px solid var(--border);border-radius:var(--r-sm);
  color:var(--text);font-family:var(--dm);font-size:.86rem;padding:.5rem .9rem;
  outline:none;cursor:pointer;transition:border-color .2s;
}
.filter-sel:focus { border-color:var(--cyan); }
.report-btn {
  display:inline-flex;align-items:center;gap:.4rem;
  background:rgba(0,245,212,0.08);border:1px solid rgba(0,245,212,0.25);
  border-radius:var(--r-sm);padding:.5rem 1rem;
  color:var(--cyan);font-size:.84rem;font-weight:600;
  text-decoration:none;transition:all .2s;cursor:pointer;
}
.report-btn:hover { background:rgba(0,245,212,0.14); }
.pass-badge { display:inline-flex;align-items:center;padding:.22rem .65rem;border-radius:50px;font-size:.76rem;font-weight:700; }
.pb-pass { background:rgba(0,230,118,0.12);border:1px solid rgba(0,230,118,0.25);color:var(--green); }
.pb-fail { background:rgba(255,82,82,0.12);border:1px solid rgba(255,82,82,0.25);color:var(--red); }
.rule-chip { display:inline-flex;align-items:center;gap:.3rem;background:rgba(255,171,64,0.10);border:1px solid rgba(255,171,64,0.22);border-radius:50px;padding:.2rem .65rem;font-size:.73rem;color:var(--amber);font-weight:600; }
</style>
</head>
<body>
<nav class="navbar">
  <a href="dashboard.jsp" class="nav-brand"><span class="brand-c">eval</span><span class="brand-t">AI</span></a>
  <ul class="nav-links">
    <li><a href="dashboard.jsp">Dashboard</a></li>
    <li><a href="upload.html">Upload</a></li>
    <li><a href="history" class="active">History</a></li>
    <li><a href="profile.jsp">Profile</a></li>
    <li><a href="logout">Logout</a></li>
  </ul>
  <span class="nav-spacer"></span>
  <a href="profile.jsp" class="nav-avatar"><%=init%></a>
</nav>

<main class="history-page">
<div class="history-wrap">

  <div class="section-hd au">
    <div>
      <a href="dashboard.jsp" class="back-link">&larr; Dashboard</a>
      <h1 class="page-title">Evaluation History</h1>
      <p style="color:var(--muted);font-size:.88rem;margin-top:.3rem">Submitted by <%=userName%></p>
    </div>
    <a href="upload.html" class="btn btn-cyan">+ New Evaluation</a>
  </div>

  <!-- Filter bar -->
  <div class="filter-bar au d1">
    <select class="filter-sel" id="classFilter" onchange="applyFilter()">
      <option value="">All Classes</option>
      <% for (String cls : classes) { %>
      <option value="<%=cls%>" <%=cls.equals(filterClass)?"selected":""%>><%=cls%></option>
      <% } %>
    </select>

    <% if (filterClass != null && !filterClass.isBlank()) { %>
    <!-- Report card download for selected class -->
    <a href="report?class=<%=java.net.URLEncoder.encode(filterClass,"UTF-8")%><%=filterSubj!=null?"&subject="+java.net.URLEncoder.encode(filterSubj,"UTF-8"):""%>"
       class="report-btn">&#128196; Download Class Report PDF</a>
    <% } %>
  </div>

  <!-- Stats -->
  <div class="stats-strip au d1">
    <div class="stat-box"><div class="stat-val sv-c"><%=total%></div><div class="stat-lbl">Evaluations</div></div>
    <div class="stat-box"><div class="stat-val sv-v"><%=avg%></div><div class="stat-lbl">Avg Score</div></div>
    <div class="stat-box"><div class="stat-val sv-g"><%=best%></div><div class="stat-lbl">Best Score</div></div>
    <% if (passed + failed > 0) { %>
    <div class="stat-box"><div class="stat-val" style="color:var(--green)"><%=passed%></div><div class="stat-lbl">Passed</div></div>
    <div class="stat-box"><div class="stat-val" style="color:var(--red)"><%=failed%></div><div class="stat-lbl">Failed</div></div>
    <% } %>
  </div>

  <!-- Submission cards -->
  <% if (submissions == null || submissions.isEmpty()) { %>
  <div class="empty-state au d2">
    <div class="empty-icon">&#128465;</div>
    <h3>No submissions yet</h3>
    <p>Upload your first answer sheet to get started.</p>
    <a href="upload.html" class="btn btn-cyan">Upload Now</a>
  </div>
  <% } else {
    int idx = 0;
    for (Submission s : submissions) {
      if (filterClass != null && !filterClass.isBlank() && !filterClass.equals(s.getClassName())) continue;
      if (filterSubj  != null && !filterSubj.isBlank()  && !filterSubj.equals(s.getQuestionId())) continue;
      idx++;
      List<QuestionResult> qrs = qrDAO.getBySubmission(s.getId());
      int sc = s.getScore() != null ? s.getScore() : 0;
      int mx = s.getDisplayMaxMarks() != null ? s.getDisplayMaxMarks() : (s.getScore() != null ? s.getScore() : 0);
      String sn  = s.getStudentName()   != null && !s.getStudentName().isBlank()   ? s.getStudentName()   : "Unknown Student";
      String sri = s.getStudentRollId() != null && !s.getStudentRollId().isBlank() ? s.getStudentRollId() : "—";
      String cls = s.getClassName()     != null && !s.getClassName().isBlank()     ? s.getClassName()     : "—";
      String subj= s.getQuestionId()    != null ? s.getQuestionId() : "—";
      String sinit = sn.length() > 0 ? String.valueOf(sn.charAt(0)).toUpperCase() : "?";
      String scChip = sc >= mx * 0.75 ? "sc-hi" : sc >= mx * 0.40 ? "sc-mid" : "sc-lo";
      String timeStr = s.getUploadTime() != null ? s.getUploadTime().toString().substring(0, 16).replace("T"," ") : "—";
  %>
  <div class="hist-card au" style="animation-delay:<%=idx*0.06%>s">
    <div class="hc-head">
      <div class="hc-student">
        <div class="hc-av"><%=sinit%></div>
        <div>
          <div class="hc-name"><%=sn%></div>
          <div class="hc-roll">Roll: <%=sri%> &nbsp;|&nbsp; Class: <%=cls%></div>
        </div>
      </div>
      <div class="hc-meta">
        <span class="hc-chip">&#128218; <%=subj%></span>
        <span class="hc-chip">&#128336; <%=timeStr%></span>
        <% if (s.getPdfPageCount() != null) { %><span class="hc-chip"><%=s.getPdfPageCount()%> pg<%=s.getPdfPageCount()>1?"s":""%></span><% } %>
        <span class="score-chip <%=scChip%>"><%=sc%>/<%=mx%></span>
        <% if (s.getIsPass() != null) { %>
        <span class="pass-badge <%=s.getIsPass()?"pb-pass":"pb-fail"%>"><%=s.getIsPass()?"PASS":"FAIL"%></span>
        <% } %>
        <% if (s.getOptionalRule() != null && !s.getOptionalRule().isBlank()) { %>
        <span class="rule-chip">&#128204; <%=s.getOptionalRule()%></span>
        <% } %>
        <a href="viewpdf?id=<%=s.getId()%>&type=answer"   target="_blank" class="hc-chip hc-chip-link">&#128196; Answer PDF</a>
        <a href="viewpdf?id=<%=s.getId()%>&type=question" target="_blank" class="hc-chip hc-chip-link">&#128203; Question PDF</a>
      </div>
    </div>
    <% if (!qrs.isEmpty()) { %>
    <div class="hc-body">
      <div class="hc-q-grid">
        <% for (QuestionResult qr : qrs) {
            int mo=qr.getMarksObtained(), mxq=qr.getMaxMarks();
            String qc = qr.isNotAttempted() ? "var(--muted)" : (mo==mxq?"var(--green)":mo==0?"var(--red)":"var(--amber)");
            String fb=qr.getFeedback()!=null?qr.getFeedback():"";
            if(fb.length()>65)fb=fb.substring(0,65)+"...";
        %>
        <div class="hc-q-item" style="<%=qr.isNotAttempted()?"opacity:.5":""%>">
          <div class="hc-q-num">Q<%=qr.getQuestionNumber()%><%=qr.isNotAttempted()?" (skipped)":""%></div>
          <div class="hc-q-marks" style="color:<%=qc%>"><%=mo%><span style="color:var(--muted);font-size:.72rem">/<%=mxq%></span></div>
          <% if(!fb.isBlank()&&!qr.isNotAttempted()){%><div class="hc-q-fb"><%=fb%></div><%}%>
        </div>
        <% } %>
      </div>
    </div>
    <% } %>
  </div>
  <% } } %>

</div>
</main>

<script>
function applyFilter() {
  var cls = document.getElementById('classFilter').value;
  var url = 'history';
  if (cls) url += '?class=' + encodeURIComponent(cls);
  window.location.href = url;
}
</script>
</body>
</html>
