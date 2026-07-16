package com.chipco.confmessenger.ble

import java.util.UUID

/**
 * All UUIDs are randomly generated for this app. In a real deployment, the
 * hosting company would mint its own 128-bit UUIDs so the booth's chips
 * only respond to / are discoverable by the official conference app,
 * and so the traffic can't be trivially confused with unrelated BLE gear
 * on a noisy show floor.
 */
object BleConstants {
    val SERVICE_UUID: UUID = UUID.fromString("6f2a1b10-0001-4a6e-9c3d-9e6f1c8b7a01")

    // Peer sends its X25519 public key + display name here during handshake.
    val HANDSHAKE_CHARACTERISTIC_UUID: UUID = UUID.fromString("6f2a1b10-0002-4a6e-9c3d-9e6f1c8b7a01")

    // Encrypted chat payloads (ciphertext + nonce + tag) flow through here.
    val MESSAGE_CHARACTERISTIC_UUID: UUID = UUID.fromString("6f2a1b10-0003-4a6e-9c3d-9e6f1c8b7a01")

    // Standard Client Characteristic Configuration Descriptor, needed to enable notifications.
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val GATT_MTU = 247 // negotiated MTU; payloads are chunked above this
}
