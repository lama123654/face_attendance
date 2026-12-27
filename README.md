# Face Recognition-Based Office Attendance Management System

A single Android app that records office attendance by recognising employees' faces at an entrance kiosk, backed by a Python FastAPI server and a MySQL database.

Final-year BIT project by [**lama123654**](https://github.com/lama123654) · [College name] · 2026

---

## Features

**Attendance kiosk**
- On-device face recognition: ML Kit face detection, 5-point alignment, MobileFaceNet embeddings and cosine-similarity matching
- Random liveness challenge (blink, smile or turn your head) against photo attacks
- PIN fallback after three failed face attempts; five wrong PINs lock it for 15 minutes
- Check-out allowed even if the employee forgot to check in (marked *Missing check-in* for an admin to fix)
- Kiosk mode: opens straight to the attendance screen and blocks Back; an admin leaves it by long-pressing the title

**Administrators**
- Dashboard with today's numbers and a live attendance list
- Employees: add, edit, search, deactivate, enroll faces (5 guided samples), set kiosk PINs
- Employee page with this month's totals, and an attendance calendar coloured by status with day-by-day cards
- Attendance records: fix missing check-outs and check-ins, add manual entries (always with a reason, recorded with the admin's ID)
- Reports (attendance, summary, late, early departure, missing check-out, missing check-in, overtime, absent) with charts, as PDF or Excel
- Office settings: hours, grace period, working days, absence time, minimum overtime
- Admin accounts, kiosk page (activate or deactivate the device, kiosk mode)

**Employees**
- Own attendance, monthly summary and profile; change password (required at first login)

**Attendance rules (automatic)**
- Late arrival after the grace period, early departure, working hours
- Overtime counted only once it reaches the minimum (default 30 minutes)
- Missing check-out after office hours; absence after the absence time on working days
- Holiday rule: if nobody attends on a working day, nobody is marked absent

## Technology

| Part | Technology |
|---|---|
| Android app | Java, XML, Material Design 3, CameraX, Google ML Kit, LiteRT (TensorFlow Lite), Retrofit (minSdk 26, targetSdk 36) |
| Face model | MobileFaceNet, 112×112 input, 128-number embedding |
| Server | Python 3.11, FastAPI, SQLAlchemy, PyMySQL, bcrypt, PyJWT, openpyxl, ReportLab |
| Database | MySQL 8.0 |

Face images never leave the phone: only the 128-number embeddings are sent to the server.

## Project structure

```
Attendancesystem/
├── app/                      Android app
│   └── src/main/
│       ├── java/com/example/attendancesystem/
│       │   ├── face/         detection, alignment, embedding, matching, liveness, enrollment
│       │   ├── network/      API client and data classes
│       │   ├── ui/           all screens
│       │   └── util/         settings, sessions, validation, helpers
│       ├── assets/face_recognizer.tflite
│       └── res/              layouts, texts, colours, icons
├── backend/                  FastAPI server
│   ├── app/
│   │   ├── routes/           API endpoints
│   │   ├── services/         attendance rules, processing, reports
│   │   ├── models/ schemas/  database tables and input validation
│   │   └── utils/            security, tokens, clock
│   ├── create_admin.py       creates the first admin
│   ├── run.py
│   ├── start_server.bat      starts the server on Windows
│   └── requirements.txt
└── database/                 MySQL scripts
    ├── setup_database.sql
    ├── update_overtime_setting.sql
    ├── update_missing_checkin.sql
    ├── update_admin_lockout.sql
    └── test_database.sql
```

## Setup

**Requirements:** a Windows computer with MySQL 8.0 and Python 3.11, an Android 8.0+ phone or tablet, both on the same Wi-Fi network.

### 1. Database

Run these scripts in MySQL as root, in this order:

```
database/setup_database.sql
database/update_overtime_setting.sql
database/update_missing_checkin.sql
database/update_admin_lockout.sql
```

Then create a MySQL user for the server (here `attendance_app`) with access to `attendance_db`.

### 2. Server

```powershell
cd backend
python -m venv venv
venv\Scripts\pip install -r requirements.txt
```

Create `backend/.env` (never commit this file):

```
DB_HOST=localhost
DB_PORT=3306
DB_NAME=attendance_db
DB_USER=attendance_app
DB_PASSWORD='your-database-password'
SECRET_KEY=a-random-string-of-at-least-32-characters
SHOW_API_DOCS=0
```

Generate a `SECRET_KEY` with:

```powershell
venv\Scripts\python -c "import secrets; print(secrets.token_hex(32))"
```

Create the first admin, then start the server:

```powershell
venv\Scripts\python create_admin.py
start_server.bat
```

Check `http://localhost:8000/health` shows the database as connected. Allow inbound TCP port 8000 on private networks in Windows Firewall.

### 3. Android app

Open the project in Android Studio and run it on the phone (or build an APK with **Build > Generate APKs**). In the app, tap **Server settings** and enter the computer's address, for example `192.168.1.10:8000`.

### 4. First use

1. **Admin** → log in → **Employees** → add employees and enroll their faces.
2. On the entrance device: **Kiosk** → **Make this device the attendance kiosk** → turn on **Kiosk mode**.
3. Employees look at the kiosk, complete the challenge and tap **Check in** or **Check out**.

## Security

- Passwords and PINs stored only as bcrypt hashes
- JWT tokens with roles (admin, employee, kiosk); each endpoint checks the role
- Admin login and kiosk PIN both lock for 15 minutes after five wrong attempts
- Every manual entry and correction stores the admin's ID and a reason
- The last active admin cannot be deactivated
- API documentation pages can be switched off (`SHOW_API_DOCS=0`)
- Secrets live in `backend/.env`, which is excluded from Git

## Testing

Server features were tested with automated scripts against a test database (attendance rules, corrections, reports, login lockout, permissions). Face recognition on a Samsung Galaxy A15: same person 0.85–0.92, different people 0.08–0.17 (threshold 0.55), about 95 ms per face. The full test-case tables are in the project report.

## Credits

- **Face recognition model:** MobileFaceNet (Qualcomm AI Hub export), licensed under the Apache License 2.0. Based on S. Chen, Y. Liu, X. Gao and Z. Han, *MobileFaceNets: Efficient CNNs for Accurate Real-Time Face Verification on Mobile Devices*, 2018.
- **Face detection:** Google ML Kit.

## Licence

© 2026 [lama123654](https://github.com/lama123654). All rights reserved. This repository is shared for academic assessment.
