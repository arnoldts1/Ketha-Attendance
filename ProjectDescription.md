# Ketha Attendance Official (NFC Scholar Sync)
## Enterprise-Grade RFID & NFC School Attendance Kiosk & Cloud Manifest Platform

---

## 1. Executive Summary & Project Identity

**Ketha Attendance Official** (also known as **NFC Scholar Sync**) is a full-featured, enterprise-grade Android application designed for primary, secondary, and tertiary educational institutions. Engineered in **Kotlin** and **Jetpack Compose (Material Design 3)**, it converts any NFC-enabled Android tablet, handheld POS terminal, or dedicated school entrance kiosk into a high-speed, contactless student attendance management system.

By uniting high-frequency RFID/NFC student identification badges with an **Offline-First Room SQLite Architecture**, a **Dual-Channel Parent Alert Engine (Native POS SIM SMS + SMTP/Apps Script Email)**, built-in **Thermal Receipt Printing**, and a serverless **Google Sheets Real-Time Synchronization Engine**, the system completely replaces paper sign-in sheets, manual roll calls, and expensive proprietary badge readers.

### Project Specifications
- **Application Name**: Ketha Attendance Official
- **Application / Package ID**: `com.bentleyik.ketha.nfc`
- **Internal Namespace**: `com.example`
- **Minimum SDK**: Android 7.0 (API Level 24)
- **Target / Compile SDK**: Android 15 (API Level 36)
- **Architecture**: Modern Android Architecture (MVVM, Clean Repository Pattern, Reactive Flows, StateFlow)
- **Local Persistence**: Room SQLite v1 (`nfc_attendance_db`) with redundant permanent storage backup
- **Cloud Database**: Google Sheets (via Google Apps Script Web App API)
- **Hardware Integrations**: Contactless NFC (ReaderMode & Foreground Dispatch), Hardware Wedge Scanners, POS Thermal Printers (ESC/POS, Sunmi, iPos, Nyx, Bluetooth), POS Internal SIM (SMS Manager)

---

## 2. Quick Start & Deployment Guide (README)

### 2.1. Prerequisites
1. **Android Hardware**:
   - An Android device running Android 7.0 (API 24) or newer.
   - Built-in NFC chip (supporting ISO 14443-A/B, Mifare, or NDEF) **OR** an external USB/Bluetooth 2.4GHz RFID scanner configured in keyboard wedge mode.
   - (Optional for SMS): An internal SIM card with an active SMS text bundle.
   - (Optional for Printing): A built-in thermal printer (Sunmi, iPos, Nyx) or an external 58mm/80mm Bluetooth ESC/POS printer.
2. **Google Account**:
   - Access to Google Drive and Google Sheets for serverless cloud syncing and administrative roster review.

### 2.2. Building the Application
From the project root directory, execute:
```bash
# Build debug APK
gradle :app:assembleDebug

# Build release signed APK
gradle :app:assembleRelease

# Run all local JVM unit & Robolectric tests
gradle :app:testDebugUnitTest
```
The compiled APK will be located at:
- `build-outputs/app-debug.apk` (or `app/build/outputs/apk/debug/app-debug.apk`)
- `build-outputs/app-release.apk` (or `app/build/outputs/apk/release/app-release.apk`)

### 2.3. Google Cloud Backend Setup (5 Minutes)
1. Navigate to [Google Sheets](https://sheets.new) and create a new spreadsheet named `School Attendance Master`.
2. Open **Extensions > Apps Script**.
3. Delete any default code in `Code.gs` and paste the script provided in [Section 7: Google Apps Script Backend Code](#7-google-apps-script-backend-code).
4. Click **Deploy > New deployment**:
   - **Select type**: Web app
   - **Description**: `NFC Attendance Gateway`
   - **Execute as**: `Me`
   - **Who has access**: `Anyone`
5. Click **Deploy**, grant the necessary Google Drive and MailApp permissions, and copy the generated **Web App URL** (ending in `/exec`).

### 2.4. First-Time Setup on the Android Kiosk
1. Install and launch the application on the kiosk device.
2. On first launch, the **Setup Wizard** appears:
   - Paste the **Google Apps Script Web App URL**.
   - Set an administrative **Security PIN** (4 to 6 digits, e.g. `1234`).
   - Confirm setup.
3. Configure school default schedules in **Settings**:
   - Default School Arrival Time (e.g. `08:00`) and Dismissal Time (e.g. `15:00`).
   - Tap Cooldown interval (default `10` minutes).
   - Enable the **Always-Running NFC Service** for continuous background listening.

---

## 3. High-Level Architectural Blueprint

```
┌─────────────────────────────────────────────────────────────────────────────────────────┐
│                                   PRESENTATION LAYER                                    │
│  ┌───────────────────────────────────────────────────────────────────────────────────┐  │
│  │ MainActivity                                                                      │  │
│  │  - Hardware NFC ReaderMode (FLAG_READER_NO_PLATFORM_SOUNDS)                       │  │
│  │  - Hardware Wedge Keyboard Scanner Interception (dispatchKeyEvent)                 │  │
│  │  - POS Broadcast Intent Receiver (com.rfid.read, android.intent.action.RFID_READ) │  │
│  │  - WindowInsets Edge-to-Edge Navigation Scaffold                                  │  │
│  └──────────────────────────────────────┬────────────────────────────────────────────┘  │
│                                         ▼                                               │
│  ┌───────────────────────────────────────────────────────────────────────────────────┐  │
│  │ Jetpack Compose UI (Material Design 3)                                            │  │
│  │  - AttendanceTapScreen       - DailyLogsManifestScreen    - RegisterStudentScreen │  │
│  │  - SettingsScreen            - HolidaysScreen             - SetupWizardScreen     │  │
│  │  - PinLockScreen             - Live Tap Alert Cards       - Unsent SMS Panel      │  │
│  └──────────────────────────────────────┬────────────────────────────────────────────┘  │
└─────────────────────────────────────────┼───────────────────────────────────────────────┘
                                          ▼
┌─────────────────────────────────────────────────────────────────────────────────────────┐
│                                   STATE & VIEWMODEL                                     │
│  ┌───────────────────────────────────────────────────────────────────────────────────┐  │
│  │ MainViewModel                                                                     │  │
│  │  - StateFlows: settings, studentsList, dailyManifest, recentLogs, pendingSmsList  │  │
│  │  - Real-Time Sub-Second Debounced Tap Dispatcher                                  │  │
│  │  - Audio Feedback Coordinator (SoundFeedbackHelper)                               │  │
│  │  - Background Two-Way Sync Loops (5-min Google Sheets, 10-min SMS Retry)          │  │
│  └──────────────────────────────────────┬────────────────────────────────────────────┘  │
└─────────────────────────────────────────┼───────────────────────────────────────────────┘
                                          ▼
┌─────────────────────────────────────────────────────────────────────────────────────────┐
│                                    REPOSITORY LAYER                                     │
│  ┌───────────────────────────────────────────────────────────────────────────────────┐  │
│  │ AttendanceRepository                                                              │  │
│  │  - Single Source of Truth managing Room Database, Hardware Drivers, & Cloud Sync │  │
│  │  - 10-Minute Cooldown & Sub-Second Deduplication Cache                            │  │
│  │  - Weekly Class Timetable & Flexible Weekend Calendar Exemption Engine            │  │
│  │  - Dual-Channel Notification Dispatcher (POS Internal SIM SMS + SMTP/Apps Script) │  │
│  └──────────────────┬───────────────────────────────────────────┬────────────────────┘  │
└─────────────────────┼───────────────────────────────────────────┼───────────────────────┘
                      ▼                                           ▼
┌───────────────────────────────────────────────┐ ┌───────────────────────────────────────┐
│              LOCAL SUBSYSTEMS                 │ │            EXTERNAL CLOUD             │
│  ┌─────────────────────────────────────────┐  │ │  ┌─────────────────────────────────┐  │
│  │ AppDatabase (Room SQLite v1)            │  │ │  │ Google Sheets API Gateway       │  │
│  │  - StudentDao         - AttendanceDao   │  │ │  │  - registerStudent() POST       │  │
│  │  - ClassScheduleDao   - SpecialDayDao   │  │ │  │  - syncAttendanceRecords() POST │  │
│  │  - ClassDayScheduleDao- SettingsDao     │  │ │  │  - syncStudentsFromSheets() GET │  │
│  │  - SmsNotificationDao                   │  │ │  │  - sendParentEmailViaAppsScript │  │
│  └─────────────────────────────────────────┘  │ │  └────────────────┬────────────────┘  │
│  ┌─────────────────────────────────────────┐  │ └───────────────────┼───────────────────┘
│  │ Hardware Drivers & Background Services  │  │                     ▼
│  │  - AttendanceForegroundService (FGS)    │  │ ┌───────────────────────────────────────┐
│  │  - SoundFeedbackHelper (1800Hz / 320Hz) │  │ │ Google Cloud / Google Workspace       │
│  │  - PosSmsHelper (Native SIM SmsManager) │  │ │  - Google Spreadsheet Database        │
│  │  - PosThermalPrinterHelper (ESC/POS)    │  │ │  - Google MailApp (Parent Email)      │
│  │  - StudentBackupStorageHelper (JSON)    │  │ └───────────────────────────────────────┘
│  └─────────────────────────────────────────┘  │
└───────────────────────────────────────────────┘
```

---

## 4. Comprehensive Feature Catalog

### 4.1. Contactless NFC & Multi-Scanner Hardware Engine
- **Hardware ReaderMode**: Operates standard Android NFC in low-latency `ReaderMode` with `FLAG_READER_NO_PLATFORM_SOUNDS` to suppress Android's default click and route all audio through the custom audio synthesizer.
- **Hardware Wedge Support**: Listens to keyboard scanner wedge input (`dispatchKeyEvent`) with automatic 1-second timeout clearing and Enter-key termination, allowing seamless integration with external USB and Bluetooth barcode/RFID scanners.
- **Broadcast Receiver Compatibility**: Pre-configured to receive raw scan intents from major handheld enterprise POS terminals including Sunmi, Zebra DataWedge, Urovo, Newland, Honeywell, ZKC, and Telpo.

### 4.2. Precision Acoustic Feedback Synthesizer (SoundFeedbackHelper)
- **High-Frequency Confirmation Chime (1800 Hz, 400ms)**:
  - Generates a mathematically synthesized 1800 Hz sine wave PCM buffer with 15ms fade-in/fade-out to eliminate DC pops.
  - Plays whenever a card is sensed on the NFC Controller Service and successfully recognized with attendance recorded (`TapResult.Success`).
- **Deep Error Warning Buzz (320 Hz, 400ms)**:
  - Generates a rich, dissonant dual-tone waveform (320 Hz primary combined with 240 Hz sub-harmonic and soft saturation clipping).
  - Plays whenever a card is unknown, unaccepted due to cooldown delay, presented unreadable, or encounters an unsuccessful operation.
- **Media Stream Routing**: Tones are directed through `AudioAttributes.USAGE_MEDIA` and `CONTENT_TYPE_MUSIC` via `AudioTrack.MODE_STATIC` so they remain crisp and audible on POS kiosks even when notification sounds are muted, with automatic `ToneGenerator` fallback.

### 4.3. Continuous Always-Running NFC Controller Service
- Implemented as a typed Android Foreground Service (`AttendanceForegroundService`) with `connectedDevice`, `specialUse`, and `dataSync` attributes.
- Listens for physical RFID card taps and hardware broadcasts 24/7, even when the device screen is locked or the main app activity is minimized.
- Plays acoustic tones (1800 Hz success / 320 Hz error) directly from the service process and broadcasts `ACTION_CARD_PROCESSED` events to keep the UI in sync.

### 4.4. Dual Tap Lifecycle & Lateness Calculation
- **Automatic Arrival / Departure Inference**:
  - **First Tap (Tap-In)**: Automatically logged when no record exists for the student on the active date.
  - **Second Tap (Tap-Out)**: Automatically logged on subsequent tap, computing total duration (e.g. `6h 45m`) and tagging early departures.
- **Granular Bell Schedules**: Each class can have custom start/end times and grace periods (default 15 minutes).
  - Arrival before `StartTime + GracePeriod` -> Logged as **On-Time**.
  - Arrival after `StartTime + GracePeriod` -> Logged as **Late (Xm)** with exact minutes calculated.
- **10-Minute Anti-Tamper Cooldown**: Configurable cooldown window prevents students from double-tapping badges or playing with the reader. Sub-second deduplication cache prevents rapid multi-broadcast POS scanner intents from triggering false cooldown warnings.

### 4.5. Weekly Class Timetable & Flexible Weekend Engine
- **7-Day Class Schedule Grid**: Supports distinct arrival times, dismissal times, and grace periods for each day of the week (Monday through Sunday).
- **Custom Study vs. Non-Study Days**: Administrators can designate specific days of the week as non-study days per class (e.g. Friday off, Sunday school, Wednesday half-day). Non-study days are automatically guarded as weekend days, preventing false absent notices.

### 4.6. Dual-Channel Parent Notifications (Native POS SIM SMS + Email)
- **POS Internal SIM SMS**:
  - Automatically dispatches SMS alerts to parent phone numbers using Android's native `SmsManager` without requiring internet connectivity.
  - Generates distinct, personalized message templates for late arrivals and unexcused absences.
- **Automatic Class-End Absentee Recording & Alerts**:
  - For each study day, the app continuously monitors scheduled bell times for every class.
  - As soon as a class session reaches its scheduled end time (`currentTime >= endTime`), the app automatically identifies absent students (enrolled students who did not tap their card today), records their absence, and dispatches SMS notifications to their parents via the internal POS SIM card.
  - Operates autonomously 24/7 in the background via `AttendanceForegroundService` and `MainViewModel` periodic tickers.
  - Fully respects custom class study vs. non-study days and school holiday schedules to prevent false alerts.
  - Includes robust deduplication (`smsNotificationDao`) ensuring each absent student's parents are only notified once per calendar date.
- **Instant Late Arrival Alerts**:
  - Automatically dispatches late SMS alerts to parents immediately upon tap-in when a student arrives after their scheduled start time plus grace period.
- **Unsent SMS Queue & Bundle Management**:
  - If the SIM card bundle runs out or cell signal drops, unsent messages enter a `PENDING_RETRY` queue.
  - Automatic 10-minute retry worker (`SmsRetryReceiver`) re-attempts transmission.
  - In Settings:
    - **"See Unsent / Hide Unsent"**: Inspect pending messages with student name, class, recipient phone, attempts, timestamp, and error reasons.
    - **Individual "Ignore & Unsend"**: Permanently deletes a specific pending message so it will not be retried or sent.
    - **"Ignore All Unsent"**: Bulk-clears the entire retry queue with a single tap.
    - Status bar alert automatically clears once pending messages are cleared or delivered.
- **Dual Email Engine**:
  - Sends emails via direct SMTP (custom host, port, username, password, SSL/TLS).
  - Automatic fallback to Google Apps Script `MailApp` if SMTP credentials are not configured or SMTP fails.
  - Holiday/weekend exemption engine automatically suppresses absence notices on designated non-school days.

### 4.7. Dynamic Daily Manifest & Reporting Dashboard
- **Live Attendance Dashboard**: Real-time counter cards showing Total Enrolled, Attended Today, Late Arrivals, and Absent Students.
- **Interactive Drill-Downs**: Expandable lists with student contact details and one-tap "Notify Parents" absentee dispatch.
- **Automatic Separate Daily File Storage**: Automatically formats and saves daily attendance manifests and student reports as structured text files in permanent device storage.

### 4.8. POS Built-in & Bluetooth Thermal Receipt Printing
- Supports 48mm, 58mm, and 80mm thermal printers with selectable density (up to 140% super-dark mode).
- Built-in AIDL service drivers for:
  - **Sunmi POS** (`woyou.aidlservice.jiuiv5.IWoyouService`)
  - **iPosPrinter** (`com.iposprinter.iposprinterservice.IPosPrinterService`)
  - **Nyx / Q1 POS** (`net.nyx.printerservice.print.IPrinterService`)
- Standard Bluetooth SPP wireless printing for external thermal printers with paired device picker.
- Prints daily summary manifest receipts (with header, statistics, and student attendance logs) and individual student transcript receipts.

### 4.9. Student Roster Management & Annual Grade Promotion
- Fast enrollment form with instant RFID auto-fill from card tap.
- Edit student name, class, parent phone, and parent email with immediate two-way synchronization.
- **Single Student Promotion**: Advance student to target class while preserving their existing physical RFID card UID.
- **Class-Wide Bulk Promotion**: Promote an entire grade cohort (e.g. `Grade 9-A` -> `Grade 10-A`) in a single click without re-issuing cards.
- **Bulk CSV / TSV Import**: Import student rosters with name, class, phone, email, and pre-assigned RFID tags.

### 4.10. Kiosk Security & Administrative PIN Lock
- Protects administrative screens (Settings, Registration, Class Timetables, Manual Sync) behind a 4-to-6 digit PIN.
- Modal `PinLockScreen` secures public-facing kiosks in school hallways.

---

## 5. Database Schema & Data Models

The local database is managed by Room (`nfc_attendance_db`, version 1).

### 5.1. Entity Tables

#### `students`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `rfid` | TEXT | PRIMARY KEY | Unique card UID (e.g. `04:A2:3B:1C:89`) |
| `name` | TEXT | NOT NULL | Student full legal name |
| `studentClass` | TEXT | NOT NULL | Assigned class / grade (e.g. `Grade 10-A`) |
| `parentEmail` | TEXT | NOT NULL | Parent / guardian email address |
| `parentPhone` | TEXT | NOT NULL | Parent / guardian mobile phone number |
| `registeredAt` | INTEGER | NOT NULL | Registration timestamp (Unix ms) |
| `isSyncedToSheets` | INTEGER | NOT NULL | 1 if synced to Google Sheets, 0 if pending |

#### `attendance_logs`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | INTEGER | PRIMARY KEY AUTOINCREMENT | Unique log ID |
| `date` | TEXT | NOT NULL | Date string (`YYYY-MM-DD`) |
| `rfid` | TEXT | NOT NULL | Scanned student card UID |
| `studentName` | TEXT | NOT NULL | Student name at time of tap |
| `studentClass` | TEXT | NOT NULL | Student class at time of tap |
| `parentEmail` | TEXT | NOT NULL | Parent email address |
| `tapInTime` | TEXT | NOT NULL | First tap time string (`HH:mm:ss`) |
| `tapOutTime` | TEXT | NULLABLE | Departure tap time string (`HH:mm:ss`) |
| `duration` | TEXT | NULLABLE | Total campus duration (`Xh Ym`) |
| `comment` | TEXT | NOT NULL | Status: `On-Time`, `Late (Xm)`, `Early Departure` |
| `timestamp` | INTEGER | NOT NULL | Epoch timestamp of latest tap event |
| `isSyncedToSheets` | INTEGER | NOT NULL | Cloud synchronization status |
| `lateEmailSent` | INTEGER | NOT NULL | 1 if late notification was dispatched |

#### `class_schedules`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `className` | TEXT | PRIMARY KEY | Class name identifier |
| `startTime` | TEXT | NOT NULL | Bell start time (`HH:mm`) |
| `endTime` | TEXT | NOT NULL | Dismissal time (`HH:mm`) |
| `gracePeriodMinutes` | INTEGER | NOT NULL | Grace tolerance minutes (default 15) |

#### `class_day_schedules`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | INTEGER | PRIMARY KEY AUTOINCREMENT | Unique schedule ID |
| `className` | TEXT | NOT NULL | Class name identifier |
| `dayOfWeek` | INTEGER | NOT NULL | `Calendar.DAY_OF_WEEK` (1 = Sunday..7 = Saturday) |
| `dayName` | TEXT | NOT NULL | Day name (`Monday`, `Tuesday`, etc.) |
| `isStudyDay` | INTEGER | NOT NULL | 1 if active study day, 0 if weekend/holiday |
| `startTime` | TEXT | NOT NULL | Daily bell start time (`HH:mm`) |
| `endTime` | TEXT | NOT NULL | Daily bell dismissal time (`HH:mm`) |
| `gracePeriodMinutes` | INTEGER | NOT NULL | Daily grace tolerance minutes |

#### `special_days`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `date` | TEXT | PRIMARY KEY | Holiday date string (`YYYY-MM-DD`) |
| `title` | TEXT | NOT NULL | Holiday title (e.g. `National Holiday`) |
| `type` | TEXT | NOT NULL | `HOLIDAY`, `VACATION`, `INSERVICE` |

#### `sms_notifications`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | INTEGER | PRIMARY KEY AUTOINCREMENT | Unique notification ID |
| `date` | TEXT | NOT NULL | Log date (`YYYY-MM-DD`) |
| `rfid` | TEXT | NOT NULL | Student RFID card UID |
| `studentName` | TEXT | NOT NULL | Student name |
| `studentClass` | TEXT | NOT NULL | Student class |
| `parentPhone` | TEXT | NOT NULL | Recipient phone number |
| `eventType` | TEXT | NOT NULL | `LATE`, `ABSENT`, `GENERAL` |
| `messageBody` | TEXT | NOT NULL | Full SMS message content |
| `status` | TEXT | NOT NULL | `SENT`, `PENDING_RETRY`, `FAILED` |
| `attempts` | INTEGER | NOT NULL | Number of delivery attempts |
| `lastAttemptTime` | INTEGER | NOT NULL | Timestamp of last attempt |
| `errorMessage` | TEXT | NULLABLE | Failure reason (e.g. SIM bundle empty) |

#### `app_settings`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | INTEGER | PRIMARY KEY (Always 1) | Single row configuration entity |
| `webAppUrl` | TEXT | NOT NULL | Google Apps Script `/exec` URL |
| `appPin` | TEXT | NOT NULL | Administrative security PIN |
| `tapCooldownMinutes` | INTEGER | NOT NULL | Anti-tamper cooldown minutes (default 10) |
| `backgroundServiceEnabled`| INTEGER | NOT NULL | Always-running background service flag |
| `smtpHost` | TEXT | NOT NULL | SMTP server hostname |
| `smtpPort` | INTEGER | NOT NULL | SMTP port (e.g. 587, 465) |
| `smtpEmail` | TEXT | NOT NULL | SMTP authentication email |
| `smtpPassword` | TEXT | NOT NULL | SMTP authentication password / app token |
| `defaultStartTime` | TEXT | NOT NULL | Fallback school start time (`08:00`) |
| `defaultEndTime` | TEXT | NOT NULL | Fallback school end time (`15:00`) |
| `defaultExportMethod`| TEXT | NOT NULL | `THERMAL_PRINTER` or `DEVICE_STORAGE` |
| `autoPrintOnManifest` | INTEGER | NOT NULL | Auto-print manifest upon opening |
| `schoolName` | TEXT | NOT NULL | School display name for headers & receipts |
| `posPaperWidthMm` | INTEGER | NOT NULL | Receipt paper width (48, 58, 80) |
| `isSetupCompleted` | INTEGER | NOT NULL | 1 if Initial Setup Wizard was completed |

---

## 6. End-to-End Card Tap Lifecycle Sequence

```
Student               NFC / Kiosk Hardware   AttendanceFgService    MainViewModel       AttendanceRepo       Room Database       POS Internal SIM     Parent Mobile
   │                         │                     │                     │                   │                    │                  │                  │
   │───[Tap RFID Card]──────>│                     │                     │                   │                    │                  │                  │
   │                         │───Raw Intent───────>│                     │                   │                    │                  │                  │
   │                         │                     │──processCardTap()──>│                   │                    │                  │                  │
   │                         │                     │                     │──processCardTap()─>                    │                  │                  │
   │                         │                     │                     │                   │──[Deduplication]──>│                  │                  │
   │                         │                     │                     │                   │  (Check <1.5s)     │                  │                  │
   │                         │                     │                     │                   │                    │                  │                  │
   │                         │                     │                     │                   │──getStudent()─────>│                  │                  │
   │                         │                     │                     │                   │<─(StudentEntity)───│                  │                  │
   │                         │                     │                     │                   │                                       │                  │
   │                         │                     │                     │                   │──checkCooldown()──>│                  │                  │
   │                         │                     │                     │                   │<─(Last tap >10m)───│                  │                  │
   │                         │                     │                     │                   │                                       │                  │
   │                         │                     │                     │                   │──getTodayRecord()─>│                  │                  │
   │                         │                     │                     │                   │<─(null = Tap-In)───│                  │                  │
   │                         │                     │                     │                   │                                       │                  │
   │                         │                     │                     │                   │──evaluateLateness()│                  │                  │
   │                         │                     │                     │                   │  (Time > Start+15m)│                  │                  │
   │                         │                     │                     │                   │                                       │                  │
   │                         │                     │                     │                   │──insertAttendance─>│                  │                  │
   │                         │                     │                     │                   │                                       │                  │
   │                         │                     │                     │                   │──dispatchDual()──────────────────────>│                  │
   │                         │                     │                     │                   │                                       │──sendSms()──────>│
   │                         │                     │                     │                   │<─[SmsSendResult.Success]──────────────│                  │
   │                         │                     │                     │                   │                                                          │
   │                         │                     │<─TapResult.Success──│<─TapResult.Success│                                                          │
   │                         │                     │  (Tone: 1800Hz)     │  (Tone: 1800Hz)   │                                                          │
   │<──[Acoustic Chime 400ms]┼─────────────────────│                     │                   │                                                          │
   │<──[Display Tap Feedback]│<──────────────────────────────────────────│                   │                                                          │
```

---

## 7. Google Apps Script Backend Code

Copy and paste the entire script below into **Extensions > Apps Script** in your Google Spreadsheet:

```javascript
// ==============================================================================
// KETHA ATTENDANCE OFFICIAL (NFC SCHOLAR SYNC) - GOOGLE APPS SCRIPT BACKEND
// Deploy as Web App: Execute as Me, Who has access: Anyone
// ==============================================================================

function doGet(e) {
  var action = e.parameter.action;
  if (action === "fetchStudents") {
    return handleFetchStudents();
  } else if (action === "fetchDailyAttendance") {
    return handleFetchDailyAttendance(e.parameter.date);
  }
  return ContentService.createTextOutput(JSON.stringify({
    status: "ok",
    system: "Ketha Attendance Official API Active",
    timestamp: new Date().toISOString()
  })).setMimeType(ContentService.MimeType.JSON);
}

function doPost(e) {
  var lock = LockService.getScriptLock();
  lock.tryLock(10000); // 10-second timeout lock for concurrent taps
  
  try {
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    var data = JSON.parse(e.postData.contents);
    var action = data.action;

    if (action === "registerStudent") {
      return handleRegisterStudent(ss, data);
    } else if (action === "syncStudentsBatch") {
      return handleSyncStudentsBatch(ss, data);
    } else if (action === "syncAttendance") {
      return handleSyncAttendance(ss, data);
    } else if (action === "sendEmail") {
      return handleSendEmail(data);
    } else {
      return responseJSON({ status: "error", message: "Unknown action: " + action });
    }
  } catch (err) {
    return responseJSON({ status: "error", message: err.toString() });
  } finally {
    lock.releaseLock();
  }
}

function handleRegisterStudent(ss, data) {
  var rfid = String(data.rfid || "").trim().toUpperCase();
  var name = String(data.name || "").trim();
  var studentClass = String(data.studentClass || "").trim();
  var parentEmail = String(data.parentEmail || "").trim();
  var parentPhone = String(data.parentPhone || "").trim();

  // 1. Ensure "Students" master tab exists
  var masterSheet = ss.getSheetByName("Students");
  if (!masterSheet) {
    masterSheet = ss.insertSheet("Students", 0);
    masterSheet.appendRow(["RFID", "Name", "Class", "Parent Email", "Parent Phone"]);
    masterSheet.getRange(1, 1, 1, 5).setFontWeight("bold").setBackground("#D0E1FD");
  }

  // Update existing or append new student
  var masterData = masterSheet.getDataRange().getValues();
  var foundIndex = -1;
  for (var i = 1; i < masterData.length; i++) {
    if (String(masterData[i][0]).toUpperCase() === rfid) {
      foundIndex = i + 1;
      break;
    }
  }

  if (foundIndex > 0) {
    masterSheet.getRange(foundIndex, 2).setValue(name);
    masterSheet.getRange(foundIndex, 3).setValue(studentClass);
    masterSheet.getRange(foundIndex, 4).setValue(parentEmail);
    masterSheet.getRange(foundIndex, 5).setValue(parentPhone);
  } else {
    masterSheet.appendRow([rfid, name, studentClass, parentEmail, parentPhone]);
  }

  // 2. Ensure Class-specific tab exists
  if (studentClass) {
    var classSheet = ss.getSheetByName(studentClass);
    if (!classSheet) {
      classSheet = ss.insertSheet(studentClass);
      classSheet.appendRow(["RFID", "Name", "Parent Email", "Parent Phone"]);
      classSheet.getRange(1, 1, 1, 4).setFontWeight("bold").setBackground("#E2F0D9");
    }
    var classData = classSheet.getDataRange().getValues();
    var classFound = false;
    for (var j = 1; j < classData.length; j++) {
      if (String(classData[j][0]).toUpperCase() === rfid) {
        classFound = true;
        classSheet.getRange(j + 1, 2).setValue(name);
        classSheet.getRange(j + 1, 3).setValue(parentEmail);
        classSheet.getRange(j + 1, 4).setValue(parentPhone);
        break;
      }
    }
    if (!classFound) {
      classSheet.appendRow([rfid, name, parentEmail, parentPhone]);
    }
  }

  return responseJSON({ status: "success", message: "Student registered successfully" });
}

function handleSyncStudentsBatch(ss, data) {
  var students = data.students || [];
  for (var i = 0; i < students.length; i++) {
    handleRegisterStudent(ss, students[i]);
  }
  return responseJSON({ status: "success", message: "Batch synced " + students.length + " students" });
}

function handleSyncAttendance(ss, data) {
  var records = data.records || [data];
  
  for (var r = 0; r < records.length; r++) {
    var item = records[r];
    var dateStr = String(item.date || "").trim();
    var rfid = String(item.rfid || "").trim().toUpperCase();
    var name = String(item.studentName || "").trim();
    var studentClass = String(item.studentClass || "").trim();
    var tapIn = item.tapInTime || "";
    var tapOut = item.tapOutTime || "";
    var duration = item.duration || "";
    var comment = item.comment || "";

    // Create or retrieve daily attendance tab
    var daySheet = ss.getSheetByName(dateStr);
    if (!daySheet) {
      daySheet = ss.insertSheet(dateStr, 0);
      daySheet.appendRow(["RFID", "Name", "Class", "Tap-In", "Tap-Out", "Duration", "Comment"]);
      daySheet.getRange(1, 1, 1, 7).setFontWeight("bold").setBackground("#FFF2CC");
    }

    var dayData = daySheet.getDataRange().getValues();
    var rowIndex = -1;
    for (var i = 1; i < dayData.length; i++) {
      if ((rfid && String(dayData[i][0]).toUpperCase() === rfid) ||
          (dayData[i][1] === name && dayData[i][2] === studentClass)) {
        rowIndex = i + 1;
        break;
      }
    }

    if (rowIndex > 0) {
      if (tapIn) daySheet.getRange(rowIndex, 4).setValue(tapIn);
      if (tapOut) daySheet.getRange(rowIndex, 5).setValue(tapOut);
      if (duration) daySheet.getRange(rowIndex, 6).setValue(duration);
      if (comment) daySheet.getRange(rowIndex, 7).setValue(comment);
    } else {
      daySheet.appendRow([rfid, name, studentClass, tapIn, tapOut, duration, comment]);
    }
  }

  return responseJSON({ status: "success", message: "Attendance synced successfully" });
}

function handleFetchStudents() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var masterSheet = ss.getSheetByName("Students");
  if (!masterSheet) {
    return responseJSON({ status: "success", students: [] });
  }
  var data = masterSheet.getDataRange().getValues();
  var students = [];
  for (var i = 1; i < data.length; i++) {
    var rfid = String(data[i][0] || "").trim().toUpperCase();
    if (rfid) {
      students.push({
        rfid: rfid,
        name: String(data[i][1] || "").trim(),
        studentClass: String(data[i][2] || "").trim(),
        parentEmail: String(data[i][3] || "").trim(),
        parentPhone: String(data[i][4] || "").trim()
      });
    }
  }
  return responseJSON({ status: "success", students: students });
}

function handleFetchDailyAttendance(dateStr) {
  if (!dateStr) return responseJSON({ status: "error", message: "Missing date parameter" });
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  var daySheet = ss.getSheetByName(dateStr);
  if (!daySheet) {
    return responseJSON({ status: "success", records: [] });
  }
  var data = daySheet.getDataRange().getValues();
  var records = [];
  for (var i = 1; i < data.length; i++) {
    records.push({
      date: dateStr,
      rfid: String(data[i][0] || "").trim().toUpperCase(),
      studentName: String(data[i][1] || "").trim(),
      studentClass: String(data[i][2] || "").trim(),
      tapInTime: String(data[i][3] || "").trim(),
      tapOutTime: String(data[i][4] || "").trim(),
      duration: String(data[i][5] || "").trim(),
      comment: String(data[i][6] || "").trim()
    });
  }
  return responseJSON({ status: "success", records: records });
}

function handleSendEmail(data) {
  if (data.recipient && data.subject && data.body) {
    MailApp.sendEmail(data.recipient, data.subject, data.body);
    return responseJSON({ status: "success", message: "Email dispatched via Google Mail" });
  }
  return responseJSON({ status: "error", message: "Missing recipient, subject, or body" });
}

function responseJSON(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
```

---

## 8. Screen-by-Screen User Interface Guide

### 8.1. Attendance Screen (`AttendanceTapScreen.kt`)
- **System Status Bar**: Real-time status pills for Google Sheets connection, offline storage mode, unsynced queue counter, and NFC background service status.
- **Ready to Scan Central Card**: Large visual target with NFC pulse icon. Displays current cooldown timer (default `10:00m`) and `AUDIO TONES: 400ms` badge. Tap the icon to trigger quick test simulations.
- **Dynamic Result Alert Banner**: Slides into view immediately upon card tap:
  - **Success (Green)**: Student name, class, arrival/departure time, lateness minutes, and campus duration.
  - **Cooldown Warning (Amber)**: Shows exact minutes remaining before the student can tap again.
  - **Unknown Card (Red)**: Alerts that an unregistered card was scanned and auto-fills its UID into the registration form.
- **Quick Tap Student Simulator**: Rapid-tap drawer to simulate check-in/out for any registered student.

### 8.2. Register Screen (`RegisterStudentScreen.kt`)
- **NFC Hardware Auto-Fill Banner**: Shows the last scanned card UID with a 1-tap "Use Tag" action.
- **Enrollment Form**: Fields for Student Legal Name, Class, RFID Tag ID, Parent Phone Number, and Parent Email.
- **Active Roster Explorer**: Searchable and filterable table of all enrolled students with edit and delete dialogs.
- **Annual Class Promotion**:
  - **Promote Class**: Move all students in `Grade 9` to `Grade 10` in a single click, keeping all physical RFID badges active.
  - **Import & Promote**: Bulk import CSV/TSV rosters with automatic UID assignment.

### 8.3. Daily Logs & Manifest (`DailyLogsManifestScreen.kt`)
- **Daily Statistics Cards**: Total Enrolled, Attended, Late, and Absent counters.
- **Date Selector**: Browse attendance history for any recorded date with automated per-day file storage.
- **Late Arrivals Accordion**: View late arrival times, calculate late minutes, and inspect notification status.
- **Absentee Management**: List of absent students with direct "Notify Parents" button to trigger dual SMS + Email alerts.
- **POS Printing Actions**: Print 48mm / 58mm / 80mm thermal receipts directly to built-in or Bluetooth printers.
- **View Stored Log**: Preview the auto-saved `.txt` manifest file stored on device storage.

### 8.4. Holiday & Special Days (`HolidaysScreen.kt`)
- **Special Day Manager**: Add school holidays, winter/spring breaks, and teacher in-service days.
- **Weekend Recognition**: Automatically suppresses absence alerts on Saturdays, Sundays, and class-specific non-study days.

### 8.5. Settings (`SettingsScreen.kt`)
- **Google Sheets Integration**: Set Web App URL, test connection diagnostic health, and trigger manual two-way sync.
- **Administrative PIN**: Configure or change the kiosk lock PIN (4 to 6 digits).
- **Attendance Timings**: Set default school start/end times and anti-tamper tap cooldown minutes.
- **Weekly Class Timetables**: Expandable panel to configure start/end times, grace periods, and study vs. non-study days for each class.
- **POS Internal SIM & SMS Notifications**:
  - Test SMS transmission via native SIM.
  - **"See Unsent / Hide Unsent"**: Inspect pending messages.
  - **"Ignore" Button**: Discard and unsend individual pending messages.
  - **"Ignore All Unsent"**: Discard all pending retry messages.
- **SMTP Dual Email**: Configure direct SMTP host, port, username, and password with live test email sender.
- **Thermal Printer Configuration**: Select between built-in POS drivers (Sunmi, iPos, Nyx) or Bluetooth SPP, adjust paper width, and configure print density (up to 140%).
- **Audio Diagnostics**: Quick test buttons for both the 400ms high-frequency confirmation chime (1800 Hz) and the 400ms deep error buzz (320 Hz).

---

## 9. Hardware & POS Printing Integration Reference

The app includes native AIDL service interfaces and standard ESC/POS raster generation for direct communication with commercial Android POS terminals:

| Manufacturer / Architecture | Interface / Driver | Protocol / Method |
| :--- | :--- | :--- |
| **Sunmi POS (V2, T2, V2 Pro)** | `IWoyouService.aidl` | Native Sunmi AIDL IPC Service |
| **iPosPrinter (Z90, Q3, etc.)** | `IPosPrinterService.aidl` | Native iPosPrinter AIDL IPC Service |
| **Nyx / Q1 / Q2 Terminals** | `IPrinterService.aidl` | Native Nyx Printer AIDL IPC Service |
| **Bluetooth Thermal Printers** | Android Bluetooth SPP (`UUID 00001101-0000-1000-8000-00805F9B34FB`) | Raw ESC/POS bytecode streaming |
| **Barcode & RFID Wedges** | `KeyEvent` Hardware Interception | Direct key buffer capture (`dispatchKeyEvent`) |
| **Native POS Cellular SIM** | Android `SmsManager` | Direct hardware SIM cellular SMS dispatch |

---

## 10. Operations & Troubleshooting Runbook

### Issue 1: "Card Tapped but error tone plays (320 Hz deep buzz)"
- **Cause A**: The scanned card UID is not registered in the database.
  - **Fix**: Open the **Register** tab; the unknown UID is already auto-filled. Enter the student's name, class, and parent contact details, then tap **Register**.
- **Cause B**: The card was tapped again within the 10-minute cooldown window.
  - **Fix**: The amber banner displays the countdown remaining. Wait for the cooldown to expire or adjust the cooldown interval in **Settings**.
- **Cause C**: Card was tapped on an unreadable angle.
  - **Fix**: Hold the card steady against the device's NFC sweet spot for at least 250ms.

### Issue 2: "SMS messages showing as Unsent / Pending Retry"
- **Cause**: The device internal SIM card has no credit/bundle, airplane mode is active, or cell carrier service is unavailable.
  - **Fix 1**: Recharge the SIM text bundle. The automatic retry worker will retry transmission every 10 minutes, or you can tap **Retry All** in Settings.
  - **Fix 2**: If the messages are obsolete, tap **See Unsent** in Settings and tap **Ignore** or **Ignore All Unsent** to permanently discard them.

### Issue 3: "Google Sheets not syncing"
- **Cause**: The Web App URL is invalid or Google Apps Script deployment permissions are restricted.
  - **Fix**: Navigate to **Settings > Google Sheets Apps Script Integration** and tap **Test Connection**. Ensure the Apps Script deployment has **Execute as: Me** and **Who has access: Anyone**.

### Issue 4: "Thermal printer not printing or printing faint text"
- **Cause**: Printer density set too low or incorrect printer driver selected.
  - **Fix**: In **Settings > POS Built-in Thermal Printer**, select the correct manufacturer driver (Sunmi, iPos, Nyx, or Bluetooth) and increase print density up to `140%` for crisp, dark receipts.

---

## 11. Verification & Testing

The project includes an extensive test suite verifying:
- **Audio Feedback**: Verifies 400ms tone durations (`SoundFeedbackHelper.TONE_DURATION_MS == 400`), PCM wave generation, and tone invocation without exceptions.
- **Card Tap Lifecycle**: Verifies `TapResult.Success` on valid taps, `TapResult.UnknownCard` on unregistered cards, and `TapResult.CardCooldown` on re-taps.
- **Deduplication Engine**: Verifies sub-second debounce protection prevents false cooldown errors.
- **SMS Queue Management**: Verifies individual deletion and bulk-clearing of pending retry notifications.
- **Timetable & Calendar Guard**: Verifies non-study days and weekend guards properly suppress lateness/absence notices.

Run tests using:
```bash
gradle :app:testDebugUnitTest
```
All unit and Robolectric tests execute locally on the JVM without requiring a physical device or emulator.
