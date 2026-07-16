package com.chipco.confmessenger.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.chipco.confmessenger.ble.BleConnectionManager
import com.chipco.confmessenger.data.ChatMessage
import com.chipco.confmessenger.data.Peer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Booth branding: change this to the exhibiting company's name/chip
 * line. It's shown in the app header and can be surfaced in the
 * handshake payload if you want peers to see who they connected to.
 */
const val BOOTH_DISPLAY_NAME = "ChipCo Labs — Booth 42"

class MessengerViewModel(application: Application) : AndroidViewModel(application) {

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val connectionManager = BleConnectionManager(
        context = application.applicationContext,
        displayName = BOOTH_DISPLAY_NAME,
        onPeerListChanged = { updated -> _peers.value = updated },
        onMessage = { message -> _messages.value = _messages.value + message }
    )

    /** Call once runtime Bluetooth permissions have been granted. */
    fun startMessenger() {
        connectionManager.start()
    }

    override fun onCleared() {
        super.onCleared()
        connectionManager.stop()
    }

    fun connectToPeer(address: String) {
        viewModelScope.launch { connectionManager.connectToPeer(address) }
    }

    fun sendMessage(peerAddress: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { connectionManager.sendMessage(peerAddress, text) }
    }

    fun messagesFor(peerAddress: String): List<ChatMessage> =
        _messages.value.filter { it.peerAddress == peerAddress }
}
