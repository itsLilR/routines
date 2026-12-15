package dev.lilrajoo.routines.earbuds

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/** Switches the listening mode of paired Sony headphones, the way Sony's own app does. */
object SonyEarbuds {
    private const val TAG = "SonyEarbuds"
    private val UUID_V1: UUID = UUID.fromString("96CC203E-5068-46ad-B32D-E316F5E069BA")
    private val UUID_V2: UUID = UUID.fromString("956C7B26-D49A-4BA8-B03F-B17D393CB6E2")
    private val NAME = Regex("(WF|WH)-1000X|LinkBuds|WF-C|WH-CH", RegexOption.IGNORE_CASE)

    /** True for the names of Sony headphones this can talk to. */
    fun looksLikeSony(name: String?): Boolean = name != null && NAME.containsMatchIn(name)

    fun hasPermission(context: Context) =
        context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    suspend fun setMode(context: Context, mode: EarbudMode): EarbudResult = withContext(Dispatchers.IO) {
        try {
            run(context, mode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Log.w(TAG, "Bluetooth permission problem", e)
            EarbudResult.Failed("Android blocked Bluetooth access (${e.message}). Allow Nearby devices for Routines in the app settings.")
        } catch (e: IOException) {
            Log.w(TAG, "Bluetooth connection failed", e)
            EarbudResult.Failed("Couldn't reach the earbuds. Are they in your ears and connected? If the Sony app is open, close it.")
        } catch (e: Exception) {
            Log.e(TAG, "Switching earbud mode failed", e)
            EarbudResult.Failed("Failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun run(context: Context, mode: EarbudMode): EarbudResult {
        if (!hasPermission(context)) return EarbudResult.Failed("Allow Nearby devices for Routines first.")
        val adapter: BluetoothAdapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return EarbudResult.Failed("This phone has no Bluetooth.")
        if (!adapter.isEnabled) return EarbudResult.Failed("Bluetooth is off.")
        val device = adapter.bondedDevices.firstOrNull { looksLikeSony(it.name) }
            ?: return EarbudResult.Failed("No paired Sony earbuds found.")
        val socket = connect(adapter, device)
        try {
            val transport = SocketTransport(socket)
            return SonySession(transport).setMode(mode)
        } finally {
            try { socket.close() } catch (_: IOException) {}
        }
    }

    /** Tries the newer service id first (or the only one the device advertises), then the other. */
    @SuppressLint("MissingPermission")
    private fun connect(adapter: BluetoothAdapter, device: BluetoothDevice): BluetoothSocket {
        // No cancelDiscovery() here: it needs the Bluetooth scan permission, and we never start a scan.
        val advertised = device.uuids?.map { it.uuid }.orEmpty()
        val candidates = listOf(UUID_V2, UUID_V1).let { all ->
            val known = all.filter { it in advertised }
            if (known.isEmpty()) all else known
        }
        var last: IOException? = null
        for (uuid in candidates) {
            val socket = device.createRfcommSocketToServiceRecord(uuid)
            try {
                socket.connect()
                return socket
            } catch (e: IOException) {
                last = e
                try { socket.close() } catch (_: IOException) {}
            }
        }
        throw last ?: IOException("No service to connect to")
    }

    /** Sockets can't time out reads, so poll for bytes until the deadline. */
    private class SocketTransport(private val socket: BluetoothSocket) : SonyTransport {
        override fun write(bytes: ByteArray) {
            socket.outputStream.write(bytes)
            socket.outputStream.flush()
        }

        override fun read(timeoutMs: Long): ByteArray? {
            val input = socket.inputStream
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val n = input.available()
                if (n > 0) return ByteArray(n).also { input.read(it) }
                Thread.sleep(20)
            }
            return null
        }
    }
}
