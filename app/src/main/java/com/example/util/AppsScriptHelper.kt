package com.example.util

object AppsScriptHelper {

    val SETUP_INSTRUCTIONS = """
        How to Set Up Google Sheets & Apps Script:
        
        1. Open your Google Sheet (e.g. "NFC School Attendance Master").
        2. In the top menu, click Extensions > Apps Script.
        3. Delete any code in Code.gs and PASTE the script code below.
        4. Click the Save icon (Floppy disk).
        5. Click Deploy > New deployment (or Manage deployments > Edit > New version).
        6. In the modal:
           - Select type: "Web app" (click gear icon next to 'Select type')
           - Execute as: "Me (your email)"
           - Who has access: "Anyone"  <-- CRITICAL! Must NOT be "Only myself"
        7. Click "Deploy".
        8. When prompted, click "Authorize access", choose your Google account, click "Advanced", and then "Go to (unsafe)" to grant permission.
        9. Copy the "Web app URL" (starts with https://script.google.com/macros/s/.../exec).
        10. Paste this Web App URL in this app's Settings and tap "Test Connection"!
    """.trimIndent()

    val GOOGLE_APPS_SCRIPT_CODE = """
        // ==============================================================================
        // NFC SCHOOL ATTENDANCE SYSTEM - GOOGLE APPS SCRIPT WEB APP (v3.0 Dual & Live)
        // Paste this entire code into Extensions > Apps Script in your Google Sheet
        // ==============================================================================

        function doGet(e) {
          var action = (e && e.parameter) ? e.parameter.action : "";
          var date = (e && e.parameter) ? e.parameter.date : "";
          var ss = SpreadsheetApp.getActiveSpreadsheet();

          if (action === "getStudents") {
            return handleGetStudents(ss);
          } else if (action === "getAttendance") {
            return handleGetAttendance(ss, date);
          } else if (action === "ping") {
            return responseJSON({ status: "ok", message: "NFC Attendance API is ready and reachable" });
          }

          return ContentService.createTextOutput(JSON.stringify({
            status: "ok",
            system: "NFC School Attendance API Active",
            timestamp: new Date().toISOString()
          })).setMimeType(ContentService.MimeType.JSON);
        }

        function doPost(e) {
          var lock = LockService.getScriptLock();
          lock.tryLock(10000);
          
          try {
            var ss = SpreadsheetApp.getActiveSpreadsheet();
            var contents = e.postData ? e.postData.contents : "{}";
            var data = {};
            try {
              data = JSON.parse(contents);
            } catch (errParse) {
              data = {};
            }

            var action = data.action;

            if (action === "ping") {
              return responseJSON({ status: "ok", message: "NFC Attendance API is ready and reachable" });
            } else if (action === "getStudents") {
              return handleGetStudents(ss);
            } else if (action === "getAttendance") {
              return handleGetAttendance(ss, data.date || "");
            } else if (action === "registerStudent") {
              return handleRegisterStudent(ss, data);
            } else if (action === "syncStudents") {
              return handleSyncStudents(ss, data);
            } else if (action === "syncAttendance") {
              return handleSyncAttendance(ss, data);
            } else if (action === "sendEmail") {
              return handleSendEmail(data);
            } else {
              return responseJSON({ status: "ok", message: "POST received", action: action || "none" });
            }
          } catch (err) {
            return responseJSON({ status: "error", message: err.toString() });
          } finally {
            lock.releaseLock();
          }
        }

        function handleGetStudents(ss) {
          var masterSheet = ss.getSheetByName("Students") || ss.getSheetByName("students") || ss.getSheetByName("Registered Students") || ss.getSheetByName("Students List") || ss.getSheetByName("Sheet1") || (ss.getSheets().length > 0 ? ss.getSheets()[0] : null);
          if (!masterSheet) {
            return responseJSON({ status: "success", students: [], count: 0 });
          }
          var data = masterSheet.getDataRange().getValues();
          var students = [];
          for (var i = 1; i < data.length; i++) {
            var row = data[i];
            var rfid = String(row[0] || "").trim().toUpperCase();
            var name = String(row[1] || "").trim();
            var studentClass = String(row[2] || "").trim();
            var parentEmail = String(row[3] || "").trim();
            var parentPhone = String(row[4] || "").trim();
            if (rfid || name) {
              students.push({
                rfid: rfid,
                name: name,
                studentClass: studentClass,
                parentEmail: parentEmail,
                parentPhone: parentPhone
              });
            }
          }
          return responseJSON({ status: "success", students: students, count: students.length });
        }

        function handleGetAttendance(ss, targetDate) {
          var dateStr = targetDate ? String(targetDate).trim() : Utilities.formatDate(new Date(), Session.getScriptTimeZone() || "GMT", "yyyy-MM-dd");
          var daySheet = ss.getSheetByName(dateStr);
          if (!daySheet) {
            return responseJSON({ status: "success", date: dateStr, records: [], count: 0 });
          }
          var values = daySheet.getDataRange().getValues();
          var records = [];
          for (var i = 1; i < values.length; i++) {
            var r = values[i];
            var name = String(r[0] || "").trim();
            var studentClass = String(r[1] || "").trim();
            var tapIn = String(r[2] || "").trim();
            var tapOut = String(r[3] || "").trim();
            var duration = String(r[4] || "").trim();
            var comment = String(r[5] || "").trim();
            var rfid = String(r[6] || "").trim().toUpperCase();
            if (name) {
              records.push({
                date: dateStr,
                studentName: name,
                studentClass: studentClass,
                tapInTime: tapIn,
                tapOutTime: tapOut,
                duration: duration,
                comment: comment,
                rfid: rfid
              });
            }
          }
          return responseJSON({ status: "success", date: dateStr, records: records, count: records.length });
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
            masterSheet = ss.insertSheet("Students");
            masterSheet.appendRow(["RFID", "Name", "Class", "Parent Email", "Parent Phone"]);
            masterSheet.getRange(1, 1, 1, 5).setFontWeight("bold").setBackground("#D0E1FD");
          } else {
            var headerVal = masterSheet.getRange(1, 5).getValue();
            if (!headerVal) {
              masterSheet.getRange(1, 5).setValue("Parent Phone").setFontWeight("bold").setBackground("#D0E1FD");
            }
          }

          // Check if student already registered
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

          // 2. Ensure Class tab exists
          if (studentClass) {
            var classSheet = ss.getSheetByName(studentClass);
            if (!classSheet) {
              classSheet = ss.insertSheet(studentClass);
              classSheet.appendRow(["RFID", "Name", "Parent Email", "Parent Phone"]);
              classSheet.getRange(1, 1, 1, 4).setFontWeight("bold").setBackground("#E2F0D9");
            } else {
              var classHeaderVal = classSheet.getRange(1, 4).getValue();
              if (!classHeaderVal) {
                classSheet.getRange(1, 4).setValue("Parent Phone").setFontWeight("bold").setBackground("#E2F0D9");
              }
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

        function handleSyncStudents(ss, data) {
          var students = data.students || [data];
          for (var s = 0; s < students.length; s++) {
            handleRegisterStudent(ss, students[s]);
          }
          return responseJSON({ status: "success", message: "All students synced successfully", count: students.length });
        }

        function handleSyncAttendance(ss, data) {
          var records = data.records || [data];
          
          for (var r = 0; r < records.length; r++) {
            var item = records[r];
            var dateStr = item.date; // e.g. "2026-09-07"
            var name = item.studentName;
            var studentClass = item.studentClass;
            var tapIn = item.tapInTime || "";
            var tapOut = item.tapOutTime || "";
            var duration = item.duration || "";
            var comment = item.comment || "";
            var rfid = String(item.rfid || "").trim().toUpperCase();

            // Create or get daily tab
            var daySheet = ss.getSheetByName(dateStr);
            if (!daySheet) {
              daySheet = ss.insertSheet(dateStr, 0); // Put new tab at beginning
              daySheet.appendRow(["Name", "Class", "Tap-In", "Tap-Out", "Duration", "Comment", "RFID"]);
              daySheet.getRange(1, 1, 1, 7).setFontWeight("bold").setBackground("#FFF2CC");
            }

            // Find existing entry for this student today to update Tap-Out / duration
            var dayData = daySheet.getDataRange().getValues();
            var rowIndex = -1;
            for (var i = 1; i < dayData.length; i++) {
              if (dayData[i][0] === name && dayData[i][1] === studentClass) {
                rowIndex = i + 1;
                break;
              }
            }

            if (rowIndex > 0) {
              if (tapIn) daySheet.getRange(rowIndex, 3).setValue(tapIn);
              if (tapOut) daySheet.getRange(rowIndex, 4).setValue(tapOut);
              if (duration) daySheet.getRange(rowIndex, 5).setValue(duration);
              if (comment) daySheet.getRange(rowIndex, 6).setValue(comment);
              if (rfid) daySheet.getRange(rowIndex, 7).setValue(rfid);
            } else {
              daySheet.appendRow([name, studentClass, tapIn, tapOut, duration, comment, rfid]);
            }
          }

          return responseJSON({ status: "success", message: "Attendance synced successfully" });
        }

        function handleSendEmail(data) {
          if (data.recipient && data.subject && data.body) {
            MailApp.sendEmail(data.recipient, data.subject, data.body);
            return responseJSON({ status: "success", message: "Email dispatched via Google Mail" });
          }
          return responseJSON({ status: "error", message: "Missing recipient, subject or body" });
        }

        function responseJSON(obj) {
          return ContentService.createTextOutput(JSON.stringify(obj))
            .setMimeType(ContentService.MimeType.JSON);
        }
    """.trimIndent()
}
