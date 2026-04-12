<%@ page session="true" %>
<%@ page import="
  com.aes.model.Submission,
  com.aes.model.QuestionResult,
  com.aes.dao.QuestionResultDAO,
  java.util.*,
  java.text.SimpleDateFormat
" %>
<%
  if (session == null || session.getAttribute("userId") == null) {
    response.sendRedirect(request.getContextPath() + "/login.html"); return;
  }
  String userName = (String) session.getAttribute("userName");
  String init     = (userName != null && userName.length() > 0)
                    ? String.valueOf(userName.charAt(0)).toUpperCase() : "T";

  @SuppressWarnings("unchecked")
  List<Submission> all         = (List<Submission>) request.getAttribute("allSubmissions");
  @SuppressWarnings("unchecked")
  List<Submission> submissions = (List<Submission>) request.getAttribute("submissions");
  String filterClass   = (String) request.getAttribute("filterClass");
  String filterSubject = (String) request.getAttribute("filterSubject");
  String filterStudent = (String) request.getAttribute("filterStudent");

  if (all         == null) all         = new ArrayList<>();
  if (submissions == null) submissions = new ArrayList<>();
  if (filterClass   == null) filterClass   = "";
  if (filterSubject == null) filterSubject = "";
  if (filterStudent == null) filterStudent = "";

  QuestionResultDAO qrDAO = new QuestionResultDAO();

  // Unique classes and subjects for filter dropdowns
  Set<String> classes  = new LinkedHashSet<>();
  Set<String> subjects = new LinkedHashSet<>();
  for (Submission s : all) {
    if (s.getClassName() != null  && !s.getClassName().isBlank())  classes.add(s.getClassName());
    if (s.getQuestionId() != null && !s.getQuestionId().isBlank()) subjects.add(s.getQuestionId());
  }

  // Stats on filtered list
  int total = submissions.size(), evald = 0, passed = 0, failed = 0;
  int scoreSum = 0, best = 0;
  for (Submission s : submissions) {
    if (s.getScore() != null) {
      evald++; scoreSum += s.getScore();
      if (s.getScore() > best) best = s.getScore();
    }
    if (Boolean.TRUE.equals(s.getIsPass()))  passed++;
    if (Boolean.FALSE.equals(s.getIsPass())) failed++;
  }
  int avg = evald > 0 ? scoreSum / evald : 0;
  SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a");
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Evaluation History — evalAI</title>
<link rel="stylesheet" href="css/style.css">
<script src="https://cdn.jsdelivr.net/npm/canvas-confetti@1.9.2/dist/confetti.browser.min.js"></script>
<style>
/* ── Filter bar ── */
.filter-bar {
  display:flex; align-items:center; gap:.7rem;
  flex-wrap:wrap; margin-bottom:1.5rem;
  padding:.9rem 1.1rem;
  background:var(--surface); border:1px solid var(--border);
  border-radius:var(--r-lg);
}
.filter-bar label { font-size:.72rem; font-weight:700; color:var(--muted); text-transform:uppercase; letter-spacing:.06em; flex-shrink:0; }
.fsel, .finput {
  background:rgba(255,255,255,0.05); border:1px solid var(--border);
  border-radius:var(--r-sm); color:var(--text); font-family:var(--dm);
  font-size:.85rem; padding:.45rem .85rem; outline:none; cursor:pointer;
  transition:border-color .2s;
}
.fsel:focus, .finput:focus { border-color:var(--cyan); }
.finput { min-width:160px; }
.filter-spacer { flex:1; }

/* ── Student card ── */
.stu-card {
  background:var(--surface); border:1px solid var(--border);
  border-radius:var(--r-lg); overflow:hidden; margin-bottom:1rem;
  transition:border-color .25s, box-shadow .25s;
}
.stu-card:hover { border-color:var(--border-h); box-shadow:0 4px 24px rgba(0,0,0,.25); }

.stu-head {
  display:flex; align-items:center; justify-content:space-between;
  padding:1rem 1.3rem; gap:.8rem; flex-wrap:wrap;
  border-bottom:1px solid var(--border);
  cursor:pointer; user-select:none;
}
.stu-head:hover { background:rgba(255,255,255,.02); }

.stu-left  { display:flex; align-items:center; gap:.75rem; }
.stu-av    {
  width:42px; height:42px; border-radius:50%; flex-shrink:0;
  background:linear-gradient(135deg,var(--cyan),var(--violet));
  display:flex; align-items:center; justify-content:center;
  font-family:var(--syne); font-weight:800; font-size:.95rem; color:#000;
}
.stu-name  { font-weight:700; font-size:.95rem; margin-bottom:.1rem; }
.stu-meta  { font-size:.76rem; color:var(--muted); }

.stu-right { display:flex; align-items:center; gap:.55rem; flex-wrap:wrap; }
.chip {
  padding:.24rem .7rem; border-radius:50px; font-size:.75rem; font-weight:600;
  background:var(--surface2); border:1px solid var(--border); color:var(--soft);
}
.chip-link { text-decoration:none; cursor:pointer; transition:all .2s; }
.chip-link:hover { border-color:var(--cyan); color:var(--cyan); }

.score-chip { padding:.28rem .85rem; border-radius:50px; font-family:var(--syne); font-weight:800; font-size:.9rem; }
.sc-hi  { background:rgba(0,230,118,0.12); border:1px solid rgba(0,230,118,.25); color:var(--green); }
.sc-mid { background:rgba(255,171,64,0.12); border:1px solid rgba(255,171,64,.25); color:var(--amber); }
.sc-lo  { background:rgba(255,82,82,0.12);  border:1px solid rgba(255,82,82,.25);  color:var(--red); }

.pass-badge { padding:.24rem .7rem; border-radius:50px; font-size:.75rem; font-weight:800; }
.pb-pass { background:rgba(0,230,118,0.12); border:1px solid rgba(0,230,118,.25); color:var(--green); }
.pb-fail { background:rgba(255,82,82,0.12);  border:1px solid rgba(255,82,82,.25);  color:var(--red); }

.chevron { font-size:.75rem; color:var(--muted); transition:transform .25s; margin-left:.4rem; }
.chevron.open { transform:rotate(180deg); }

/* ── Question breakdown ── */
.stu-body { padding:1rem 1.3rem; border-top:1px solid var(--border); display:none; }
.stu-body.open { display:block; }
.q-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(180px,1fr)); gap:.55rem; margin-bottom:.8rem; }
.q-item {
  padding:.65rem .8rem; background:rgba(255,255,255,0.02);
  border:1px solid var(--border); border-radius:var(--r-sm);
}
.q-label { font-family:var(--syne); font-weight:700; color:var(--cyan); font-size:.74rem; margin-bottom:.15rem; }
.q-score { font-family:var(--syne); font-weight:800; font-size:1rem; }
.q-ans   { font-size:.76rem; color:var(--soft); margin:.15rem 0; font-style:italic; white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.q-fb    { font-size:.71rem; color:var(--muted); line-height:1.35; }
.q-skip  { opacity:.45; }

.card-actions { display:flex; gap:.6rem; flex-wrap:wrap; padding-top:.6rem; border-top:1px solid var(--border); margin-top:.6rem; }

/* ── Download btn ── */
.dl-btn {
  display:inline-flex; align-items:center; gap:.4rem;
  background:rgba(0,245,212,0.08); border:1px solid rgba(0,245,212,.22);
  border-radius:var(--r-sm); padding:.42rem .9rem;
  color:var(--cyan); font-size:.8rem; font-weight:600;
  text-decoration:none; cursor:pointer; transition:all .2s;
}
.dl-btn:hover { background:rgba(0,245,212,0.16); }

.class-report-btn {
  display:inline-flex; align-items:center; gap:.4rem;
  background:rgba(184,79,255,0.10); border:1px solid rgba(184,79,255,.25);
  border-radius:var(--r-sm); padding:.45rem 1rem;
  color:var(--violet); font-size:.83rem; font-weight:600;
  text-decoration:none; cursor:pointer; transition:all .2s;
}
.class-report-btn:hover { background:rgba(184,79,255,0.18); }

/* ── Empty state ── */
.empty { text-align:center; padding:4rem 2rem; background:var(--surface); border:1px solid var(--border); border-radius:var(--r-lg); }
.empty-icon { font-size:3rem; opacity:.4; margin-bottom:.8rem; }
.empty h3 { font-family:var(--syne); color:var(--soft); margin-bottom:.5rem; }
.empty p  { font-size:.88rem; color:var(--muted); margin-bottom:1.4rem; }

/* ── Print-only PDF styles ── */
@media print {
  .navbar,.filter-bar,.card-actions,.dl-btn,.class-report-btn,
  .chevron,.stu-head { display:none !important; }
  .stu-body { display:block !important; }
  .stu-card { break-inside:avoid; box-shadow:none; border:1px solid #ccc; }
  body { background:#fff; color:#000; }
  .q-label,.q-score,.stu-name { color:#000 !important; }
  .score-chip,.pass-badge { border:1px solid #999; color:#000 !important; background:#eee !important; }
}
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

  <!-- Header -->
  <div class="section-hd au">
    <div>
      <a href="dashboard.jsp" class="back-link">&larr; Dashboard</a>
      <h1 class="page-title">Evaluation History</h1>
      <p style="color:var(--muted);font-size:.88rem;margin-top:.3rem">
        Evaluated by <%=userName%> &bull; <%=total%> record<%=total!=1?"s":""%> shown
      </p>
    </div>
    <a href="upload.html" class="btn btn-cyan">+ New Evaluation</a>
  </div>

  <!-- Stats strip -->
  <div class="stats-strip au d1" style="<%=passed+failed==0?"grid-template-columns:repeat(3,1fr)":"grid-template-columns:repeat(5,1fr)"%>">
    <div class="stat-box"><div class="stat-val sv-c"><%=total%></div><div class="stat-lbl">Records</div></div>
    <div class="stat-box"><div class="stat-val sv-v"><%=avg%></div><div class="stat-lbl">Avg Score</div></div>
    <div class="stat-box"><div class="stat-val sv-g"><%=best%></div><div class="stat-lbl">Best Score</div></div>
    <%if(passed+failed>0){%>
    <div class="stat-box"><div class="stat-val" style="color:var(--green)"><%=passed%></div><div class="stat-lbl">Passed</div></div>
    <div class="stat-box"><div class="stat-val" style="color:var(--red)"><%=failed%></div><div class="stat-lbl">Failed</div></div>
    <%}%>
  </div>

  <!-- Filter bar -->
  <form method="get" action="history" class="filter-bar au d2" id="filterForm">
    <label>&#128269;</label>
    <input class="finput" type="text" name="student" placeholder="Search student / roll ID..."
           value="<%=filterStudent%>" oninput="debounceSubmit()">

    <label>Class</label>
    <select class="fsel" name="class" onchange="document.getElementById('filterForm').submit()">
      <option value="">All Classes</option>
      <%for(String cls:classes){%>
      <option value="<%=cls%>" <%=cls.equals(filterClass)?"selected":""%>><%=cls%></option>
      <%}%>
    </select>

    <label>Subject</label>
    <select class="fsel" name="subject" onchange="document.getElementById('filterForm').submit()">
      <option value="">All Subjects</option>
      <%for(String sub:subjects){%>
      <option value="<%=sub%>" <%=sub.equals(filterSubject)?"selected":""%>><%=sub%></option>
      <%}%>
    </select>

    <%if(!filterClass.isBlank()||!filterSubject.isBlank()||!filterStudent.isBlank()){%>
    <a href="history" class="btn btn-ghost btn-sm">&#215; Clear</a>
    <%}%>

    <span class="filter-spacer"></span>

    <!-- Class report PDF download -->
    <%if(!filterClass.isBlank()){%>
    <a href="report?class=<%=java.net.URLEncoder.encode(filterClass,"UTF-8")%><%=!filterSubject.isBlank()?"&subject="+java.net.URLEncoder.encode(filterSubject,"UTF-8"):""%>"
       class="class-report-btn">
      &#128196; Class Report PDF
    </a>
    <%}%>

    <!-- Print all visible -->
    <button type="button" class="dl-btn" onclick="window.print()">&#128424; Print / Save PDF</button>
  </form>

  <!-- Cards -->
  <%if(submissions.isEmpty()){%>
  <div class="empty au">
    <div class="empty-icon">&#128465;</div>
    <h3><%=total==0&&all.isEmpty()?"No evaluations yet":"No results for this filter"%></h3>
    <p><%=all.isEmpty()?"Upload your first answer sheet to get started.":"Try changing the class or subject filter."%></p>
    <%if(all.isEmpty()){%>
    <a href="upload.html" class="btn btn-cyan">Upload Now</a>
    <%}else{%>
    <a href="history" class="btn btn-ghost">Clear Filter</a>
    <%}%>
  </div>
  <%} else {
    int idx=0;
    for(Submission s:submissions){
      idx++;
      List<QuestionResult> qrs = qrDAO.getBySubmission(s.getId());
      int sc  = s.getScore()!=null ? s.getScore() : 0;
      int mx  = s.getDisplayMaxMarks()!=null ? s.getDisplayMaxMarks() : sc;
      String sn   = s.getStudentName()!=null&&!s.getStudentName().isBlank()   ? s.getStudentName()   : "Unknown Student";
      String sri  = s.getStudentRollId()!=null&&!s.getStudentRollId().isBlank() ? s.getStudentRollId() : "—";
      String cls  = s.getClassName()!=null&&!s.getClassName().isBlank()   ? s.getClassName()   : "—";
      String subj = s.getQuestionId()!=null ? s.getQuestionId() : "—";
      String sinit= sn.length()>0 ? String.valueOf(sn.charAt(0)).toUpperCase() : "?";
      double pct  = mx>0 ? (double)sc/mx*100 : 0;
      String scCls= pct>=75?"sc-hi":pct>=40?"sc-mid":"sc-lo";
      String timeStr = s.getUploadTime()!=null ? sdf.format(s.getUploadTime()) : "—";
      String cardId  = "card_"+idx;
  %>
  <div class="stu-card au" style="animation-delay:<%=idx*0.05%>s" id="<%=cardId%>">
    <div class="stu-head" onclick="toggleCard('<%=cardId%>')">
      <div class="stu-left">
        <div class="stu-av"><%=sinit%></div>
        <div>
          <div class="stu-name"><%=sn%></div>
          <div class="stu-meta">Roll: <%=sri%> &nbsp;&bull;&nbsp; <%=cls%> &nbsp;&bull;&nbsp; <%=subj%> &nbsp;&bull;&nbsp; <%=timeStr%></div>
        </div>
      </div>
      <div class="stu-right">
        <span class="score-chip <%=scCls%>"><%=sc%>/<%=mx%></span>
        <%if(s.getIsPass()!=null){%>
        <span class="pass-badge <%=s.getIsPass()?"pb-pass":"pb-fail"%>"><%=s.getIsPass()?"PASS":"FAIL"%></span>
        <%}%>
        <%if(s.getOptionalRule()!=null&&!s.getOptionalRule().isBlank()){%>
        <span class="chip" style="background:rgba(255,171,64,.08);border-color:rgba(255,171,64,.2);color:var(--amber)">&#128204;</span>
        <%}%>
        <span class="chip"><%=s.getPdfPageCount()!=null?s.getPdfPageCount()+" pg":""+"1 pg"%></span>
        <span class="chevron" id="chev_<%=cardId%>">&#9660;</span>
      </div>
    </div>

    <div class="stu-body" id="body_<%=cardId%>">
      <%if(!qrs.isEmpty()){%>
      <div class="q-grid">
        <%for(QuestionResult qr:qrs){
          int mo=qr.getMarksObtained(), mxq=qr.getMaxMarks();
          String qc = qr.isNotAttempted()?"var(--muted)":(mo==mxq?"var(--green)":mo==0?"var(--red)":"var(--amber)");
          String ans=qr.getStudentAnswer()!=null?qr.getStudentAnswer():"";
          String fb =qr.getFeedback()!=null?qr.getFeedback():"";
          if(ans.length()>50)ans=ans.substring(0,50)+"...";
          if(fb.length()>80)fb=fb.substring(0,80)+"...";
        %>
        <div class="q-item <%=qr.isNotAttempted()?"q-skip":""%>">
          <div class="q-label">Q<%=qr.getQuestionNumber()%><%=qr.isNotAttempted()?" &nbsp;&#128683;":""%></div>
          <div class="q-score" style="color:<%=qc%>"><%=mo%><span style="color:var(--muted);font-size:.78rem">/<%=mxq%></span></div>
          <%if(!ans.isBlank()&&!qr.isNotAttempted()){%><div class="q-ans"><%=ans%></div><%}%>
          <%if(!fb.isBlank()){%><div class="q-fb"><%=fb%></div><%}%>
        </div>
        <%}%>
      </div>
      <%}%>

      <%if(s.getOptionalRule()!=null&&!s.getOptionalRule().isBlank()){%>
      <div style="font-size:.78rem;color:var(--amber);margin-bottom:.6rem">&#128204; <%=s.getOptionalRule()%></div>
      <%}%>

      <div class="card-actions">
        <a href="viewpdf?id=<%=s.getId()%>&type=answer"   target="_blank" class="dl-btn">&#128196; Answer PDF</a>
        <a href="viewpdf?id=<%=s.getId()%>&type=question" target="_blank" class="dl-btn">&#128203; Question PDF</a>
        <button type="button" class="dl-btn" onclick="printCard('<%=cardId%>')">&#128424; Print This</button>
        <button type="button" class="dl-btn" onclick="copySummary('<%=sn%>','<%=sri%>','<%=subj%>',<%=sc%>,<%=mx%>,'<%=s.getIsPass()!=null?(s.getIsPass()?"PASS":"FAIL"):""%>')">&#128203; Copy Summary</button>
      </div>
    </div>
  </div>
  <%}}%>

</div>
</main>

<div id="toastMsg" style="
  position:fixed;bottom:2rem;left:50%;transform:translateX(-50%) translateY(100px);
  background:var(--surface);border:1px solid var(--border);border-radius:var(--r-sm);
  padding:.7rem 1.4rem;font-size:.85rem;color:var(--cyan);
  transition:transform .3s;z-index:9999;pointer-events:none;
"></div>

<script>
// Toggle card expand/collapse
function toggleCard(id){
  var body=document.getElementById('body_'+id);
  var chev=document.getElementById('chev_'+id);
  var open=body.classList.contains('open');
  body.classList.toggle('open',!open);
  chev.classList.toggle('open',!open);
}

// Expand all for print
function printCard(id){
  document.getElementById('body_'+id).classList.add('open');
  setTimeout(function(){window.print();},100);
}

// Debounce search input
var dbTimer;
function debounceSubmit(){
  clearTimeout(dbTimer);
  dbTimer=setTimeout(function(){document.getElementById('filterForm').submit();},500);
}

// Copy summary to clipboard
function copySummary(name,roll,subj,score,mx,status){
  var txt='Student: '+name+'\nRoll ID: '+roll+'\nSubject: '+subj+'\nScore: '+score+'/'+mx+(status?' | '+status:'');
  navigator.clipboard.writeText(txt).then(function(){showToast('Summary copied!');});
}

function showToast(msg){
  var t=document.getElementById('toastMsg');
  t.textContent=msg;
  t.style.transform='translateX(-50%) translateY(0)';
  setTimeout(function(){t.style.transform='translateX(-50%) translateY(100px)';},2500);
}

// Auto-expand first card
window.addEventListener('load',function(){
  var first=document.querySelector('.stu-card');
  if(first){
    var id=first.id;
    toggleCard(id);
  }
});
</script>
</body>
</html>
