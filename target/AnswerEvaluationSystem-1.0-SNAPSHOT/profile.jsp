<%@ page session="true" %>
<%@ page import="com.aes.dao.SubmissionDAO, com.aes.model.Submission, java.util.List" %>
<%
  if (session == null || session.getAttribute("userId") == null) {
    response.sendRedirect(request.getContextPath() + "/login.html"); return;
  }
  String userName = (String) session.getAttribute("userName");
  String email    = (String) session.getAttribute("email");
  int    userId   = (int)    session.getAttribute("userId");
  String init     = (userName != null && userName.length() > 0)
                    ? String.valueOf(userName.charAt(0)).toUpperCase() : "T";

  com.aes.dao.SubmissionDAO dao = new com.aes.dao.SubmissionDAO();
  java.util.List<com.aes.model.Submission> all = dao.getSubmissionsByStudent(userId);
  int total     = all.size();
  int bestScore = all.stream().filter(s -> s.getScore() != null)
                      .mapToInt(com.aes.model.Submission::getScore).max().orElse(0);
  long evaluated = all.stream().filter(s -> s.getScore() != null).count();
  int avgScore   = (evaluated > 0)
    ? (int)(all.stream().filter(s -> s.getScore() != null)
                .mapToInt(com.aes.model.Submission::getScore).sum() / evaluated)
    : 0;
%>
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Profile — evalAI</title>
<link rel="stylesheet" href="css/style.css">
</head>
<body>
<nav class="navbar">
  <a href="dashboard.jsp" class="nav-brand"><span class="brand-c">eval</span><span class="brand-t">AI</span></a>
  <ul class="nav-links">
    <li><a href="dashboard.jsp">Dashboard</a></li>
    <li><a href="upload.html">Upload</a></li>
    <li><a href="history">History</a></li>
    <li><a href="profile.jsp" class="active">Profile</a></li>
    <li><a href="logout">Logout</a></li>
  </ul>
  <span class="nav-spacer"></span>
  <a href="profile.jsp" class="nav-avatar"><%=init%></a>
</nav>

<main class="profile-page">
<div class="profile-wrap">

  <a href="dashboard.jsp" class="back-link au">&larr; Dashboard</a>

  <!-- Hero -->
  <div class="profile-hero au d1">
    <div class="profile-av-lg"><%=init%></div>
    <div style="font-family:var(--syne);font-size:1.4rem;font-weight:800;margin-bottom:.25rem"><%=userName%></div>
    <div style="color:var(--muted);font-size:.88rem"><%=email%></div>
    <div style="margin-top:.8rem">
      <span class="subj-chip">&#127979; Teacher Account</span>
    </div>
  </div>

  <!-- Stats -->
  <div class="stats-strip au d2" style="margin-bottom:1rem">
    <div class="stat-box">
      <div class="stat-val sv-c"><%=total%></div>
      <div class="stat-lbl">Evaluations</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-v"><%=avgScore%></div>
      <div class="stat-lbl">Avg Score</div>
    </div>
    <div class="stat-box">
      <div class="stat-val sv-g"><%=bestScore%></div>
      <div class="stat-lbl">Best Score</div>
    </div>
  </div>

  <!-- Info rows -->
  <div class="profile-body-card au d3">
    <div class="profile-row">
      <span class="pr-label">Full Name</span>
      <span class="pr-val"><%=userName%></span>
    </div>
    <div class="profile-row">
      <span class="pr-label">Email</span>
      <span class="pr-val"><%=email%></span>
    </div>
    <div class="profile-row">
      <span class="pr-label">Role</span>
      <span class="pr-val" style="color:var(--cyan)">Teacher</span>
    </div>
    <div class="profile-row">
      <span class="pr-label">Total Evaluations</span>
      <span class="pr-val"><%=total%></span>
    </div>
    <div class="profile-row">
      <span class="pr-label">Average Score</span>
      <span class="pr-val"><%=avgScore%></span>
    </div>
  </div>

  <!-- Actions -->
  <div class="pr-actions au d4">
    <a href="upload.html" class="btn btn-cyan">New Evaluation</a>
    <a href="history"     class="btn btn-ghost">View History</a>
    <a href="logout"      class="btn btn-danger">Logout</a>
  </div>

</div>
</main>
</body>
</html>
