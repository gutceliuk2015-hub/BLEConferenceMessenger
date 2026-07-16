package com.chipco.confmessenger.data

/** A nearby device discovered (or connected) over BLE. */
data class Peer(
    val deviceAddress: String,
    val displayName: String,
    val isConnected: Boolean = false,
    val isSecured: Boolean = false, // true once the ECDH handshake has completed
    val rssi: Int? = null
)

/** A single chat message, already decrypted, ready for display. */
data class ChatMessage(
    val id: String,
    val peerAddress: String,
    val text: String,
    val isFromMe: Boolean,
    val timestampMillis: Long,
    val verified: Boolean // true = decrypted/authenticated successfully via AES-GCM tag
)
