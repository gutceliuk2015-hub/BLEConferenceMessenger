package com.chipco.confmessenger.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.util.Log

/**
 * Advertises this device over BLE and runs the GATT server side of the
 * protocol: accepts incoming handshake public keys and encrypted message
 * writes from any peer that connects, and can push data back out via
 * notifications.
 *
 * Kept deliberately dumb: it has no idea what encryption is happening,
 * it just moves bytes. All crypto lives in CryptoManager, wired up by
 * BleConnectionManager. This separation means the radio layer can be
 * swapped or extended (e.g. adding a mesh/relay mode) without touching
 * the security logic.
 */
@SuppressLint("MissingPermission") // caller is required to have checked runtime permissions first
class BlePeripheral(
    private val context: Context,
    private val displayName: String,
    private val onHandshakeReceived: (deviceAddress: String, publicKeyBytes: ByteArray) -> Unit,
    private val onMessageReceived: (deviceAddress: String, payload: ByteArray) -> Unit,
    private val onDeviceConnected: (deviceAddress: String) -> Unit,
    private val onDeviceDisconnected: (deviceAddress: String) -> Unit
) {
    private val TAG = "BlePeripheral"

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter = bluetoothManager.adapter

    private var gattServer: BluetoothGattServer? = null
    private var handshakeCharacteristic: BluetoothGattCharacteristic? = null
    private var messageCharacteristic: BluetoothGattCharacteristic? = null

    private val connectedDevices = mutableMapOf<String, BluetoothDevice>()

    fun start() {
        setupGattServer()
        startAdvertising()
    }

    fun stop() {
        try {
            adapter.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
        } catch (e: Exception) {
            Log.w(TAG, "stopAdvertising failed: ${e.message}")
        }
        gattServer?.close()
        gattServer = null
    }

    private fun setupGattServer() {
        val service = BluetoothGattService(BleConstants.SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)

        handshakeCharacteristic = BluetoothGattCharacteristic(
            BleConstants.HANDSHAKE_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ
        )

        messageCharacteristic = BluetoothGattCharacteristic(
            BleConstants.MESSAGE_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_WRITE
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    BleConstants.CCCD_UUID,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
                )
            )
        }

        service.addCharacteristic(handshakeCharacteristic)
        service.addCharacteristic(messageCharacteristic)

        gattServer = bluetoothManager.openGattServer(context, gattServerCallback)
        gattServer?.addService(service)
    }

    private fun startAdvertising() {
        val advertiser = adapter.bluetoothLeAdvertiser ?: run {
            Log.e(TAG, "BLE advertising not supported on this device")
            return
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false) // name is exchanged post-connect to keep the advertisement compact
            .addServiceUuid(android.os.ParcelUuid(BleConstants.SERVICE_UUID))
            .build()

        advertiser.startAdvertising(settings, data, advertiseCallback)
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            Log.e(TAG, "Advertising failed to start: $errorCode")
        }
    }

    /** Sends an outbound encrypted payload to a specific connected peer via notification. */
    fun sendToPeer(deviceAddress: String, payload: ByteArray): Boolean {
        val device = connectedDevices[deviceAddress] ?: return false
        val characteristic = messageCharacteristic ?: return false
        characteristic.value = payload
        return gattServer?.notifyCharacteristicChanged(device, characteristic, false) ?: false
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevices[device.address] = device
                    onDeviceConnected(device.address)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connectedDevices.remove(device.address)
                    onDeviceDisconnected(device.address)
                }
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            when (characteristic.uuid) {
                BleConstants.HANDSHAKE_CHARACTERISTIC_UUID -> onHandshakeReceived(device.address, value)
                BleConstants.MESSAGE_CHARACTERISTIC_UUID -> onMessageReceived(device.address, value)
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray
        ) {
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
        }
    }
}
