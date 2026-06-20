# evalAI — AI-Powered Answer Sheet Evaluation System

> Upload a question paper + student answer sheet. AI reads every page, matches answers, assigns marks, and generates a full report — in seconds.

![Java](https://img.shields.io/badge/Java-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-005C84?style=for-the-badge&logo=mysql&logoColor=white)
![Apache Tomcat](https://img.shields.io/badge/Apache%20Tomcat-F8DC75?style=for-the-badge&logo=apachetomcat&logoColor=black)
![Groq](https://img.shields.io/badge/Groq%20AI-00A67E?style=for-the-badge&logo=ai&logoColor=white)

---

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Database Setup](#database-setup)
- [Configuration](#configuration)
- [How to Run](#how-to-run)
- [How It Works](#how-it-works)
- [Screenshots](#screenshots)
- [API Key Setup](#api-key-setup)

---

## Overview

**evalAI** is a full-stack Java web application that automates the evaluation of student answer sheets using AI. Teachers can upload handwritten or typed PDFs, configure question groups and marking schemes, and receive instant AI-generated marks with detailed per-question feedback.

Built with Java Servlets + JSP on the backend and a custom bioluminescent dark-themed UI on the frontend.

---

## Features

- **AI Evaluation** — Groq LLaMA 3.3-70B (text) + LLaMA 4 Scout Vision (handwriting)
- **Multi-page PDF Support** — scans every page of the answer sheet
- **Flexible Question Patterns** — detects Q1, Q2, 1(a), 1(b), Part-A, Section-B and more
- **Optional Marking Rule** — "Attempt any 5 of 7 questions"
- **Pass / Fail Determination** — set custom passing marks per evaluation
- **Evaluation History** — search, filter by class/subject/date, sort, paginate
- **Per-question Breakdown** — marks + AI feedback for every question
- **Download Reports** — student PDF result card, class CSV, all-records PDF
- **Password Show/Hide** — eye toggle on login and signup
- **Student Memory** — remembers last student info for quick re-evaluation
- **Responsive Dark UI** — Syne + DM Sans fonts, bioluminescent theme

---

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java Servlets, JSP, JDBC |
| AI Engine | Groq API — LLaMA 3.3-70B + LLaMA 4 Scout Vision |
| PDF Processing | Apache PDFBox 3.x |
| OCR | Tesseract / Tess4J |
| Database | MySQL 8.x |
| Server | Apache Tomcat 9 |
| Build Tool | Maven |
| Frontend | HTML5, CSS3 (custom design system) |
| PDF Export | Apache PDFBox |
| CSV Export | Java Servlet response writer |

---

## Project Structure

```
answerEvaluation/
├── src/main/java/com/aes/
│   ├── util/
│   │   └── DBConnection.java           # MySQL connection
│   ├── model/
│   │   ├── User.java
│   │   ├── Submission.java             # includes optional rule, pass/fail
│   │   ├── QuestionConfig.java         # flexible question labels
│   │   └── QuestionResult.java         # per-question AI result
│   ├── dao/
│   │   ├── UserDAO.java
│   │   ├── SubmissionDAO.java
│   │   ├── QuestionResultDAO.java
│   │   └── HistoryDAO.java             # paginated history with filters
│   ├── service/
│   │   ├── PDFService.java             # 3-step extraction: digital → OCR → Vision
│   │   └── GeminiService.java          # Groq AI evaluation engine
│   └── servlet/
│       ├── LoginServlet.java
│       ├── SignupServlet.java
│       ├── LogoutServlet.java
│       ├── UploadServlet.java          # core evaluation flow
│       ├── HistoryServlet.java
│       ├── PDFViewServlet.java
│       └── DownloadServlet.java        # CSV + PDF export
│
├── src/main/webapp/
│   ├── WEB-INF/web.xml
│   ├── css/style.css                   # complete design system
│   ├── login.html
│   ├── signup.html
│   ├── upload.html                     # 3-step wizard
│   ├── dashboard.jsp
│   ├── result.jsp
│   ├── history.jsp                     # full history module
│   └── profile.jsp
│
├── pom.xml
└── database_schema.sql
```

---

## Database Setup

1. Open **MySQL Workbench** and run `database_schema.sql`

```sql
CREATE DATABASE IF NOT EXISTS answer_evaluation_db;
USE answer_evaluation_db;
```

The script creates all 4 tables:

| Table | Purpose |
|---|---|
| `users` | Teacher accounts |
| `submissions` | Answer sheet records + metadata |
| `question_results` | Per-question AI evaluation |
| `question_groups` | Question group config per submission |

---

## Configuration

### 1. Database Password

Open `src/main/java/com/aes/util/DBConnection.java`:

```java
private static final String PASSWORD = "YOUR_MYSQL_PASSWORD"; // ← change this
```

### 2. Groq API Key

Open `src/main/java/com/aes/service/GeminiService.java`:

```java
private static final String API_KEY_HARDCODED = "gsk_YOUR_KEY_HERE"; // ← change this
```

Get a free key at → **https://console.groq.com**

### 3. Tesseract OCR (Mac M1/M2)

```bash
arch -arm64 brew install tesseract
```

The paths in `PDFService.java` are set for Apple Silicon:
```java
private static final String TESS_DATA_PATH = "/opt/homebrew/share/tessdata";
System.setProperty("jna.library.path", "/opt/homebrew/lib");
```

For Intel Mac, change to `/usr/local/` instead of `/opt/homebrew/`.

---

## How to Run

### Backend (Java + Tomcat)

1. Open the project in **Eclipse**
2. Right-click project → **Properties → Web Project Settings** — note the context root (e.g. `answerEvaluation`)
3. Run MySQL and make sure `answer_evaluation_db` exists
4. Start Tomcat from the **Servers** tab
5. Open browser → `http://localhost:8080/answerEvaluation/login.html`

### Verify Backend is Running

Open this URL — you should see a JSON response:
```
http://localhost:8080/answerEvaluation/api/auth/me
```

---

## How It Works

```
Teacher uploads files
        ↓
UploadServlet receives PDFs + question config
        ↓
PDFService extracts content (3 steps):
  Step 1 → PDFBox digital text extraction (all pages)
  Step 2 → Tesseract OCR (if text extraction fails)
  Step 3 → Vision AI from images (if OCR fails)
        ↓
GeminiService sends to Groq API:
  • Typed answers   → LLaMA 3.3-70B (text model)
  • Handwritten     → LLaMA 4 Scout Vision (image model)
        ↓
AI matches each answer to its question label
  (Q1, Q2, 1(a), Part-A, etc.)
        ↓
Marks assigned per question → saved to DB
        ↓
Result page shows breakdown + pass/fail + feedback
```

---

## Screenshots

> Add screenshots here after running the project.

| Page | Description |
|---|---|
| Login | Clean dark auth page with password toggle |
| Dashboard | Stats strip + navigation cards |
| Upload | 3-step wizard with drag-drop PDF zones |
| Result | Score display + per-question table + confetti |
| History | Paginated table with search, filter, sort, download |
| Profile | Teacher account info + stats |

---

## API Key Setup

This project uses the **Groq API** (free tier available):

1. Go to [https://console.groq.com](https://console.groq.com)
2. Create a free account
3. Generate an API key
4. Paste it in `GeminiService.java` or set as environment variable:

```bash
export GROQ_API_KEY=gsk_your_key_here
```

**Models used:**
- `llama-3.3-70b-versatile` — for typed answer evaluation
- `meta-llama/llama-4-scout-17b-16e-instruct` — for handwritten answer recognition

---

## Author

**Gaurang Chouhan**  
Full-Stack Developer | Java + AI Enthusiast  
[LinkedIn](https://www.linkedin.com/in/gaurang-chouhan-68054630b/) · [GitHub](https://github.com/gaurangchouhan)

---

> Built as a college project with production-level architecture. Designed to save teachers hours of manual evaluation work.
