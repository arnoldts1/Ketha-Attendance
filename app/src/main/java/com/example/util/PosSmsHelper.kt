package com.example.util

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume

sealed class SmsSendResult {
    data class Success(val messageId: String = "") : SmsSendResult()
    data class Failure(val reason: String, val isBundleDepletedOrNetwork: Boolean = false) : SmsSendResult()
}

class PosSmsHelper(private val context: Context) {

    companion object {
        private const val TAG = "PosSmsHelper"
        const val ACTION_SMS_SENT = "com.example.action.SMS_SENT"
        const val EXTRA_SMS_ID = "extra_sms_id"
    }

    fun isSmsPermissionGranted(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getSimStatus(): String {
        return try {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            when (tm?.simState) {
                TelephonyManager.SIM_STATE_READY -> "SIM Ready"
                TelephonyManager.SIM_STATE_ABSENT -> "No SIM Card in POS"
                TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "SIM Network Locked"
                TelephonyManager.SIM_STATE_PIN_REQUIRED -> "SIM PIN Required"
                TelephonyManager.SIM_STATE_PUK_REQUIRED -> "SIM PUK Required"
                else -> "SIM Available"
            }
        } catch (_: Throwable) {
            "Internal SIM Ready"
        }
    }

    /**
     * Sends an SMS automatically using the POS machine's internal SIM card and native SmsManager.
     * Uses direct single-part sendTextMessage when message fits in one part (vastly more reliable on POS hardware)
     * or multipart with full part-tracking when longer, with automatic retry for transient modem bus errors.
     */
    suspend fun sendSms(
        destinationAddress: String,
        messageText: String
    ): SmsSendResult {
        if (!isSmsPermissionGranted()) {
            Log.w(TAG, "SEND_SMS permission not granted on POS device")
            return SmsSendResult.Failure("POS SIM SMS permission not granted by administrator.")
        }

        val cleanedNumber = cleanPhoneNumber(destinationAddress)
        if (cleanedNumber.length < 7) {
            return SmsSendResult.Failure("Invalid parent phone number: $destinationAddress")
        }

        if (messageText.isBlank()) {
            return SmsSendResult.Failure("Message body cannot be empty")
        }

        // First attempt
        val firstResult = attemptSendSms(cleanedNumber, messageText)
        if (firstResult is SmsSendResult.Success) {
            return firstResult
        }

        // If failure was generic (e.g. temporary radio bus contention or modem sleep), retry once after 1500ms
        if (firstResult is SmsSendResult.Failure && firstResult.isBundleDepletedOrNetwork) {
            Log.w(TAG, "First SMS attempt failed (${firstResult.reason}). Retrying once with modem backoff...")
            kotlinx.coroutines.delay(1500L)
            return attemptSendSms(cleanedNumber, messageText)
        }

        return firstResult
    }

    private suspend fun attemptSendSms(
        cleanedNumber: String,
        messageText: String
    ): SmsSendResult {
        return withTimeoutOrNull(30000L) { // 30s timeout for slow 2G/3G/4G POS modems
            suspendCancellableCoroutine { continuation ->
                val smsId = UUID.randomUUID().toString()
                val specificAction = "$ACTION_SMS_SENT.$smsId"

                val smsManager = getNativeSmsManager()
                val parts = smsManager.divideMessage(messageText)
                val totalParts = parts.size

                val registeredActions = mutableListOf<String>()
                val receivers = mutableListOf<BroadcastReceiver>()

                var receivedSuccessCount = 0
                var hasResumed = false

                fun finishWith(result: SmsSendResult) {
                    if (!hasResumed && continuation.isActive) {
                        hasResumed = true
                        receivers.forEach { r ->
                            try { context.unregisterReceiver(r) } catch (_: Throwable) {}
                        }
                        continuation.resume(result)
                    }
                }

                try {
                    val sentIntents = ArrayList<PendingIntent>()

                    if (totalParts <= 1) {
                        // Single part SMS: use direct sendTextMessage
                        val partAction = specificAction
                        registeredActions.add(partAction)

                        val sentIntent = PendingIntent.getBroadcast(
                            context,
                            smsId.hashCode(),
                            Intent(partAction).apply {
                                setPackage(context.packageName)
                                putExtra(EXTRA_SMS_ID, smsId)
                            },
                            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                        )

                        val receiver = object : BroadcastReceiver() {
                            override fun onReceive(ctx: Context?, intent: Intent?) {
                                val resultCode = resultCode
                                when (resultCode) {
                                    Activity.RESULT_OK -> {
                                        Log.i(TAG, "Single-part SMS successfully dispatched to $cleanedNumber")
                                        finishWith(SmsSendResult.Success(smsId))
                                    }
                                    SmsManager.RESULT_ERROR_GENERIC_FAILURE -> {
                                        finishWith(
                                            SmsSendResult.Failure(
                                                "SMS Generic Failure (Check POS SIM balance or network connectivity).",
                                                isBundleDepletedOrNetwork = true
                                            )
                                        )
                                    }
                                    SmsManager.RESULT_ERROR_RADIO_OFF -> {
                                        finishWith(
                                            SmsSendResult.Failure("POS SIM Modem Radio is off.", isBundleDepletedOrNetwork = true)
                                        )
                                    }
                                    SmsManager.RESULT_ERROR_NO_SERVICE -> {
                                        finishWith(
                                            SmsSendResult.Failure("No cellular service on POS SIM card.", isBundleDepletedOrNetwork = true)
                                        )
                                    }
                                    else -> {
                                        finishWith(
                                            SmsSendResult.Failure("Carrier error code $resultCode.", isBundleDepletedOrNetwork = true)
                                        )
                                    }
                                }
                            }
                        }
                        receivers.add(receiver)
                        registerBroadcastReceiver(receiver, partAction)

                        smsManager.sendTextMessage(cleanedNumber, null, messageText, sentIntent, null)

                    } else {
                        // Multi-part SMS: track every part
                        for (i in parts.indices) {
                            val partAction = "$specificAction.part_$i"
                            registeredActions.add(partAction)

                            val partIntent = PendingIntent.getBroadcast(
                                context,
                                (smsId + i).hashCode(),
                                Intent(partAction).apply {
                                    setPackage(context.packageName)
                                    putExtra(EXTRA_SMS_ID, smsId)
                                    putExtra("part_index", i)
                                },
                                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                            )
                            sentIntents.add(partIntent)

                            val receiver = object : BroadcastReceiver() {
                                override fun onReceive(ctx: Context?, intent: Intent?) {
                                    val resultCode = resultCode
                                    if (resultCode == Activity.RESULT_OK) {
                                        receivedSuccessCount++
                                        if (receivedSuccessCount >= totalParts) {
                                            Log.i(TAG, "All $totalParts parts successfully dispatched to $cleanedNumber")
                                            finishWith(SmsSendResult.Success(smsId))
                                        }
                                    } else {
                                        Log.e(TAG, "Multipart SMS part $i failed with code $resultCode")
                                        finishWith(
                                            SmsSendResult.Failure(
                                                "Multipart SMS failed at part ${i + 1}/$totalParts (Code $resultCode). Check bundle.",
                                                isBundleDepletedOrNetwork = true
                                            )
                                        )
                                    }
                                }
                            }
                            receivers.add(receiver)
                            registerBroadcastReceiver(receiver, partAction)
                        }

                        smsManager.sendMultipartTextMessage(
                            cleanedNumber,
                            null,
                            parts,
                            sentIntents,
                            null
                        )
                    }

                    continuation.invokeOnCancellation {
                        receivers.forEach { r ->
                            try { context.unregisterReceiver(r) } catch (_: Throwable) {}
                        }
                    }

                } catch (e: SecurityException) {
                    finishWith(SmsSendResult.Failure("Permission denied: ${e.message}"))
                } catch (e: Exception) {
                    finishWith(SmsSendResult.Failure("POS SIM dispatch error: ${e.message}"))
                }
            }
        } ?: SmsSendResult.Failure("SMS transmission timed out waiting for POS modem network response.", isBundleDepletedOrNetwork = true)
    }

    private fun registerBroadcastReceiver(receiver: BroadcastReceiver, action: String) {
        val filter = IntentFilter(action)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
    }

    private fun getNativeSmsManager(): SmsManager {
        return try {
            val subId = android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId()
            if (subId != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getSmsManagerForSubscriptionId(subId)
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
            }
        } catch (_: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
        }
    }

    private fun cleanPhoneNumber(phone: String): String {
        val trimmed = phone.replace(Regex("[^0-9+]"), "").trim()
        return trimmed
    }
}
