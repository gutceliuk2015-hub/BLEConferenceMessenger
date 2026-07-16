package com.chipco.confmessenger.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.ParcelUuid
import android.util.Log

/**
 * Scans for other ConfMessenger devices advertising BleConstants.SERVICE_UUID
 * and, once the user chooses one from the peer list, opens a GATT client
 * connection to it, discovers the two characteristics, and does the
 * handshake write + subsequent message writes.
 *
 * As with BlePeripheral, this class only moves bytes - CryptoManager
 * decides what those bytes mean.
 */
@SuppressLint("MissingPermission")
class BleCentral(
    private val context: Context,
    private val onPeerDiscovered: (address: String, rssi: Int) -> Unit,
    private val onConnected: (address: String) -> Unit,
    private val onDisconnected: (address: String) -> Unit,
    private val onNotified: (address: String, payload: ByteArray) -> Unit
) {
    private val TAG = "BleCentral"
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter = bluetoothManager.adapter
    private var scanner: BluetoothLeScanner? = null

    private val gattConnections = mutableMapOf<String, BluetoothGatt>()
    private val handshakeChars = mutableMapOf<String, BluetoothGattCharacteristic>()
    private val messageChars = mutableMapOf<String, BluetoothGattCharacteristic>()

    fun startScanning() {
        scanner = adapter.bluetoothLeScanner
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(BleConstants.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner?.startScan(listOf(filter), settings, scanCallback)
    }

    fun stopScanning() {
        try {
            scanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            Log.w(TAG, "stopScan failed: ${e.message}")
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            onPeerDiscovered(result.device.address, result.rssi)
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Scan failed: $errorCode")
        }
    }

    /** Opens a GATT client connection to a discovered peer's MAC address. */
    fun connectTo(address: String) {
        val device = adapter.getRemoteDevice(address)
        val gatt = device.connectGatt(context, false, gattCallback)
        gattConnections[address] = gatt
    }

    fun disconnectFrom(address: String) {
        gattConnections[address]?.disconnect()
        gattConnections[address]?.close()
        gattConnections.remove(address)
        handshakeChars.remove(address)
        messageChars.remove(address)
    }

    /** Writes our public key to the peer's handshake characteristic. */
    fun sendHandshake(address: String, publicKeyBytes: ByteArray): Boolean {
        val gatt = gattConnections[address] ?: return false
        val char = handshakeChars[address] ?: return false
        char.value = publicKeyBytes
        return gatt.writeCharacteristic(char)
    }

    /** Writes an encrypted message payload to the peer's message characteristic. */
    fun sendMessage(address: String, payload: ByteArray): Boolean {
        val gatt = gattConnections[address] ?: return false
        val char = messageChars[address] ?: return false
        char.value = payload
        return gatt.writeCharacteristic(char)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device.address
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    gatt.requestMtu(BleConstants.GATT_MTU)
                    gatt.discoverServices()
                    onConnected(address)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    onDisconnected(address)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(BleConstants.SERVICE_UUID) ?: return
            val address = gatt.device.address

            service.getCharacteristic(BleConstants.HANDSHAKE_CHARACTERISTIC_UUID)?.let {
                handshakeChars[address] = it
            }
            service.getCharacteristic(BleConstants.MESSAGE_CHARACTERISTIC_UUID)?.let { msgChar ->
                messageChars[address] = msgChar
                // Subscribe to notifications so we receive the peer's replies.
                gatt.setCharacteristicNotification(msgChar, true)
                msgChar.getDescriptor(BleConstants.CCCD_UUID)?.let { descriptor ->
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(descriptor)
                }
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (characteristic.uuid == BleConstants.MESSAGE_CHARACTERISTIC_UUID) {
                onNotified(gatt.device.address, characteristic.value)
            }
        }
    }
}
