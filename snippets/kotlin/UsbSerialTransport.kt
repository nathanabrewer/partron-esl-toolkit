package com.example.esl.serial

import android.app.PendingIntent
import android.content.*
import android.hardware.usb.UsbManager
import android.os.Build
import com.hoho.android.usbserial.driver.*
import com.hoho.android.usbserial.util.SerialInputOutputManager

/** One USB-serial connection: permission -> open -> background read thread. */
class UsbSerialTransport(private val context: Context, private val tag: String) {

    companion object {
        private const val ACTION_USB_PERMISSION = "com.example.esl.USB_PERMISSION"
        /** Augment the default prober with bridges/scanners you actually use. */
        private fun customProber() = UsbSerialProber(ProbeTable().apply {
            addProduct(0x1a86, 0x55d2, Ch34xSerialDriver::class.java) // WCH CH343
            addProduct(0x1a86, 0x7523, Ch34xSerialDriver::class.java) // WCH CH340
            addProduct(0x1eab, 0x1a06, CdcAcmSerialDriver::class.java) // CDC scanner
        })
    }

    private val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var port: UsbSerialPort? = null
    private var io: SerialInputOutputManager? = null
    @Volatile var isOpen = false; private set

    fun listDrivers(): List<UsbSerialDriver> {
        val byId = LinkedHashMap<Int, UsbSerialDriver>()
        for (d in UsbSerialProber.getDefaultProber().findAllDrivers(usb) +
                 customProber().findAllDrivers(usb)) byId[d.device.deviceId] = d
        return byId.values.toList()
    }

    fun findDriver(vid: Int, pid: Int? = null) = listDrivers().firstOrNull {
        it.device.vendorId == vid && (pid == null || it.device.productId == pid)
    }

    /**
     * @param toggleControlLines assert DTR/RTS on open. CDC scanners gate TX
     *  until asserted (pass true); some bridge chips treat DTR as a reset line
     *  and re-enumerate in a loop (pass false).
     */
    fun open(
        driver: UsbSerialDriver, baud: Int, dataBits: Int, stopBits: Int, parity: Int,
        toggleControlLines: Boolean = true,
        onData: (ByteArray) -> Unit, onError: (Exception) -> Unit,
        onReady: (Boolean, String?) -> Unit,
    ) {
        val device = driver.device
        if (usb.hasPermission(device)) {
            doOpen(driver, baud, dataBits, stopBits, parity, toggleControlLines, onData, onError, onReady)
            return
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.action != ACTION_USB_PERMISSION) return
                context.unregisterReceiver(this)
                if (i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
                    doOpen(driver, baud, dataBits, stopBits, parity, toggleControlLines, onData, onError, onReady)
                else onReady(false, "usb_permission_denied")
            }
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        // Unique request code PER DEVICE: two peripherals requesting permission
        // at once must not reuse one PendingIntent, or grants get mis-routed.
        val pi = PendingIntent.getBroadcast(context, device.deviceId,
            Intent(ACTION_USB_PERMISSION).setPackage(context.packageName), flags)
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") context.registerReceiver(receiver, filter)
        usb.requestPermission(device, pi)
    }

    private fun doOpen(
        driver: UsbSerialDriver, baud: Int, dataBits: Int, stopBits: Int, parity: Int,
        toggleControlLines: Boolean, onData: (ByteArray) -> Unit, onError: (Exception) -> Unit,
        onReady: (Boolean, String?) -> Unit,
    ) {
        try {
            val conn = usb.openDevice(driver.device) ?: return onReady(false, "open_device_failed")
            val p = driver.ports[0]
            p.open(conn); p.setParameters(baud, dataBits, stopBits, parity)
            if (toggleControlLines) try { p.dtr = true; p.rts = true } catch (_: Exception) {}
            port = p
            io = SerialInputOutputManager(p, object : SerialInputOutputManager.Listener {
                override fun onNewData(data: ByteArray) = onData(data)
                override fun onRunError(e: Exception) { isOpen = false; onError(e) }
            }).also { it.start() }
            isOpen = true; onReady(true, null)
        } catch (e: Exception) { isOpen = false; onReady(false, e.message ?: "open_error") }
    }

    fun write(bytes: ByteArray, timeoutMs: Int = 500) { try { port?.write(bytes, timeoutMs) } catch (_: Exception) {} }
    fun close() {
        isOpen = false
        try { io?.stop() } catch (_: Exception) {}; io = null
        try { port?.close() } catch (_: Exception) {}; port = null
    }
}
