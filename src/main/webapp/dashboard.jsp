<%@ page session="true" %>
<%@ page import="com.aes.dao.SubmissionDAO,com.aes.model.Submission,java.util.List" %>
<%
  if(session==null||session.getAttribute("userId")==null){
    response.sendRedirect(request.getContextPath()+"/login.html");return;
  }
  String userName=(String)session.getAttribute("userName");
  int userId=(int)session.getAttribute("userId");
  String init=userName!=null&&userName.length()>0?String.valueOf(userName.charAt(0)).toUpperCase():"U";
  String firstName=userName!=null?userName.split(" ")[0]:userName;
  com.aes.dao.SubmissionDAO dao=new com.aes.dao.SubmissionDAO();
  java.util.List<com.aes.model.Submission> all=dao.getSubmissionsByStudent(userId);
  int total=all.size();
  int bestScore=all.stream().filter(s->s.getScore()!=null).mapToInt(com.aes.model.Submission::getScore).max().orElse(0);
  long evaluated=all.stream().filter(s->s.getScore()!=null).count();
  int avgScore=evaluated>0?(int)(all.stream().filter(s->s.getScore()!=null).mapToInt(com.aes.model.Submission::getScore).sum()/evaluated):0;
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Dashboard — evalAI</title>
<link rel="stylesheet" href="css/style.css">
</head>
<body>
<nav class="navbar">
  <a href="dashboard.jsp" class="nav-brand"><span class="brand-c">eval</span><span class="brand-t">AI</span></a>
  <ul class="nav-links">
    <li><a href="dashboard.jsp" class="active">Dashboard</a></li>
    <li><a href="upload.html">Upload</a></li>
    <li><a href="history">History</a></li>
    <li><a href="profile.jsp">Profile</a></li>
    <li><a href="logout">Logout</a></li>
  </ul>
  <span class="nav-spacer"></span>
  <a href="profile.jsp" class="nav-avatar"><%=init%></a>
</nav>

<main class="page-body">
<div class="page-wrap">

  <div class="dash-hero au">
    <div class="live-badge"><span class="live-dot"></span> AI EVALUATION SYSTEM</div>
    <h1>Welcome back,<br><span class="c"><%=firstName%></span> <span class="v"><%=userName.contains(" ")?userName.substring(userName.indexOf(" ")+1):""%></span></h1>
    <p>Your AI-powered answer evaluation system. Upload, evaluate, track &mdash; all in one place.</p>
  </div>

  <div class="stats-strip au d1">
    <div class="stat-box">
      <div class="stat-val sv-c"><%=total%></div>
      <div class="stat-lbl">Evaluations</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-v"><%=avgScore%>%</div>
      <div class="stat-lbl">Avg Score</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-g"><%=bestScore%></div>
      <div class="stat-lbl">Best Score</div>
    </div>
  </div>

  <div class="cards-grid">
    <a href="upload.html" class="dash-card dash-card--eval au d1">
      <div class="card-icon-box">&#128196;</div>
      <div class="card-title">Evaluate Answer</div>
      <div class="card-desc">Upload question paper + answer sheet. AI scans every page automatically.</div>
      <span class="card-arrow">&rarr;</span>
    </a>
    <a href="history" class="dash-card dash-card--hist au d2">
      <div class="card-icon-box">&#128202;</div>
      <div class="card-title">History</div>
      <div class="card-desc">All past evaluations with per-question breakdown and student records.</div>
      <span class="card-arrow">&rarr;</span>
    </a>
    <a href="profile.jsp" class="dash-card dash-card--prof au d3">
      <div class="card-icon-box">&#128100;</div>
      <div class="card-title">Profile</div>
      <div class="card-desc">Manage your teacher account and preferences.</div>
      <span class="card-arrow">&rarr;</span>
    </a>
    <a href="logout" class="dash-card dash-card--out au d4">
      <div class="card-icon-box">&#128274;</div>
      <div class="card-title">Secure Logout</div>
      <div class="card-desc">Session invalidated instantly. All data protected.</div>
      <span class="card-arrow">&rarr;</span>
    </a>
  </div>

</div>
</main>
</body>
</html>