package com.example.util

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Log
import androidx.core.app.ActivityCompat
import com.iposprinter.iposprinterservice.IPosPrinterCallback
import com.iposprinter.iposprinterservice.IPosPrinterService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.nyx.printerservice.print.IPrinterService
import net.nyx.printerservice.print.PrintTextFormat
import woyou.aidlservice.jiuiv5.ICallback
import woyou.aidlservice.jiuiv5.IWoyouService
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PosPrintResult(
    val isSuccess: Boolean,
    val message: String,
    val methodUsed: String,
    val isHardwarePrint: Boolean
)

data class PrinterDiagnostics(
    val nyxConnected: Boolean,
    val iposConnected: Boolean,
    val sunmiConnected: Boolean,
    val genericVendorConnected: Boolean,
    val bluetoothAvailable: Boolean,
    val bluetoothEnabled: Boolean,
    val pairedBluetoothDevices: List<String>,
    val usbDevicesFound: List<String>,
    val serialPortsFound: List<String>,
    val preferredMode: String,
    val selectedBluetoothAddress: String?,
    val printDensityPercent: Int = 130
)

/**
 * Universal 58mm POS Thermal Printer Driver.
 * Specifically tuned for KOLON POS KL-R9 / KL-R150 (Android 12),
 * Nyx printer service, iPOS, Sunmi, Bluetooth SPP (InnerPrinter), USB host, and Android Print Spooler.
 */
class PosThermalPrinterHelper(private val context: Context) {

    private val tag = "PosThermalPrinter"
    private val prefs = context.getSharedPreferences("pos_printer_prefs", Context.MODE_PRIVATE)

    companion object {
        const val MODE_AUTO = "AUTO"
        const val MODE_KOLON_NYX = "KOLON_NYX"
        const val MODE_BLUETOOTH = "BLUETOOTH"
        const val MODE_IPOS = "IPOS"
        const val MODE_SUNMI = "SUNMI"
        const val MODE_USB = "USB"
        const val MODE_SYSTEM_PRINT = "SYSTEM_PRINT"

        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    // 1. Kolon Nyx Driver State
    @Volatile
    private var nyxService: IPrinterService? = null
    @Volatile
    private var nyxBinder: IBinder? = null
    @Volatile
    private var isNyxBound = false

    // 2. Sunmi Driver State
    @Volatile
    private var woyouService: IWoyouService? = null
    @Volatile
    private var isWoyouBound = false

    // 3. iPOS / Kolon POS Driver State
    @Volatile
    private var iposService: IPosPrinterService? = null
    @Volatile
    private var isIposBound = false

    // 4. Generic / Incar Vendor IBinder State
    @Volatile
    private var genericVendorBinder: IBinder? = null
    @Volatile
    private var isGenericVendorBound = false

    // -------------------------------------------------------------
    // Service Connections
    // -------------------------------------------------------------
    private val nyxConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            nyxBinder = service
            try {
                nyxService = IPrinterService.Stub.asInterface(service)
                isNyxBound = true
                Log.i(tag, "Kolon / Nyx printer service successfully connected: ${name?.flattenToShortString()}")
            } catch (e: Exception) {
                Log.w(tag, "Nyx asInterface exception (will use fallback): ${e.message}")
                isNyxBound = service != null
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            nyxService = null
            nyxBinder = null
            isNyxBound = false
            Log.d(tag, "Kolon / Nyx printer service disconnected: ${name?.flattenToShortString()}")
        }

        override fun onBindingDied(name: ComponentName?) {
            nyxService = null
            nyxBinder = null
            isNyxBound = false
            Log.w(tag, "Kolon / Nyx printer service binding died: ${name?.flattenToShortString()}")
        }

        override fun onNullBinding(name: ComponentName?) {
            Log.w(tag, "Kolon / Nyx printer service null binding: ${name?.flattenToShortString()}")
        }
    }

    private val iposConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            try {
                iposService = IPosPrinterService.Stub.asInterface(service)
                isIposBound = true
                Log.d(tag, "Kolon / iPOS POS printer service connected.")
            } catch (e: Exception) {
                Log.e(tag, "Failed to connect iPOS service", e)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            iposService = null
            isIposBound = false
        }
    }

    private val sunmiConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            try {
                woyouService = IWoyouService.Stub.asInterface(service)
                isWoyouBound = true
                Log.d(tag, "Sunmi POS printer service connected.")
            } catch (e: Exception) {
                Log.e(tag, "Failed to connect Sunmi service", e)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            woyouService = null
            isWoyouBound = false
        }
    }

    private val genericVendorConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            genericVendorBinder = service
            isGenericVendorBound = true
            Log.d(tag, "Generic Vendor POS printer service connected (${name?.packageName}).")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            genericVendorBinder = null
            isGenericVendorBound = false
        }
    }

    init {
        bindInternalPrinterServices()
    }

    fun bindInternalPrinterServices() {
        Log.d(tag, "Binding internal POS printer services...")

        // 1. Kolon POS KL-R9 Nyx Service - Intent Query & Explicit Binding
        try {
            val nyxQueryIntent = Intent("net.nyx.printerservice.IPrinterService")
            val resolvedList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentServices(
                    nyxQueryIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentServices(nyxQueryIntent, 0)
            }
            for (resolveInfo in resolvedList) {
                val serviceInfo = resolveInfo.serviceInfo ?: continue
                try {
                    val compIntent = Intent().apply {
                        component = ComponentName(serviceInfo.packageName, serviceInfo.name)
                    }
                    context.bindService(compIntent, nyxConnection, Context.BIND_AUTO_CREATE)
                    Log.i(tag, "Dynamically bound Nyx service to ${serviceInfo.packageName}/${serviceInfo.name}")
                } catch (e: Exception) {
                    Log.w(tag, "Failed to bind resolved Nyx service: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Dynamic Nyx intent query failed: ${e.message}")
        }

        val nyxPackages = listOf(
            "net.nyx.printerservice",
            "com.incar.printerservice",
            "net.nyx.printer",
            "com.nyx.printerservice",
            "com.kolon.printerservice"
        )

        for (pkg in nyxPackages) {
            try {
                // Standard action intents (standard action name across clones)
                val actionIntent = Intent("net.nyx.printerservice.IPrinterService").apply {
                    setPackage(pkg)
                }
                context.bindService(actionIntent, nyxConnection, Context.BIND_AUTO_CREATE)

                val pkgActionIntent = Intent("$pkg.IPrinterService").apply {
                    setPackage(pkg)
                }
                context.bindService(pkgActionIntent, nyxConnection, Context.BIND_AUTO_CREATE)

                // Direct component names
                val commonClasses = listOf(
                    "$pkg.PrinterService",
                    "$pkg.service.PrinterService",
                    "$pkg.print.PrinterService",
                    "$pkg.IPrinterService"
                )
                for (cls in commonClasses) {
                    try {
                        val directCompIntent = Intent().apply {
                            component = ComponentName(pkg, cls)
                        }
                        context.bindService(directCompIntent, nyxConnection, Context.BIND_AUTO_CREATE)
                    } catch (ignored: Exception) {}
                }
            } catch (e: Exception) {
                Log.w(tag, "Nyx bind attempt for $pkg: ${e.message}")
            }
        }

        // 2. iPOS service (standard on many Asian smart POS devices)
        try {
            val iposIntent = Intent().apply {
                setPackage("com.iposprinter.iposprinterservice")
                action = "com.iposprinter.iposprinterservice.IPosPrintService"
            }
            context.bindService(iposIntent, iposConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            Log.w(tag, "iPOS bind attempt: ${e.message}")
        }

        // 3. Sunmi service
        try {
            val sunmiIntent = Intent().apply {
                setPackage("woyou.aidlservice.jiuiv5")
                action = "woyou.aidlservice.jiuiv5.IWoyouService"
            }
            context.bindService(sunmiIntent, sunmiConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            Log.w(tag, "Sunmi bind attempt: ${e.message}")
        }

        // 4. ReceiptService / Generic POS services
        try {
            val receiptIntent = Intent().apply {
                setPackage("recieptservice.com.recieptservice")
                action = "recieptservice.com.recieptservice.service.PrinterService"
            }
            context.bindService(receiptIntent, genericVendorConnection, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) {
            Log.w(tag, "ReceiptService bind attempt: ${e.message}")
        }
    }

    suspend fun ensureNyxBound(timeoutMs: Long = 1200): Boolean {
        if (isNyxBound && (nyxService != null || nyxBinder != null)) return true
        bindInternalPrinterServices()
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() - startTime < timeoutMs) {
            if (isNyxBound && (nyxService != null || nyxBinder != null)) {
                return true
            }
            delay(100)
        }
        return isNyxBound && (nyxService != null || nyxBinder != null)
    }

    // -------------------------------------------------------------
    // Mode & Preference Management
    // -------------------------------------------------------------
    fun getPreferredMode(): String {
        return prefs.getString("preferred_printer_mode", MODE_AUTO) ?: MODE_AUTO
    }

    fun setPreferredMode(mode: String) {
        prefs.edit().putString("preferred_printer_mode", mode).apply()
    }

    fun getSelectedBluetoothAddress(): String? {
        return prefs.getString("selected_bluetooth_address", null)
    }

    fun setSelectedBluetoothAddress(address: String?) {
        prefs.edit().putString("selected_bluetooth_address", address).apply()
    }

    fun getPrintDensity(): Int {
        return prefs.getInt("print_density_percent", 130)
    }

    fun setPrintDensity(density: Int) {
        prefs.edit().putInt("print_density_percent", density.coerceIn(80, 200)).apply()
    }

    /**
     * Generates standard ESC/POS hardware heating and darkness commands for the specified density percent (default 130%).
     */
    fun getDensityEscPosCommands(density: Int = getPrintDensity()): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        // ESC @ : Initialize
        out.write(byteArrayOf(0x1B, 0x40))

        // ESC 7 (Heating / Burn time parameter): n1=7, n2=burnTime, n3=2
        val burnTime = ((80 * density) / 100).coerceIn(70, 180).toByte()
        out.write(byteArrayOf(0x1B, 0x37, 0x07, burnTime, 0x02))

        // ESC E 1 : Emphasized / Bold font
        out.write(byteArrayOf(0x1B, 0x45, 0x01))

        return out.toByteArray()
    }

    // -------------------------------------------------------------
    // Hardware Inspection & Diagnostics
    // -------------------------------------------------------------
    fun getDiagnostics(): PrinterDiagnostics {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
        val btAvail = adapter != null
        val btEnabled = adapter?.isEnabled == true
        val pairedBt = mutableListOf<String>()

        if (btAvail && btEnabled) {
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                ) {
                    adapter?.bondedDevices?.forEach { dev ->
                        pairedBt.add("${dev.name ?: "Unknown"} [${dev.address}]")
                    }
                }
            } catch (e: Exception) {
                Log.w(tag, "Error listing paired BT: ${e.message}")
            }
        }

        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val usbDevices = mutableListOf<String>()
        usbManager?.deviceList?.values?.forEach { dev ->
            usbDevices.add("${dev.deviceName} (VID:${Integer.toHexString(dev.vendorId)} PID:${Integer.toHexString(dev.productId)})")
        }

        val serialPorts = mutableListOf<String>()
        val candidates = listOf(
            "/dev/ttyS0", "/dev/ttyS1", "/dev/ttyS2", "/dev/ttyS3",
            "/dev/ttyMT0", "/dev/ttyMT1", "/dev/ttyMT2",
            "/dev/usb/lp0", "/dev/usb/lp1", "/dev/printer0"
        )
        for (path in candidates) {
            try {
                val f = File(path)
                if (f.exists()) {
                    serialPorts.add("${f.name} (${if (f.canWrite()) "Writable" else "Read-only/Protected"})")
                }
            } catch (ignored: Exception) {}
        }

        return PrinterDiagnostics(
            nyxConnected = isNyxBound || nyxBinder != null,
            iposConnected = isIposBound && iposService != null,
            sunmiConnected = isWoyouBound && woyouService != null,
            genericVendorConnected = isGenericVendorBound && genericVendorBinder != null,
            bluetoothAvailable = btAvail,
            bluetoothEnabled = btEnabled,
            pairedBluetoothDevices = pairedBt,
            usbDevicesFound = usbDevices,
            serialPortsFound = serialPorts,
            preferredMode = getPreferredMode(),
            selectedBluetoothAddress = getSelectedBluetoothAddress(),
            printDensityPercent = getPrintDensity()
        )
    }

    fun getPairedBluetoothPrinters(): List<BluetoothDevice> {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter() ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                return emptyList()
            }
        }

        return try {
            adapter.bondedDevices?.toList() ?: emptyList()
        } catch (e: Exception) {
            Log.w(tag, "Failed getting bonded devices: ${e.message}")
            emptyList()
        }
    }

    // -------------------------------------------------------------
    // Primary Print Function
    // -------------------------------------------------------------
    suspend fun printReceiptDirect(
        receiptBitmap: Bitmap,
        escPosBytes: ByteArray,
        textFallback: String
    ): PosPrintResult = withContext(Dispatchers.IO) {

        val mode = getPreferredMode()
        Log.i(tag, "Starting print execution. Preferred Mode: $mode")

        // 1. If explicit mode selected:
        when (mode) {
            MODE_KOLON_NYX -> {
                ensureNyxBound(1200)
                val res = tryPrintKolonNyx(receiptBitmap, escPosBytes, textFallback)
                if (res != null && res.isSuccess) return@withContext res

                Log.w(tag, "Kolon Nyx driver did not succeed. Cascading to available hardware drivers...")
                val fallback = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
                if (fallback != null && fallback.isSuccess) {
                    return@withContext fallback.copy(
                        message = "${fallback.message} (Kolon Hardware Fallback)"
                    )
                }

                return@withContext PosPrintResult(
                    isSuccess = false,
                    message = "Kolon Nyx Printer Service not bound or not responding. Verify service status in Diagnostics.",
                    methodUsed = "Kolon Nyx Service (Forced)",
                    isHardwarePrint = false
                )
            }
            MODE_BLUETOOTH -> {
                val btRes = printViaBluetooth(escPosBytes, getSelectedBluetoothAddress())
                if (btRes.isSuccess) return@withContext btRes
                val fallback = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
                if (fallback != null && fallback.isSuccess) return@withContext fallback
                return@withContext btRes
            }
            MODE_IPOS -> {
                val res = tryPrintIpos(receiptBitmap, escPosBytes)
                if (res != null && res.isSuccess) return@withContext res
                val fallback = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
                if (fallback != null && fallback.isSuccess) return@withContext fallback
                return@withContext PosPrintResult(
                    isSuccess = false,
                    message = "iPOS Printer Service not bound. Verify device model in Diagnostics.",
                    methodUsed = "iPOS Service (Forced)",
                    isHardwarePrint = false
                )
            }
            MODE_SUNMI -> {
                val res = tryPrintSunmi(receiptBitmap)
                if (res != null && res.isSuccess) return@withContext res
                val fallback = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
                if (fallback != null && fallback.isSuccess) return@withContext fallback
                return@withContext PosPrintResult(
                    isSuccess = false,
                    message = "Sunmi Service not bound.",
                    methodUsed = "Sunmi Service (Forced)",
                    isHardwarePrint = false
                )
            }
            MODE_USB -> {
                val usbRes = tryPrintUsbHost(escPosBytes)
                if (usbRes != null && usbRes.isSuccess) return@withContext usbRes
                val fallback = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
                if (fallback != null && fallback.isSuccess) return@withContext fallback
                return@withContext PosPrintResult(
                    isSuccess = false,
                    message = "No USB printer found or permission not granted.",
                    methodUsed = "USB Host (Forced)",
                    isHardwarePrint = false
                )
            }
        }

        // 2. AUTO-DETECT PIPELINE (Tries strategies in optimal priority order for KOLON POS KL-R9)
        val autoRes = runHardwareFallbackPipeline(receiptBitmap, escPosBytes, textFallback)
        if (autoRes != null && autoRes.isSuccess) {
            return@withContext autoRes
        }

        // 3. Report clear failure with diagnostic hint
        val diag = getDiagnostics()
        val failureReason = buildString {
            append("No physical 58mm printer could be reached. ")
            if (diag.pairedBluetoothDevices.isNotEmpty()) {
                append("Found paired Bluetooth: ${diag.pairedBluetoothDevices.first()}. Try selecting Bluetooth mode in Printer Settings. ")
            } else {
                append("Ensure Bluetooth 'InnerPrinter' is paired, or use Android Print dialog.")
            }
        }

        Log.w(tag, "Print failed across all hardware strategies. $failureReason")
        return@withContext PosPrintResult(
            isSuccess = false,
            message = failureReason,
            methodUsed = "Hardware Check Failed",
            isHardwarePrint = false
        )
    }

    private suspend fun runHardwareFallbackPipeline(
        receiptBitmap: Bitmap,
        escPosBytes: ByteArray,
        textFallback: String
    ): PosPrintResult? {
        // Attempt A: Kolon Nyx Printer Service
        ensureNyxBound(1500)
        val nyxResult = tryPrintKolonNyx(receiptBitmap, escPosBytes, textFallback)
        if (nyxResult != null && nyxResult.isSuccess) {
            return nyxResult
        }

        // Attempt B: Kolon / iPOS AIDL Service
        val iposResult = tryPrintIpos(receiptBitmap, escPosBytes)
        if (iposResult != null && iposResult.isSuccess) {
            return iposResult
        }

        // Attempt C: Sunmi AIDL Service
        val sunmiResult = tryPrintSunmi(receiptBitmap)
        if (sunmiResult != null && sunmiResult.isSuccess) {
            return sunmiResult
        }

        // Attempt D: Internal Bluetooth SPP (InnerPrinter / POS-58)
        val btResult = printViaBluetooth(escPosBytes, getSelectedBluetoothAddress())
        if (btResult.isSuccess) {
            return btResult
        } else {
            Log.d(tag, "Bluetooth print not triggered: ${btResult.message}")
        }

        // Attempt E: USB Host Hardware Printer
        val usbResult = tryPrintUsbHost(escPosBytes)
        if (usbResult != null && usbResult.isSuccess) {
            return usbResult
        }

        // Attempt F: Linux Character Device (/dev/ttyS*, /dev/usb/lp*)
        val serialResult = tryPrintSerialDevice(escPosBytes)
        if (serialResult != null && serialResult.isSuccess) {
            return serialResult
        }

        // Best-effort background broadcast only (does NOT claim hardware print success)
        tryBroadcastPrint(escPosBytes, textFallback)

        return null
    }

    // -------------------------------------------------------------
    // Strategy 1: KOLON POS KL-R9 Nyx Driver Implementation
    // -------------------------------------------------------------
    private fun tryPrintKolonNyx(bitmap: Bitmap, escPosBytes: ByteArray, text: String): PosPrintResult? {
        val binder = nyxBinder ?: return null
        Log.i(tag, "Attempting Kolon POS KL-R9 Nyx print strategy...")

        // Approach 1: Compiled IPrinterService AIDL Stub (Direct, verified, type-safe)
        val directService = nyxService
        if (directService != null) {
            try {
                val activeDensity = getPrintDensity()
                Log.i(tag, "Invoking Nyx directService with verified AIDL codes (Density $activeDensity%)...")
                val status = try { directService.printerStatus } catch (e: Exception) { -99 }
                Log.i(tag, "Nyx directService.printerStatus = $status")

                if (status != 0 && status != -99) {
                    val statusMsg = when (status) {
                        1 -> "Out of paper (Please insert 58mm thermal paper roll)"
                        2 -> "Printer head overheat (Please allow printer to cool)"
                        3 -> "Low battery/voltage (Please connect charger)"
                        4 -> "Printer busy"
                        else -> "Printer hardware error code $status"
                    }
                    return PosPrintResult(
                        isSuccess = false,
                        message = "Kolon POS Printer: $statusMsg",
                        methodUsed = "Kolon Nyx AIDL Driver",
                        isHardwarePrint = false
                    )
                }

                var printed = false
                var methodDetail = ""

                // 1. Try Text Print
                if (text.isNotBlank()) {
                    try {
                        val format = PrintTextFormat().apply {
                            textSize = 24
                            align = 0
                            lineSpacing = 2
                            style = if (activeDensity >= 130) 1 else 0
                        }
                        val textRes = directService.printText(text + "\n\n", format)
                        Log.i(tag, "Nyx directService.printText(format) returned: $textRes")
                        if (textRes == 0) {
                            printed = true
                            methodDetail = "Text Format"
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "Nyx printText format failed: ${e.message}")
                    }

                    if (!printed) {
                        try {
                            val textRes = directService.printText(text + "\n\n", null)
                            Log.i(tag, "Nyx directService.printText(null) returned: $textRes")
                            if (textRes == 0) {
                                printed = true
                                methodDetail = "Text Default"
                            }
                        } catch (e: Exception) {
                            Log.w(tag, "Nyx printText null failed: ${e.message}")
                        }
                    }
                }

                // 2. Try Bitmap Print (Official Nyx bitmap printing)
                if (!printed) {
                    try {
                        val bmpRes = directService.printBitmap(bitmap, 0, 0)
                        Log.i(tag, "Nyx directService.printBitmap returned: $bmpRes")
                        if (bmpRes == 0) {
                            printed = true
                            methodDetail = "Bitmap Graphic"
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "Nyx printBitmap failed: ${e.message}")
                    }
                }

                // 3. Try Raw ESC/POS Bytes
                if (!printed) {
                    try {
                        val rawRes = directService.sendRawData(escPosBytes)
                        Log.i(tag, "Nyx directService.sendRawData returned: $rawRes")
                        if (rawRes == 0) {
                            printed = true
                            methodDetail = "ESC/POS Raw"
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "Nyx sendRawData failed: ${e.message}")
                    }
                }

                if (printed) {
                    try { directService.paperOut(80) } catch (ignored: Exception) {}
                    return PosPrintResult(
                        isSuccess = true,
                        message = "Printed directly via Kolon POS KL-R9 Nyx Thermal Driver ($methodDetail)!",
                        methodUsed = "Kolon Nyx AIDL Driver ($methodDetail)",
                        isHardwarePrint = true
                    )
                }
            } catch (e: Exception) {
                Log.e(tag, "Nyx directService invocation failed", e)
            }
        }

        // Approach 2: Direct Binder Transact Probing
        try {
            Log.i(tag, "Probing Nyx binder transact directly...")
            val descriptor = "net.nyx.printerservice.print.IPrinterService"

            if (text.isNotBlank()) {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(descriptor)
                    data.writeString(text + "\n\n")
                    data.writeInt(0) // null format
                    binder.transact(7, data, reply, 0)
                    reply.readException()
                    val res = reply.readInt()
                    Log.i(tag, "Direct Binder transact(7) printText returned: $res")
                    if (res == 0) {
                        val feedData = Parcel.obtain()
                        val feedReply = Parcel.obtain()
                        try {
                            feedData.writeInterfaceToken(descriptor)
                            feedData.writeInt(120)
                            binder.transact(5, feedData, feedReply, 0)
                        } catch (ignored: Exception) {}
                        finally {
                            feedReply.recycle()
                            feedData.recycle()
                        }
                        return PosPrintResult(
                            isSuccess = true,
                            message = "Printed directly via Kolon POS KL-R9 Nyx Driver (Direct Transact)!",
                            methodUsed = "Kolon Nyx Hardware Driver",
                            isHardwarePrint = true
                        )
                    }
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Direct binder probe exception: ${e.message}")
        }

        // Approach 3: Remote Package ClassLoader Reflection
        try {
            val appInfo = try {
                context.packageManager.getApplicationInfo("net.nyx.printerservice", 0)
            } catch (e: Exception) {
                try {
                    context.packageManager.getApplicationInfo("com.incar.printerservice", 0)
                } catch (e2: Exception) {
                    null
                }
            }

            if (appInfo != null) {
                val apkPath = appInfo.sourceDir
                Log.d(tag, "Found Nyx APK at $apkPath. Loading with PathClassLoader...")
                val classLoader = dalvik.system.PathClassLoader(apkPath, context.classLoader)
                val stubClass = classLoader.loadClass("net.nyx.printerservice.print.IPrinterService\$Stub")
                val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
                val remoteService = asInterface.invoke(null, binder)

                if (remoteService != null) {
                    val methods = remoteService.javaClass.methods
                    Log.i(tag, "Loaded Nyx remoteService via PathClassLoader.")

                    val paperOutMethod = methods.find { it.name == "paperOut" && it.parameterTypes.size == 1 }
                    val activeDensity = getPrintDensity()

                    // Print Text
                    val printTextMethod = methods.find {
                        it.name == "printText" && it.parameterTypes.size == 2 && it.parameterTypes[0] == String::class.java
                    }
                    if (printTextMethod != null && text.isNotBlank()) {
                        val formatClass = try {
                            classLoader.loadClass("net.nyx.printerservice.print.PrintTextFormat")
                        } catch (e: Exception) { null }
                        val formatObj = formatClass?.getConstructor()?.newInstance()
                        formatClass?.methods?.find { it.name == "setTextSize" && it.parameterTypes.size == 1 }?.invoke(formatObj, 24)
                        formatClass?.methods?.find { it.name == "setAlign" && it.parameterTypes.size == 1 }?.invoke(formatObj, 0)
                        try {
                            val styleVal = if (activeDensity >= 130) 1 else 0
                            formatClass?.methods?.find { it.name == "setStyle" && it.parameterTypes.size == 1 }?.invoke(formatObj, styleVal)
                            formatClass?.fields?.find { it.name == "style" }?.set(formatObj, styleVal)
                        } catch (ignored: Exception) {}

                        val textRes = printTextMethod.invoke(remoteService, text + "\n\n", formatObj) as? Int ?: 0
                        Log.i(tag, "Nyx reflection printText result: $textRes")
                        if (textRes == 0) {
                            try { paperOutMethod?.invoke(remoteService, 120) } catch (ignored: Exception) {}
                            return PosPrintResult(
                                isSuccess = true,
                                message = "Printed directly via KOLON POS KL-R9 Nyx Driver (Text Mode)!",
                                methodUsed = "KOLON POS KL-R9 Nyx Service",
                                isHardwarePrint = true
                            )
                        }
                    }

                    // Print Bitmap
                    val printBitmapMethod = methods.find {
                        it.name == "printBitmap" && it.parameterTypes.size == 3 && it.parameterTypes[0] == Bitmap::class.java
                    }
                    if (printBitmapMethod != null) {
                        val bmpRes = printBitmapMethod.invoke(remoteService, bitmap, 0, 0) as? Int ?: 0
                        Log.i(tag, "Nyx reflection printBitmap result: $bmpRes")
                        if (bmpRes == 0) {
                            try { paperOutMethod?.invoke(remoteService, 120) } catch (ignored: Exception) {}
                            return PosPrintResult(
                                isSuccess = true,
                                message = "Printed directly via KOLON POS KL-R9 Nyx Driver (Bitmap Mode)!",
                                methodUsed = "KOLON POS KL-R9 Nyx Service",
                                isHardwarePrint = true
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Nyx remote package reflection error: ${e.message}")
        }

        Log.w(tag, "All Kolon Nyx driver calls completed but returned non-zero code or failed.")
        return null
    }

    // -------------------------------------------------------------
    // Strategy 2: iPOS AIDL Service Implementation
    // -------------------------------------------------------------
    private fun tryPrintIpos(bitmap: Bitmap, escPosBytes: ByteArray): PosPrintResult? {
        val ipos = iposService ?: return null
        if (!isIposBound) return null
        Log.i(tag, "Attempting iPOS print strategy...")

        return try {
            ipos.printerInit(object : IPosPrinterCallback.Stub() {
                override fun onRunResult(isSuccess: Boolean) {}
                override fun onReturnString(result: String?) {}
            })
            // Print Bitmap
            ipos.printBitmap(1, 0, bitmap, object : IPosPrinterCallback.Stub() {
                override fun onRunResult(isSuccess: Boolean) {}
                override fun onReturnString(result: String?) {}
            })
            ipos.printerPerformPrint(3, object : IPosPrinterCallback.Stub() {
                override fun onRunResult(isSuccess: Boolean) {}
                override fun onReturnString(result: String?) {}
            })
            PosPrintResult(
                isSuccess = true,
                message = "Printed directly via Kolon / iPOS Internal 58mm Thermal Printer!",
                methodUsed = "Kolon / iPOS Native Driver",
                isHardwarePrint = true
            )
        } catch (e: Exception) {
            Log.e(tag, "iPOS print failed", e)
            null
        }
    }

    // -------------------------------------------------------------
    // Strategy 3: Sunmi AIDL Service Implementation
    // -------------------------------------------------------------
    private fun tryPrintSunmi(bitmap: Bitmap): PosPrintResult? {
        val sunmi = woyouService ?: return null
        if (!isWoyouBound) return null
        Log.i(tag, "Attempting Sunmi print strategy...")

        return try {
            sunmi.printerInit(object : ICallback.Stub() {
                override fun onRunResult(isSuccess: Boolean) {}
                override fun onReturnString(result: String?) {}
                override fun onRaiseException(code: Int, msg: String?) {}
                override fun onPrintResult(code: Int, msg: String?) {}
            })
            sunmi.printBitmap(bitmap, null)
            sunmi.lineWrap(3, null)
            sunmi.cutPaper(null)
            PosPrintResult(
                isSuccess = true,
                message = "Printed directly via Sunmi POS Built-in 58mm Thermal Printer!",
                methodUsed = "Sunmi POS Internal Printer (AIDL)",
                isHardwarePrint = true
            )
        } catch (e: Exception) {
            Log.e(tag, "Sunmi print failed", e)
            null
        }
    }

    // -------------------------------------------------------------
    // Strategy 4: Bluetooth SPP Thermal Printer (Built-in or External)
    // -------------------------------------------------------------
    suspend fun printViaBluetooth(
        escPosBytes: ByteArray,
        targetDeviceAddress: String? = null
    ): PosPrintResult = withContext(Dispatchers.IO) {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()

        if (adapter == null) {
            return@withContext PosPrintResult(false, "Bluetooth hardware not detected on device.", "Bluetooth SPP", false)
        }
        if (!adapter.isEnabled) {
            return@withContext PosPrintResult(false, "Bluetooth is turned off. Please turn on Bluetooth in Android Settings.", "Bluetooth SPP", false)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                return@withContext PosPrintResult(false, "Bluetooth permission not granted. Please allow Bluetooth permission.", "Bluetooth SPP", false)
            }
        }

        val bonded = try {
            adapter.bondedDevices ?: emptySet()
        } catch (e: Exception) {
            emptySet<BluetoothDevice>()
        }

        if (bonded.isEmpty()) {
            return@withContext PosPrintResult(
                false,
                "No paired Bluetooth printers found. For internal printer, pair 'InnerPrinter' or 'POS-58' in Android Bluetooth settings.",
                "Bluetooth SPP",
                false
            )
        }

        // Find matching target device
        val printerDevice: BluetoothDevice? = if (!targetDeviceAddress.isNullOrBlank()) {
            val cleanTarget = targetDeviceAddress.trim().let {
                if (it.contains("[")) it.substringAfter("[").substringBefore("]").trim()
                else if (it.contains("(")) it.substringAfter("(").substringBefore(")").trim()
                else it
            }
            bonded.find { it.address.equals(cleanTarget, ignoreCase = true) }
        } else {
            // Find common internal POS printer names
            bonded.find { dev ->
                val name = (dev.name ?: "").lowercase()
                name.contains("inner") || name.contains("pos") || name.contains("printer") ||
                name.contains("thermal") || name.contains("58") || name.contains("mtp") ||
                name.contains("rpp") || name.contains("kl") ||
                name.contains("kolon") || name.contains("q2")
            }
        }

        if (printerDevice == null) {
            return@withContext PosPrintResult(
                false,
                "No paired thermal printer found. If your device has an internal Bluetooth printer, pair 'InnerPrinter' or select it in Diagnostics (wrench icon).",
                "Bluetooth SPP",
                false
            )
        }

        val devName = printerDevice.name ?: "Unknown POS Printer"
        Log.i(tag, "Connecting to Bluetooth printer: $devName [${printerDevice.address}]")

        val finalBytes = escPosBytes

        try {
            adapter.cancelDiscovery()
        } catch (ignored: Exception) {}

        var socket: BluetoothSocket? = null
        try {
            socket = printerDevice.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            val os = socket.outputStream
            os.write(finalBytes)
            os.flush()
            delay(400) // allow hardware thermal head buffer to process
            socket.close()

            return@withContext PosPrintResult(
                isSuccess = true,
                message = "Printed successfully via Bluetooth to $devName!",
                methodUsed = "Bluetooth SPP ($devName)",
                isHardwarePrint = true
            )
        } catch (e: Exception) {
            Log.w(tag, "Standard SPP connection failed on $devName: ${e.message}, trying fallback channel 1...")
            try { socket?.close() } catch (ignored: Exception) {}

            // Fallback: Reflection createRfcommSocket(1)
            try {
                val method = printerDevice.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                val fallbackSocket = method.invoke(printerDevice, 1) as BluetoothSocket
                fallbackSocket.connect()
                val os = fallbackSocket.outputStream
                os.write(finalBytes)
                os.flush()
                delay(400)
                fallbackSocket.close()

                return@withContext PosPrintResult(
                    isSuccess = true,
                    message = "Printed successfully via Bluetooth (Channel 1) to $devName!",
                    methodUsed = "Bluetooth RFCOMM ($devName)",
                    isHardwarePrint = true
                )
            } catch (e2: Exception) {
                Log.e(tag, "Bluetooth print failed completely on $devName: ${e2.message}", e2)
                return@withContext PosPrintResult(
                    isSuccess = false,
                    message = "Bluetooth connection to $devName failed (${e2.message ?: e.message}). Ensure printer has paper and is ready.",
                    methodUsed = "Bluetooth SPP",
                    isHardwarePrint = false
                )
            }
        }
    }

    // -------------------------------------------------------------
    // Strategy 5: Internal USB Host Hardware Printer
    // -------------------------------------------------------------
    private fun tryPrintUsbHost(escPosBytes: ByteArray): PosPrintResult? {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        val usbPrinter = findUsbPrinterDevice(usbManager) ?: return null

        Log.i(tag, "Attempting USB print to ${usbPrinter.deviceName}...")
        var connection: UsbDeviceConnection? = null
        var usbInterface: UsbInterface? = null
        try {
            if (!usbManager.hasPermission(usbPrinter)) {
                Log.d(tag, "No permission for USB printer ${usbPrinter.deviceName}")
                return PosPrintResult(
                    isSuccess = false,
                    message = "USB printer detected (${usbPrinter.deviceName}) but permission not yet granted.",
                    methodUsed = "USB Host",
                    isHardwarePrint = false
                )
            }

            connection = usbManager.openDevice(usbPrinter) ?: return null

            var outEndpoint: UsbEndpoint? = null
            for (i in 0 until usbPrinter.interfaceCount) {
                val intf = usbPrinter.getInterface(i)
                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    if (ep.direction == UsbConstants.USB_DIR_OUT) {
                        outEndpoint = ep
                        usbInterface = intf
                        break
                    }
                }
                if (outEndpoint != null) break
            }

            if (outEndpoint != null && usbInterface != null) {
                connection.claimInterface(usbInterface, true)
                val chunkSize = 4096
                var offset = 0
                while (offset < escPosBytes.size) {
                    val length = (escPosBytes.size - offset).coerceAtMost(chunkSize)
                    val chunk = ByteArray(length)
                    System.arraycopy(escPosBytes, offset, chunk, 0, length)
                    val transferred = connection.bulkTransfer(outEndpoint, chunk, length, 5000)
                    if (transferred < 0) {
                        Log.e(tag, "USB bulkTransfer failed: $transferred")
                        return null
                    }
                    offset += length
                }
                return PosPrintResult(
                    isSuccess = true,
                    message = "Printed directly via internal USB Thermal Printer (${usbPrinter.deviceName})!",
                    methodUsed = "Internal USB POS Printer",
                    isHardwarePrint = true
                )
            }
        } catch (e: Exception) {
            Log.e(tag, "USB print exception: ${e.message}", e)
        } finally {
            try {
                if (usbInterface != null) connection?.releaseInterface(usbInterface)
                connection?.close()
            } catch (ignored: Exception) {}
        }
        return null
    }

    private fun findUsbPrinterDevice(usbManager: UsbManager): UsbDevice? {
        val deviceList = usbManager.deviceList
        for ((_, device) in deviceList) {
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) {
                    return device
                }
                if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                    intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA ||
                    intf.interfaceClass == 255
                ) {
                    return device
                }
            }
        }
        return null
    }

    // -------------------------------------------------------------
    // Strategy 6: Linux Direct Character Device Node
    // -------------------------------------------------------------
    private fun tryPrintSerialDevice(escPosBytes: ByteArray): PosPrintResult? {
        val candidates = listOf(
            "/dev/ttyS0", "/dev/ttyS1", "/dev/ttyS2", "/dev/ttyS3",
            "/dev/ttyMT0", "/dev/ttyMT1", "/dev/ttyMT2",
            "/dev/usb/lp0", "/dev/usb/lp1", "/dev/printer0"
        )
        for (path in candidates) {
            try {
                val f = File(path)
                if (f.exists() && f.canWrite()) {
                    FileOutputStream(f).use { fos ->
                        fos.write(escPosBytes)
                        fos.flush()
                    }
                    return PosPrintResult(
                        isSuccess = true,
                        message = "Sent directly to internal POS character node (${f.name})!",
                        methodUsed = "Hardware Direct Serial Port (${f.name})",
                        isHardwarePrint = true
                    )
                }
            } catch (ignored: Exception) {}
        }
        return null
    }

    // -------------------------------------------------------------
    // Strategy 7: System Broadcast Intents
    // -------------------------------------------------------------
    private fun tryBroadcastPrint(escPosBytes: ByteArray, text: String): Boolean {
        val actions = listOf(
            "android.intent.action.PRINT_DATA",
            "com.kolon.pos.action.PRINT",
            "com.iposprinter.action.PRINT_DATA",
            "action.print.data"
        )
        var anyDispatched = false
        for (act in actions) {
            try {
                val intent = Intent(act).apply {
                    putExtra("data", escPosBytes)
                    putExtra("bytes", escPosBytes)
                    putExtra("content", text)
                    putExtra("text", text)
                }
                context.sendBroadcast(intent)
                anyDispatched = true
            } catch (ignored: Exception) {}
        }
        return anyDispatched
    }

    // -------------------------------------------------------------
    // Android PrintManager Integration (Native Print Spooler)
    // -------------------------------------------------------------
    fun printReceiptViaSystem(activity: Activity, bitmap: Bitmap, jobName: String = "Manifest_Receipt") {
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val printAdapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val pdfDocument = PdfDocument()
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    pdfDocument.finishPage(page)

                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdfDocument.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    pdfDocument.close()
                }
            }
        }

        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A6)
            .setResolution(PrintAttributes.Resolution("thermal", "Thermal", 203, 203))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printManager.print(jobName, printAdapter, attributes)
    }

    fun unbind() {
        try {
            if (isNyxBound) {
                context.unbindService(nyxConnection)
                isNyxBound = false
            }
        } catch (ignored: Exception) {}

        try {
            if (isWoyouBound) {
                context.unbindService(sunmiConnection)
                isWoyouBound = false
            }
        } catch (ignored: Exception) {}

        try {
            if (isIposBound) {
                context.unbindService(iposConnection)
                isIposBound = false
            }
        } catch (ignored: Exception) {}

        try {
            if (isGenericVendorBound) {
                context.unbindService(genericVendorConnection)
                isGenericVendorBound = false
            }
        } catch (ignored: Exception) {}
    }
}
