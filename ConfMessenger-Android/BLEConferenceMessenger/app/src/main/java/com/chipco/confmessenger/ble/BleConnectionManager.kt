package com.chipco.confmessenger.ble

import android.content.Context
import com.chipco.confmessenger.crypto.CryptoManager
import com.chipco.confmessenger.data.ChatMessage
import com.chipco.confmessenger.data.Peer
import java.util.UUID
import javax.crypto.AEADBadTagException

/**
 * The single object the UI talks to. Owns one CryptoManager per connected
 * peer address (each pairing gets its own independent session key - a
 * compromise of one conversation doesn't expose any other), and wires
 * BLE events to encryption/decryption calls.
 */
class BleConnectionManager(
    context: Context,
    displayName: String,
    private val onPeerListChanged: (List<Peer>) -> Unit,
    private val onMessage: (ChatMessage) -> Unit
) {
    private val peers = mutableMapOf<String, Peer>()
    private val cryptoSessions = mutableMapOf<String, CryptoManager>()
    private val myKeyPairs = mutableMapOf<String, CryptoManager>() // keyed by address, holds our side too

    private val peripheral = BlePeripheral(
        context = context,
        displayName = displayName,
        onHandshakeReceived = { address, pubKey -> handleIncomingHandshake(address, pubKey) },
        onMessageReceived = { address, payload -> handleIncomingMessage(address, payload) },
        onDeviceConnected = { address -> markConnected(address) },
        onDeviceDisconnected = { address -> markDisconnected(address) }
    )

    private val central = BleCentral(
        context = context,
        onPeerDiscovered = { address, rssi -> handleDiscovered(address, rssi) },
        onConnected = { address -> onCentralConnected(address) },
        onDisconnected = { address -> markDisconnected(address) },
        onNotified = { address, payload -> handleIncomingMessage(address, payload) }
    )

    fun start() {
        peripheral.start()
        central.startScanning()
    }

    fun stop() {
        peripheral.stop()
        central.stopScanning()
    }

    private fun handleDiscovered(address: String, rssi: Int) {
        val existing = peers[address]
        peers[address] = existing?.copy(rssi = rssi) ?: Peer(deviceAddress = address, displayName = "Nearby device", rssi = rssi)
        publishPeers()
    }

    /** Called by the UI when the user taps a discovered peer to connect. */
    fun connectToPeer(address: String) {
        central.connectTo(address)
    }

    private fun onCentralConnected(address: String) {
        markConnected(address)
        // Initiate the handshake as the connecting side.
        val crypto = cryptoSessions.getOrPut(address) { CryptoManager().also { it.generateKeyPair() } }
        central.sendHandshake(address, crypto.getPublicKeyBytes())
    }

    private fun handleIncomingHandshake(address: String, peerPublicKey: ByteArray) {
        val crypto = cryptoSessions.getOrPut(address) { CryptoManager().also { it.generateKeyPair() } }
        crypto.completeHandshake(peerPublicKey)

        // Reply with our own public key over the peripheral side if we haven't already
        // (covers the case where the peer connected to us, rather than us to them).
        peripheral.sendToPeer(address, crypto.getPublicKeyBytes())

        peers[address] = peers[address]?.copy(isSecured = true)
            ?: Peer(deviceAddress = address, displayName = "Nearby device", isConnected = true, isSecured = true)
        publishPeers()
    }

    /** Called by the UI to send a chat message to a specific, already-secured peer. */
    fun sendMessage(address: String, text: String): Boolean {
        val crypto = cryptoSessions[address] ?: return false
        if (!crypto.hasSessionKey()) return false

        val payload = crypto.encryptMessage(text.toByteArray(Charsets.UTF_8))
        val sent = central.sendMessage(address, payload) || peripheral.sendToPeer(address, payload)

        if (sent) {
            onMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    peerAddress = address,
                    text = text,
                    isFromMe = true,
                    timestampMillis = System.currentTimeMillis(),
                    verified = true
                )
            )
        }
        return sent
    }

    private fun handleIncomingMessage(address: String, payload: ByteArray) {
        val crypto = cryptoSessions[address] ?: return
        try {
            val plaintext = crypto.decryptMessage(payload)
            onMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    peerAddress = address,
                    text = String(plaintext, Charsets.UTF_8),
                    isFromMe = false,
                    timestampMillis = System.currentTimeMillis(),
                    verified = true
                )
            )
        } catch (e: AEADBadTagException) {
            // Authentication failed: the payload was altered or came from an
            // unexpected source. Surface it as an unverified/dropped message
            // rather than displaying possibly-tampered text.
            onMessage(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    peerAddress = address,
                    text = "[message could not be verified and was discarded]",
                    isFromMe = false,
                    timestampMillis = System.currentTimeMillis(),
                    verified = false
                )
            )
        }
    }

    private fun markConnected(address: String) {
        peers[address] = peers[address]?.copy(isConnected = true)
            ?: Peer(deviceAddress = address, displayName = "Nearby device", isConnected = true)
        publishPeers()
    }

    private fun markDisconnected(address: String) {
        peers[address] = peers[address]?.copy(isConnected = false, isSecured = false)
            ?: return
        cryptoSessions[address]?.clearSession()
        cryptoSessions.remove(address)
        publishPeers()
    }

    private fun publishPeers() {
        onPeerListChanged(peers.values.toList())
    }
}
