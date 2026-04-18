<%@ page session="true" %>
<%@ page import="
  com.aes.model.Submission,
  com.aes.model.QuestionResult,
  com.aes.dao.QuestionResultDAO,
  java.util.ArrayList,
  java.util.List,
  java.util.LinkedHashSet,
  java.util.Set,
  java.text.SimpleDateFormat
" %>
<%
  if (session == null || session.getAttribute("userId") == null) {
    response.sendRedirect(request.getContextPath() + "/login.html"); return;
  }
  String userName = (String) session.getAttribute("userName");
  if (userName == null) userName = "Teacher";
  String navInit = String.valueOf(userName.charAt(0)).toUpperCase();

  @SuppressWarnings("unchecked")
  List<Submission> all = (List<Submission>) request.getAttribute("allSubmissions");
  @SuppressWarnings("unchecked")
  List<Submission> submissions = (List<Submission>) request.getAttribute("submissions");
  String filterClass   = (String) request.getAttribute("filterClass");
  String filterSubject = (String) request.getAttribute("filterSubject");
  String filterStudent = (String) request.getAttribute("filterStudent");

  if (all         == null) all         = new ArrayList<Submission>();
  if (submissions == null) submissions = new ArrayList<Submission>();
  if (filterClass   == null) filterClass   = "";
  if (filterSubject == null) filterSubject = "";
  if (filterStudent == null) filterStudent = "";

  QuestionResultDAO qrDAO = new QuestionResultDAO();
  SimpleDateFormat sdf    = new SimpleDateFormat("dd MMM yyyy, hh:mm a");

  // Collect unique classes & subjects (case-normalized display)
  Set<String> classes  = new LinkedHashSet<String>();
  Set<String> subjects = new LinkedHashSet<String>();
  for (Submission s : all) {
    if (s.getClassName()  != null && !s.getClassName().isBlank())  classes.add(s.getClassName().trim());
    if (s.getQuestionId() != null && !s.getQuestionId().isBlank()) subjects.add(s.getQuestionId().trim());
  }

  // Stats on FILTERED list
  int total = submissions.size(), evald = 0, passed = 0, failed = 0, scoreSum = 0, best = 0;
  for (Submission s : submissions) {
    if (s.getScore() != null) {
      evald++; scoreSum += s.getScore();
      if (s.getScore() > best) best = s.getScore();
    }
    if (Boolean.TRUE.equals(s.getIsPass()))  passed++;
    if (Boolean.FALSE.equals(s.getIsPass())) failed++;
  }
  int avg = evald > 0 ? scoreSum / evald : 0;
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>History — evalAI</title>
<link rel="stylesheet" href="css/style.css">
<style>
/* ── Stats strip — FIXED layout (no black box) ── */
.stats-grid {
  display:grid;
  grid-template-columns:repeat(5,1fr);
  gap:.75rem;
  margin-bottom:1.4rem;
}
.stat-box {
  background:var(--surface);
  border:1px solid var(--border);
  border-radius:var(--r-lg);
  padding:1.1rem 1rem;
  text-align:center;
}
.stat-val { font-family:var(--syne);font-weight:900;font-size:2rem;line-height:1; }
.sv-c  { color:var(--cyan); }
.sv-v  { color:var(--violet); }
.sv-g  { color:var(--green); }
.sv-p  { color:var(--green); }
.sv-f  { color:var(--red); }
.stat-lbl { font-size:.72rem;font-weight:700;text-transform:uppercase;letter-spacing:.08em;color:var(--muted);margin-top:.4rem; }

/* ── Filter bar ── */
.filter-bar {
  display:flex;align-items:center;gap:.65rem;flex-wrap:wrap;
  margin-bottom:1.3rem;padding:.85rem 1.1rem;
  background:var(--surface);border:1px solid var(--border);border-radius:var(--r-lg);
}
.filter-bar label {font-size:.7rem;font-weight:700;color:var(--muted);text-transform:uppercase;letter-spacing:.06em;flex-shrink:0}
.fsel,.finput {
  background:rgba(255,255,255,0.05);border:1px solid var(--border);
  border-radius:var(--r-sm);color:var(--text);font-family:var(--dm);
  font-size:.85rem;padding:.45rem .85rem;outline:none;cursor:pointer;transition:border-color .2s;
}
.fsel:focus,.finput:focus{border-color:var(--cyan)}
.finput{min-width:190px}
.filter-spacer{flex:1}

/* ── Action buttons ── */
.act-btn {
  display:inline-flex;align-items:center;gap:.35rem;
  border-radius:var(--r-sm);padding:.42rem .9rem;
  font-size:.8rem;font-weight:600;text-decoration:none;cursor:pointer;
  transition:all .2s;font-family:var(--dm);border:1px solid;
}
.act-cyan  {background:rgba(0,245,212,0.08);border-color:rgba(0,245,212,.22);color:var(--cyan)}
.act-cyan:hover{background:rgba(0,245,212,0.18)}
.act-violet{background:rgba(184,79,255,0.10);border-color:rgba(184,79,255,.25);color:var(--violet)}
.act-violet:hover{background:rgba(184,79,255,0.18)}
.act-amber {background:rgba(255,171,64,0.10);border-color:rgba(255,171,64,.25);color:var(--amber)}
.act-amber:hover{background:rgba(255,171,64,0.18)}
.act-ghost {background:rgba(255,255,255,0.04);border-color:var(--border);color:var(--soft)}
.act-ghost:hover{border-color:var(--border-h)}

/* ── Student card ── */
.stu-card{background:var(--surface);border:1px solid var(--border);border-radius:var(--r-lg);overflow:hidden;margin-bottom:.9rem;transition:border-color .25s,box-shadow .25s}
.stu-card:hover{border-color:var(--border-h);box-shadow:0 4px 24px rgba(0,0,0,.22)}
.stu-head{display:flex;align-items:center;justify-content:space-between;padding:.95rem 1.3rem;gap:.8rem;flex-wrap:wrap;cursor:pointer;user-select:none}
.stu-head:hover{background:rgba(255,255,255,.02)}
.stu-left{display:flex;align-items:center;gap:.72rem}
.stu-av{width:42px;height:42px;border-radius:50%;flex-shrink:0;background:linear-gradient(135deg,var(--cyan),var(--violet));display:flex;align-items:center;justify-content:center;font-family:var(--syne);font-weight:800;font-size:.95rem;color:#000}
.stu-name{font-weight:700;font-size:.94rem;margin-bottom:.1rem}
.stu-sub{font-size:.75rem;color:var(--muted)}
.stu-right{display:flex;align-items:center;gap:.5rem;flex-wrap:wrap}
.chip{padding:.22rem .68rem;border-radius:50px;font-size:.74rem;font-weight:600;background:var(--surface2);border:1px solid var(--border);color:var(--soft)}
.sc{padding:.26rem .82rem;border-radius:50px;font-family:var(--syne);font-weight:800;font-size:.9rem}
.sc-hi{background:rgba(0,230,118,0.12);border:1px solid rgba(0,230,118,.25);color:var(--green)}
.sc-mid{background:rgba(255,171,64,0.12);border:1px solid rgba(255,171,64,.25);color:var(--amber)}
.sc-lo{background:rgba(255,82,82,0.12);border:1px solid rgba(255,82,82,.25);color:var(--red)}
.pb{padding:.22rem .68rem;border-radius:50px;font-size:.74rem;font-weight:800}
.pb-p{background:rgba(0,230,118,0.12);border:1px solid rgba(0,230,118,.25);color:var(--green)}
.pb-f{background:rgba(255,82,82,0.12);border:1px solid rgba(255,82,82,.25);color:var(--red)}
.chev{font-size:.7rem;color:var(--muted);transition:transform .25s;margin-left:.3rem}
.chev.open{transform:rotate(180deg)}

/* ── Question breakdown ── */
.stu-body{display:none;padding:1rem 1.3rem;border-top:1px solid var(--border)}
.stu-body.open{display:block}
.qgrid{display:grid;grid-template-columns:repeat(auto-fill,minmax(185px,1fr));gap:.5rem;margin-bottom:.8rem}
.qi{padding:.65rem .8rem;background:rgba(255,255,255,0.025);border:1px solid var(--border);border-radius:var(--r-sm)}
.qi.skip{opacity:.45}
.ql{font-family:var(--syne);font-weight:700;color:var(--cyan);font-size:.73rem;margin-bottom:.1rem}
.qsc{font-family:var(--syne);font-weight:800;font-size:.98rem}
.qans{font-size:.74rem;color:var(--soft);margin:.12rem 0;font-style:italic;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.qfb{font-size:.7rem;color:var(--muted);line-height:1.3}
.card-btns{display:flex;gap:.5rem;flex-wrap:wrap;padding-top:.65rem;border-top:1px solid var(--border);margin-top:.55rem}

/* ── Empty ── */
.empty{text-align:center;padding:3.5rem 2rem;background:var(--surface);border:1px solid var(--border);border-radius:var(--r-lg)}
.empty-icon{font-size:3rem;opacity:.4;margin-bottom:.8rem}
.empty h3{font-family:var(--syne);color:var(--soft);margin-bottom:.5rem}
.empty p{font-size:.87rem;color:var(--muted);margin-bottom:1.3rem}

/* ── Toast ── */
#toast{position:fixed;bottom:2rem;left:50%;transform:translateX(-50%) translateY(120px);background:var(--surface);border:1px solid var(--cyan);border-radius:var(--r-sm);padding:.65rem 1.4rem;font-size:.84rem;color:var(--cyan);transition:transform .3s;z-index:9999;pointer-events:none}

@media(max-width:768px){.stats-grid{grid-template-columns:repeat(3,1fr)}}
@media print{
  .navbar,.filter-bar,.card-btns,.chev{display:none!important}
  .stu-body{display:block!important}
  .stu-card{break-inside:avoid;box-shadow:none;border:1px solid #ccc}
  body{background:#fff;color:#000}
  .stu-name,.ql,.qsc{color:#000!important}
  .sc,.pb,.chip{border:1px solid #999;color:#000!important;background:#eee!important}
  .stu-av{background:#ddd!important;color:#000!important}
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
  <a href="profile.jsp" class="nav-avatar"><%=navInit%></a>
</nav>

<main class="history-page">
<div class="history-wrap">

  <!-- Header -->
  <div class="section-hd au">
    <div>
      <a href="dashboard.jsp" class="back-link">&larr; Dashboard</a>
      <h1 class="page-title">Evaluation History</h1>
      <p style="color:var(--muted);font-size:.87rem;margin-top:.3rem">
        <%=userName%> &bull; <%=total%> record<%=total!=1?"s":""%><%=!filterClass.isBlank()?" in "+filterClass:""%>
      </p>
    </div>
    <a href="upload.html" class="btn btn-cyan">+ New Evaluation</a>
  </div>

  <!-- Stats — FIXED: all 5 boxes same size, no black box -->
  <div class="stats-grid au d1">
    <div class="stat-box">
      <div class="stat-val sv-c"><%=total%></div>
      <div class="stat-lbl">Records</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-v"><%=avg%></div>
      <div class="stat-lbl">Avg Score</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-g"><%=best%></div>
      <div class="stat-lbl">Best Score</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-p"><%=passed%></div>
      <div class="stat-lbl">Passed</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-f"><%=failed%></div>
      <div class="stat-lbl">Failed</div>
    </div>
  </div>

  <!-- Filter bar -->
  <form method="get" action="history" class="filter-bar au d2" id="filterForm">
    <label>&#128269;</label>
    <input class="finput" type="text" name="student"
           placeholder="Search student name or roll ID..."
           value="<%=filterStudent%>" oninput="debounce()">

    <label>Class</label>
    <select class="fsel" name="class" onchange="document.getElementById('filterForm').submit()">
      <option value="">All Classes</option>
      <%for(String cls:classes){%>
      <option value="<%=cls%>" <%=cls.equalsIgnoreCase(filterClass)?"selected":""%>><%=cls%></option>
      <%}%>
    </select>

    <label>Subject</label>
    <select class="fsel" name="subject" onchange="document.getElementById('filterForm').submit()">
      <option value="">All Subjects</option>
      <%for(String sub:subjects){%>
      <option value="<%=sub%>" <%=sub.equalsIgnoreCase(filterSubject)?"selected":""%>><%=sub%></option>
      <%}%>
    </select>

    <%if(!filterClass.isBlank()||!filterSubject.isBlank()||!filterStudent.isBlank()){%>
    <a href="history" class="act-btn act-ghost" style="text-decoration:none">&#215; Clear</a>
    <%}%>

    <span class="filter-spacer"></span>

    <!-- Class Report — PDF -->
    <%if(!filterClass.isBlank()){%>
    <a href="report?class=<%=java.net.URLEncoder.encode(filterClass,"UTF-8")%><%=!filterSubject.isBlank()?"&subject="+java.net.URLEncoder.encode(filterSubject,"UTF-8"):""%>"
       class="act-btn act-violet" target="_blank">&#128196; Class Report PDF</a>
    <!-- Class Report — Excel -->
    <a href="excel?type=class&class=<%=java.net.URLEncoder.encode(filterClass,"UTF-8")%><%=!filterSubject.isBlank()?"&subject="+java.net.URLEncoder.encode(filterSubject,"UTF-8"):""%>"
       class="act-btn act-amber">&#128202; Class Excel</a>
    <%}%>

    <button type="button" class="act-btn act-ghost" onclick="window.print()">&#128424; Print / PDF</button>
  </form>

  <!-- Cards -->
  <%if(submissions.isEmpty()){%>
  <div class="empty au">
    <div class="empty-icon">&#128465;</div>
    <h3><%=all.isEmpty()?"No evaluations yet":"No results for this filter"%></h3>
    <p><%=all.isEmpty()
        ?"Upload your first answer sheet to get started."
        :"Try a different class, subject, or clear the filter."%></p>
    <%if(all.isEmpty()){%>
    <a href="upload.html" class="btn btn-cyan">Upload Now</a>
    <%}else{%>
    <a href="history" class="btn btn-ghost" style="text-decoration:none">Clear Filter</a>
    <%}%>
  </div>

  <%}else{
    int idx=0;
    for(Submission s:submissions){
      idx++;
      List<QuestionResult> qrs = qrDAO.getBySubmission(s.getId());
      // FIXED: Always calculate actual score and max from question_results
      // This ensures OM's 5/5 shows correctly even if DB has wrong 0/1
      int scFromQR  = 0;
      int mxFromQR  = 0;
      int mxAttQR   = 0; // max marks of attempted questions only
      for (QuestionResult qr4 : qrs) {
        scFromQR += qr4.getMarksObtained();
        mxFromQR += qr4.getMaxMarks();
        if (!qr4.isNotAttempted()) mxAttQR += qr4.getMaxMarks();
      }
      // Determine actual score
      int storedSc  = s.getScore() != null ? s.getScore() : 0;
      int storedMax = s.getDisplayMaxMarks() != null ? s.getDisplayMaxMarks() : 0;
      // Use question_results if we have them; else fall back to stored values
      int sc, mx;
      if (mxFromQR > 0) {
        sc = scFromQR; // always use Q-results score
        // For optional questions, use attempted max; otherwise total max
        boolean hasOpt = (s.getOptionalRule() != null && !s.getOptionalRule().isBlank());
        mx = (hasOpt && mxAttQR > 0) ? mxAttQR : mxFromQR;
      } else {
        // No question_results — use stored values
        sc = storedSc;
        mx = (storedMax > 0 && storedMax >= sc) ? storedMax : (sc > 0 ? sc : 1);
      }
      String sn   = (s.getStudentName()!=null   && !s.getStudentName().isBlank())   ? s.getStudentName()   : "Unknown Student";
      String sri  = (s.getStudentRollId()!=null && !s.getStudentRollId().isBlank()) ? s.getStudentRollId() : "—";
      String cls  = (s.getClassName()!=null     && !s.getClassName().isBlank())     ? s.getClassName()     : "—";
      String subj = s.getQuestionId()!=null ? s.getQuestionId() : "—";
      String sinit= String.valueOf(sn.charAt(0)).toUpperCase();
      double pct  = mx>0 ? (double)sc/mx*100.0 : 0;
      String scCls= pct>=75?"sc-hi":pct>=40?"sc-mid":"sc-lo";
      String timeStr = s.getUploadTime()!=null ? sdf.format(s.getUploadTime()) : "—";
      String cardId  = "c"+idx;
      int pages = s.getPdfPageCount()!=null ? s.getPdfPageCount() : 1;
  %>
  <div class="stu-card au" style="animation-delay:<%=idx*0.04%>s">
    <div class="stu-head" onclick="toggle('<%=cardId%>')">
      <div class="stu-left">
        <div class="stu-av"><%=sinit%></div>
        <div>
          <div class="stu-name"><%=sn%></div>
          <div class="stu-sub">Roll: <%=sri%> &nbsp;&bull;&nbsp; <%=cls%> &nbsp;&bull;&nbsp; <%=subj%> &nbsp;&bull;&nbsp; <%=timeStr%><%=pages>1?" &nbsp;&bull;&nbsp; "+pages+" pages":""%></div>
        </div>
      </div>
      <div class="stu-right">
        <span class="sc <%=scCls%>"><%=sc%>/<%=mx%></span>
        <%if(s.getIsPass()!=null){%>
        <span class="pb <%=s.getIsPass()?"pb-p":"pb-f"%>"><%=s.getIsPass()?"PASS":"FAIL"%></span>
        <%}%>
        <%if(s.getOptionalRule()!=null&&!s.getOptionalRule().isBlank()){%>
        <span class="chip" style="background:rgba(255,171,64,.08);border-color:rgba(255,171,64,.2);color:var(--amber)">Optional</span>
        <%}%>
        <span class="chev" id="chev_<%=cardId%>">&#9660;</span>
      </div>
    </div>

    <div class="stu-body" id="body_<%=cardId%>">

      <%if(!qrs.isEmpty()){%>
      <div class="qgrid">
        <%for(QuestionResult qr:qrs){
          int mo=qr.getMarksObtained(), mxq=qr.getMaxMarks();
          String qcolor= qr.isNotAttempted()?"var(--muted)":(mo==mxq?"var(--green)":mo==0?"var(--red)":"var(--amber)");
          String ans= qr.getStudentAnswer()!=null ? qr.getStudentAnswer() : "";
          String fb = qr.getFeedback()!=null ? qr.getFeedback() : "";
          if(ans.length()>55) ans=ans.substring(0,55)+"...";
          if(fb.length()>90)  fb=fb.substring(0,90)+"...";
        %>
        <div class="qi<%=qr.isNotAttempted()?" skip":""%>">
          <div class="ql">Q<%=qr.getQuestionNumber()%><%=qr.isNotAttempted()?" (skipped)":""%></div>
          <div class="qsc" style="color:<%=qcolor%>"><%=mo%><span style="color:var(--muted);font-size:.75rem">/<%=mxq%></span></div>
          <%if(!ans.isBlank()&&!qr.isNotAttempted()){%><div class="qans"><%=ans%></div><%}%>
          <%if(!fb.isBlank()){%><div class="qfb"><%=fb%></div><%}%>
        </div>
        <%}%>
      </div>
      <%}else{%>
      <p style="color:var(--muted);font-size:.84rem;margin-bottom:.75rem">No per-question breakdown available for this submission.</p>
      <%}%>

      <!-- Action buttons — PDF, Excel, View PDFs, Copy, Print -->
      <div class="card-btns">
        <!-- Detailed result PDF (with full Q&A evaluation) -->
        <a href="studentresult?id=<%=s.getId()%>" target="_blank" class="act-btn act-violet">
          &#128196; Result PDF
        </a>
        <!-- Individual Excel download -->
        <a href="excel?type=student&id=<%=s.getId()%>" class="act-btn act-amber">
          &#128202; Excel
        </a>
        <!-- Original PDFs -->
        <a href="viewpdf?id=<%=s.getId()%>&type=answer"   target="_blank" class="act-btn act-ghost">&#128196; Answer PDF</a>
        <a href="viewpdf?id=<%=s.getId()%>&type=question" target="_blank" class="act-btn act-ghost">&#128203; Question PDF</a>
        <button class="act-btn act-cyan" onclick="copySummary('<%=sn%>','<%=sri%>','<%=cls%>','<%=subj%>',<%=sc%>,<%=mx%>,'<%=s.getIsPass()!=null?(s.getIsPass()?"PASS":"FAIL"):""%>')">
          &#128203; Copy Summary
        </button>
        <button class="act-btn act-ghost" onclick="printOne('<%=cardId%>')">&#128424; Print</button>
      </div>
    </div>
  </div>
  <%}}%>

</div>
</main>

<div id="toast"></div>

<script>
function toggle(id){
  var b=document.getElementById('body_'+id);
  var c=document.getElementById('chev_'+id);
  var open=b.classList.contains('open');
  b.classList.toggle('open',!open);
  c.classList.toggle('open',!open);
}
window.addEventListener('load',function(){
  var first=document.querySelector('.stu-card');
  if(first){
    var onclick=first.querySelector('.stu-head').getAttribute('onclick');
    var id=onclick.match(/'([^']+)'/)[1];
    toggle(id);
  }
});
function printOne(id){
  document.getElementById('body_'+id).classList.add('open');
  setTimeout(function(){window.print();},150);
}
var dbTimer=null;
function debounce(){
  clearTimeout(dbTimer);
  dbTimer=setTimeout(function(){document.getElementById('filterForm').submit();},600);
}
function copySummary(name,roll,cls,subj,score,mx,status){
  var txt='Student: '+name+'\nRoll ID: '+roll+'\nClass:   '+cls+'\nSubject: '+subj+'\nScore:   '+score+'/'+mx+(status?' | '+status:'');
  if(navigator.clipboard){
    navigator.clipboard.writeText(txt).then(function(){showToast('Summary copied!');});
  }else{
    var el=document.createElement('textarea');
    el.value=txt; document.body.appendChild(el); el.select();
    document.execCommand('copy'); document.body.removeChild(el);
    showToast('Copied!');
  }
}
function showToast(msg){
  var t=document.getElementById('toast');
  t.textContent=msg;
  t.style.transform='translateX(-50%) translateY(0)';
  setTimeout(function(){t.style.transform='translateX(-50%) translateY(120px)';},2800);
}
</script>
</body>
</html>
