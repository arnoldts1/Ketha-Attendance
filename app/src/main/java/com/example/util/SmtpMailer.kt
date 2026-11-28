package com.example.util

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

sealed class SmtpResult {
    data class Success(val message: String = "Email delivered via SMTP") : SmtpResult()
    data class Failure(val reason: String) : SmtpResult()
}

object SmtpMailer {

    private const val TAG = "SmtpMailer"
    private const val TIMEOUT_MS = 25000 // 25 seconds

    suspend fun sendEmail(
        host: String,
        port: Int,
        username: String,
        password: String,
        recipient: String,
        subject: String,
        bodyText: String,
        fromName: String = "Ketha Academy"
    ): SmtpResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanUser = username.trim()
        val cleanPass = password.trim()
        val cleanRecipient = recipient.trim()

        if (cleanHost.isBlank()) {
            return@withContext SmtpResult.Failure("SMTP Host is empty. Configure in Settings.")
        }
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            return@withContext SmtpResult.Failure("SMTP Email/Password is empty. Configure in Settings.")
        }
        if (cleanRecipient.isBlank() || !cleanRecipient.contains("@")) {
            return@withContext SmtpResult.Failure("Invalid recipient email: $cleanRecipient")
        }

        var socket: Socket? = null
        var reader: BufferedReader? = null
        var writer: BufferedWriter? = null

        try {
            Log.d(TAG, "Connecting to SMTP server $cleanHost:$port...")
            val isDirectSsl = (port == 465)

            if (isDirectSsl) {
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val directSocket = sslFactory.createSocket()
                directSocket.connect(InetSocketAddress(cleanHost, port), TIMEOUT_MS)
                directSocket.soTimeout = TIMEOUT_MS
                socket = directSocket
            } else {
                val plainSocket = Socket()
                plainSocket.connect(InetSocketAddress(cleanHost, port), TIMEOUT_MS)
                plainSocket.soTimeout = TIMEOUT_MS
                socket = plainSocket
            }

            reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))

            // 1. Initial Greeting (220)
            val greeting = readSmtpResponse(reader)
            if (!greeting.startsWith("220")) {
                return@withContext SmtpResult.Failure("SMTP Greeting failed: $greeting")
            }

            // 2. EHLO
            sendSmtpCommand(writer, "EHLO localhost")
            val ehloResp = readSmtpResponse(reader)
            if (!ehloResp.startsWith("250")) {
                return@withContext SmtpResult.Failure("EHLO rejected: $ehloResp")
            }

            // 3. STARTTLS if port 587 (or non-SSL)
            if (!isDirectSsl && ehloResp.contains("STARTTLS", ignoreCase = true)) {
                sendSmtpCommand(writer, "STARTTLS")
                val tlsResp = readSmtpResponse(reader)
                if (!tlsResp.startsWith("220")) {
                    return@withContext SmtpResult.Failure("STARTTLS failed: $tlsResp")
                }

                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val tlsSocket = sslFactory.createSocket(socket, cleanHost, port, true) as SSLSocket
                tlsSocket.startHandshake()
                socket = tlsSocket

                reader = BufferedReader(InputStreamReader(tlsSocket.getInputStream(), Charsets.UTF_8))
                writer = BufferedWriter(OutputStreamWriter(tlsSocket.getOutputStream(), Charsets.UTF_8))

                // Re-send EHLO after TLS negotiation
                sendSmtpCommand(writer, "EHLO localhost")
                val postTlsEhlo = readSmtpResponse(reader)
                if (!postTlsEhlo.startsWith("250")) {
                    return@withContext SmtpResult.Failure("Post-STARTTLS EHLO rejected: $postTlsEhlo")
                }
            }

            // 4. AUTH LOGIN
            sendSmtpCommand(writer, "AUTH LOGIN")
            val authResp = readSmtpResponse(reader)
            if (!authResp.startsWith("334")) {
                return@withContext SmtpResult.Failure("AUTH LOGIN not supported or rejected: $authResp")
            }

            // Send base64 username
            val userBase64 = Base64.encodeToString(cleanUser.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            sendSmtpCommand(writer, userBase64)
            val userResp = readSmtpResponse(reader)
            if (!userResp.startsWith("334")) {
                return@withContext SmtpResult.Failure("Username rejected by SMTP server: $userResp")
            }

            // Send base64 password
            val passBase64 = Base64.encodeToString(cleanPass.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            sendSmtpCommand(writer, passBase64)
            val passResp = readSmtpResponse(reader)
            if (!passResp.startsWith("235")) {
                return@withContext SmtpResult.Failure("SMTP Authentication failed: Invalid Email or App Password ($passResp). Note: For Gmail, use an App Password!")
            }

            // 5. MAIL FROM
            sendSmtpCommand(writer, "MAIL FROM:<$cleanUser>")
            val mailFromResp = readSmtpResponse(reader)
            if (!mailFromResp.startsWith("250")) {
                return@withContext SmtpResult.Failure("MAIL FROM rejected: $mailFromResp")
            }

            // 6. RCPT TO
            sendSmtpCommand(writer, "RCPT TO:<$cleanRecipient>")
            val rcptToResp = readSmtpResponse(reader)
            if (!rcptToResp.startsWith("250") && !rcptToResp.startsWith("251")) {
                return@withContext SmtpResult.Failure("RCPT TO rejected: $rcptToResp")
            }

            // 7. DATA
            sendSmtpCommand(writer, "DATA")
            val dataResp = readSmtpResponse(reader)
            if (!dataResp.startsWith("354")) {
                return@withContext SmtpResult.Failure("DATA initiation rejected: $dataResp")
            }

            // 8. Headers & Body
            val dateHeader = SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
            val messageHeaders = buildString {
                appendLine("From: \"$fromName\" <$cleanUser>")
                appendLine("To: <$cleanRecipient>")
                appendLine("Subject: $subject")
                appendLine("Date: $dateHeader")
                appendLine("MIME-Version: 1.0")
                appendLine("Content-Type: text/plain; charset=UTF-8")
                appendLine("Content-Transfer-Encoding: 8bit")
                appendLine("X-Mailer: Ketha-Attendance-SMTP-Client")
                appendLine()
            }

            writer.write(messageHeaders)
            // Normalize body lines to escape leading dot as required by RFC 821/2821
            val safeBody = bodyText.replace("\r\n", "\n").split("\n").joinToString("\r\n") { line ->
                if (line.startsWith(".")) ".$line" else line
            }
            writer.write(safeBody)
            writer.write("\r\n.\r\n")
            writer.flush()

            val sendResp = readSmtpResponse(reader)
            if (!sendResp.startsWith("250")) {
                return@withContext SmtpResult.Failure("SMTP Message delivery failed: $sendResp")
            }

            // 9. QUIT
            try {
                sendSmtpCommand(writer, "QUIT")
                readSmtpResponse(reader)
            } catch (_: Throwable) {}

            Log.i(TAG, "Email successfully sent to $cleanRecipient via SMTP ($cleanHost:$port)")
            SmtpResult.Success("Email sent successfully to $cleanRecipient via SMTP")

        } catch (e: Exception) {
            Log.e(TAG, "SMTP error sending to $cleanRecipient: ${e.message}", e)
            SmtpResult.Failure("SMTP network error: ${e.localizedMessage ?: e.message}")
        } finally {
            try { writer?.close() } catch (_: Throwable) {}
            try { reader?.close() } catch (_: Throwable) {}
            try { socket?.close() } catch (_: Throwable) {}
        }
    }

    private fun sendSmtpCommand(writer: BufferedWriter, command: String) {
        writer.write("$command\r\n")
        writer.flush()
    }

    private fun readSmtpResponse(reader: BufferedReader): String {
        val sb = StringBuilder()
        var line: String?
        while (true) {
            line = reader.readLine() ?: break
            sb.append(line).append(" ")
            // Multiline responses have hyphen after code, e.g. "250-SIZE 35882577".
            // Final line has space after code, e.g. "250 OK"
            if (line.length >= 4 && line[3] != '-') {
                break
            }
        }
        return sb.toString().trim()
    }
}
