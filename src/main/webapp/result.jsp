<%@ page session="true" %>
<%@ page import="com.aes.model.QuestionResult, java.util.List" %>
<%
  if (session == null || session.getAttribute("userId") == null) {
    response.sendRedirect(request.getContextPath() + "/login.html"); return;
  }
  Integer score       = (Integer) session.getAttribute("lastScore");
  Integer maxMarks    = (Integer) session.getAttribute("lastMaxMarks");    // FIXED: attempted only
  Integer totalPaper  = (Integer) session.getAttribute("lastTotalMaxMarks"); // full paper marks
  String  subject     = (String)  session.getAttribute("lastSubject");
  String  stuName     = (String)  session.getAttribute("lastStudentName");
  String  rollId      = (String)  session.getAttribute("lastRollId");
  String  className   = (String)  session.getAttribute("lastClassName");
  String  optRule     = (String)  session.getAttribute("lastOptRule");
  Integer passingMks  = (Integer) session.getAttribute("lastPassingMarks");
  Boolean isPassing   = (Boolean) session.getAttribute("lastIsPassing");
  @SuppressWarnings("unchecked")
  List<QuestionResult> results = (List<QuestionResult>) session.getAttribute("questionResults");

  if (score == null) { response.sendRedirect("dashboard.jsp"); return; }
  if (maxMarks   == null) maxMarks   = 20;
  if (totalPaper == null) totalPaper = maxMarks;
  if (stuName    == null) stuName    = "";
  if (rollId     == null) rollId     = "";
  if (passingMks == null) passingMks = 0;

  double pct = maxMarks > 0 ? ((double) score / maxMarks) * 100.0 : 0;
  String pctStr = String.format("%.1f", pct);

  String emoji, message, tier;
  if      (pct >= 90) { emoji="&#127942;"; message="Outstanding!";   tier="tier-ex"; }
  else if (pct >= 75) { emoji="&#127881;"; message="Excellent Work!"; tier="tier-ex"; }
  else if (pct >= 50) { emoji="&#128077;"; message="Good Effort!";    tier="tier-gd"; }
  else if (pct >= 35) { emoji="&#128218;"; message="Keep Improving!"; tier="tier-im"; }
  else                { emoji="&#128170;"; message="Try Again!";       tier="tier-tr"; }

  boolean showConfetti = pct >= 75 && (isPassing == null || isPassing);

  // Clear session
  session.removeAttribute("lastScore"); session.removeAttribute("lastMaxMarks");
  session.removeAttribute("lastTotalMaxMarks"); session.removeAttribute("lastSubject");
  session.removeAttribute("lastStudentName"); session.removeAttribute("lastRollId");
  session.removeAttribute("lastClassName"); session.removeAttribute("lastOptRule");
  session.removeAttribute("lastPassingMarks"); session.removeAttribute("lastIsPassing");
  session.removeAttribute("questionResults");
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Result — evalAI</title>
<link rel="stylesheet" href="css/style.css">
</head>
<body>
<nav class="navbar">
  <a href="dashboard.jsp" class="nav-brand"><span class="brand-c">eval</span><span class="brand-t">AI</span></a>
  <ul class="nav-links">
    <li><a href="dashboard.jsp">Dashboard</a></li>
    <li><a href="upload.html">Upload</a></li>
    <li><a href="history">History</a></li>
    <li><a href="profile.jsp">Profile</a></li>
    <li><a href="logout">Logout</a></li>
  </ul>
  <span class="nav-spacer"></span>
  <a href="profile.jsp" class="nav-avatar">T</a>
</nav>

<% if (showConfetti) { %>
<canvas id="confetti-canvas"></canvas>
<% } %>

<main class="result-page">
<div class="result-wrap">

  <!-- Score Hero -->
  <div class="result-hero au">
    <div class="res-emoji <%=showConfetti?"bn":""%>"><%=emoji%></div>
    <div class="res-title <%=tier%>"><%=message%></div>

    <!-- Student info -->
    <% if (stuName != null && !stuName.isBlank()) { %>
    <div style="margin-bottom:.8rem">
      <div style="font-family:var(--syne);font-size:1.1rem;font-weight:700;margin-bottom:.2rem"><%=stuName%></div>
      <div style="font-size:.82rem;color:var(--muted)">
        <%=rollId!=null&&!rollId.isBlank()?"Roll: "+rollId:""%>
        <%=className!=null&&!className.isBlank()?" | Class: "+className:""%>
      </div>
    </div>
    <% } %>

    <!-- Score — FIXED: shows 4/5 not 4/7 when optional rule applies -->
    <div class="score-display">
      <span class="score-n"><%=score%></span>
      <span class="score-s">/</span>
      <span class="score-d"><%=maxMarks%></span>
    </div>

    <!-- If optional rule reduced denominator, also show total paper marks -->
    <% if (!maxMarks.equals(totalPaper)) { %>
    <div style="font-size:.8rem;color:var(--muted);margin-top:.4rem">
      (Paper total: <%=totalPaper%> marks)
    </div>
    <% } %>

    <!-- Pass/Fail badge -->
    <% if (passingMks > 0 && isPassing != null) { %>
    <div style="margin-top:.8rem">
      <span style="display:inline-flex;align-items:center;padding:.35rem 1rem;border-radius:50px;font-family:var(--syne);font-weight:800;font-size:.95rem;
        background:<%=isPassing?"rgba(0,230,118,0.15)":"rgba(255,82,82,0.15)"%>;
        border:1px solid <%=isPassing?"rgba(0,230,118,0.3)":"rgba(255,82,82,0.3)"%>;
        color:<%=isPassing?"var(--green)":"var(--red)"%>">
        <%=isPassing ? "PASS" : "FAIL"%> &nbsp;&bull;&nbsp; Passing: <%=passingMks%> marks
      </span>
    </div>
    <% } %>

    <!-- Chips -->
    <div style="margin-top:.8rem;display:flex;gap:.5rem;justify-content:center;flex-wrap:wrap">
      <% if (subject != null && !subject.isBlank()) { %>
      <span class="subj-chip">&#128218; <%=subject%></span>
      <% } %>
      <% if (optRule != null && !optRule.isBlank()) { %>
      <span class="subj-chip" style="background:rgba(255,171,64,0.08);border-color:rgba(255,171,64,0.2);color:var(--amber)">
        &#128204; <%=optRule%>
      </span>
      <% } %>
    </div>

    <!-- Progress bar -->
    <div class="prog-track" style="margin-top:1.2rem">
      <div class="prog-fill" id="progFill" style="width:0%"></div>
    </div>
    <div class="prog-label"><%=pctStr%>%</div>
  </div>

  <!-- Per-Question Breakdown -->
  <% if (results != null && !results.isEmpty()) {
    long attempted = results.stream().filter(r -> !r.isNotAttempted()).count();
    long notAtt    = results.stream().filter(r ->  r.isNotAttempted()).count();
  %>
  <div class="breakdown-card au d1">
    <div class="breakdown-hd">
      <h3>&#128202; Question-wise Breakdown</h3>
      <span style="font-size:.8rem;color:var(--muted)">
        <%=attempted%> attempted<%=notAtt>0?" / "+notAtt+" skipped":""%>
      </span>
    </div>
    <table class="res-table">
      <thead>
        <tr>
          <th style="width:60px">Q.No</th>
          <th>Question &amp; Answer</th>
          <th style="width:90px;text-align:right">Marks</th>
        </tr>
      </thead>
      <tbody>
      <% for (QuestionResult qr : results) {
          int mo = qr.getMarksObtained(), mx = qr.getMaxMarks();
          String tag = qr.isNotAttempted() ? "mt-zero" : (mo==mx?"mt-full":mo==0?"mt-zero":"mt-part");
          String ans = qr.getStudentAnswer() != null ? qr.getStudentAnswer() : "";
          String fb  = qr.getFeedback()      != null ? qr.getFeedback()      : "";
          String ansDisp = ans.length() > 160 ? ans.substring(0, 160) + "..." : ans;
      %>
        <tr style="<%=qr.isNotAttempted()?"opacity:.5":""%>">
          <td class="q-lbl">
            Q<%=qr.getQuestionNumber()%>
            <%=qr.isNotAttempted()?"<br><span style='font-size:.63rem;color:var(--muted);font-weight:400'>skipped</span>":""%>
          </td>
          <td>
            <div class="q-txt"><%=qr.getQuestionText()!=null?qr.getQuestionText():"Question "+qr.getQuestionNumber()%></div>
            <%if(!ansDisp.isBlank()&&!qr.isNotAttempted()){%>
            <div style="font-size:.76rem;color:var(--soft);margin-top:.2rem;padding:.3rem .5rem;background:rgba(255,255,255,0.02);border-radius:5px;border-left:2px solid var(--border-h)">
              <em><%=ansDisp%></em>
            </div>
            <%}%>
            <div class="q-fb"><%=qr.isNotAttempted()?"":"&#128172; "%><%=fb%></div>
          </td>
          <td style="text-align:right">
            <span class="marks-tag <%=tag%>"><%=mo%>/<%=mx%></span>
          </td>
        </tr>
      <% } %>
      </tbody>
      <tfoot>
        <tr>
          <td colspan="2" style="padding:.9rem 1.2rem;font-family:var(--syne);font-weight:700">
            Total <%=optRule!=null&&!optRule.isBlank()?"(attempted only)":""%>
          </td>
          <td style="padding:.9rem 1.2rem;text-align:right">
            <span class="marks-tag mt-full" style="font-size:.9rem"><%=score%>/<%=maxMarks%></span>
          </td>
        </tr>
      </tfoot>
    </table>
  </div>
  <% } %>

  <div class="res-actions au d2">
    <a href="upload.html"   class="btn btn-cyan">Evaluate Another</a>
    <a href="history"       class="btn btn-ghost">View History</a>
    <a href="dashboard.jsp" class="btn btn-ghost">Dashboard</a>
  </div>

</div>
</main>

<% if (showConfetti) { %>
<script src="https://cdn.jsdelivr.net/npm/canvas-confetti@1.9.2/dist/confetti.browser.min.js"></script>
<script>
confetti({particleCount:160,spread:80,origin:{y:0}});
setTimeout(function(){confetti({particleCount:80,angle:60,spread:55,origin:{x:0}});},350);
setTimeout(function(){confetti({particleCount:80,angle:120,spread:55,origin:{x:1}});},600);
</script>
<% } %>
<script>
window.addEventListener('load',function(){
  setTimeout(function(){document.getElementById('progFill').style.width='<%=pctStr%>%';},200);
});
</script>
</body>
</html>
