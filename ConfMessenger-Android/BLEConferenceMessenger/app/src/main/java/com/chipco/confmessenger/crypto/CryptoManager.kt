package com.chipco.confmessenger.crypto

import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Security model, in plain terms:
 *
 * 1. Every app launch generates a fresh X25519 key pair (ephemeral identity).
 *    Nothing about a user's long-term identity is transmitted or stored,
 *    which matters a lot at a conference booth where devices are handled
 *    by strangers all day.
 * 2. When two devices connect over BLE, they exchange public keys once
 *    (the "handshake") and each derives the same shared secret via ECDH.
 *    That secret never goes over the air.
 * 3. HKDF-style derivation (here: SHA-256-based) turns the shared secret
 *    into a 256-bit AES key used only for this one session/pairing.
 * 4. Every message is encrypted with AES-256-GCM, which gives both
 *    confidentiality AND integrity (tamper detection) - a forged or
 *    altered BLE packet will fail to decrypt rather than silently
 *    corrupting the chat.
 * 5. A new random 12-byte nonce is generated per message so the same
 *    plaintext never produces the same ciphertext twice.
 *
 * Implementation note: X25519 here uses Bouncy Castle's *lightweight* API
 * (org.bouncycastle.crypto.*), not the JCE Provider/KeyFactory route. This
 * is a deliberate choice: it works identically on every Android version
 * from API 26 (Android 8) upward, since it doesn't depend on what the
 * device OS's built-in crypto provider happens to support - the platform
 * X25519 JCE algorithm is only guaranteed from API 33 onward, which would
 * silently break on older phones like an Android 9 device at a booth.
 * AES-GCM below still uses the standard javax.crypto path, which has been
 * reliably available since API 19.
 */
class CryptoManager {

    private var keyPair: AsymmetricCipherKeyPair? = null
    private var sharedSecretKey: SecretKeySpec? = null

    /** Generates this device's ephemeral X25519 key pair. Call once per app session. */
    fun generateKeyPair(): AsymmetricCipherKeyPair {
        val generator = X25519KeyPairGenerator()
        generator.init(X25519KeyGenerationParameters(SecureRandom()))
        val kp = generator.generateKeyPair()
        keyPair = kp
        return kp
    }

    /** Raw 32-byte public key, to be sent to the peer over the handshake characteristic. */
    fun getPublicKeyBytes(): ByteArray {
        val kp = keyPair ?: throw IllegalStateException("Call generateKeyPair() first")
        return (kp.public as X25519PublicKeyParameters).encoded
    }

    /**
     * Given the peer's raw public key bytes (received over BLE), completes the
     * ECDH agreement and derives the session's AES key. After this call,
     * encryptMessage/decryptMessage are ready to use for this peer.
     */
    fun completeHandshake(peerPublicKeyBytes: ByteArray) {
        val kp = keyPair ?: throw IllegalStateException("Call generateKeyPair() first")
        require(peerPublicKeyBytes.size == 32) { "X25519 public keys must be 32 bytes" }

        val peerPublicKey = X25519PublicKeyParameters(peerPublicKeyBytes, 0)

        val agreement = X25519Agreement()
        agreement.init(kp.private as X25519PrivateKeyParameters)
        val sharedSecret = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(peerPublicKey, sharedSecret, 0)

        // Derive a 256-bit AES key from the raw ECDH output rather than using it directly.
        sharedSecretKey = SecretKeySpec(deriveKey(sharedSecret), "AES")
    }

    /** Simple HKDF-Extract+Expand (single block) using HMAC-SHA256. */
    private fun deriveKey(ikm: ByteArray): ByteArray {
        val salt = "ConfMessenger-v1-salt".toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update("ConfMessenger-message-key".toByteArray(Charsets.UTF_8))
        mac.update(0x01)
        return mac.doFinal().copyOf(32) // 256-bit AES key
    }

    /** Encrypts [plaintext] for the currently-paired peer. Returns nonce || ciphertext || tag. */
    fun encryptMessage(plaintext: ByteArray): ByteArray {
        val key = sharedSecretKey ?: throw IllegalStateException("No completed handshake for this peer")
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        val ciphertext = cipher.doFinal(plaintext)

        return nonce + ciphertext
    }

    /** Decrypts a payload produced by [encryptMessage]. Throws if tampered or from the wrong peer. */
    fun decryptMessage(payload: ByteArray): ByteArray {
        val key = sharedSecretKey ?: throw IllegalStateException("No completed handshake for this peer")
        require(payload.size > 12) { "Payload too short to contain a nonce" }

        val nonce = payload.copyOfRange(0, 12)
        val ciphertext = payload.copyOfRange(12, payload.size)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce))
        return cipher.doFinal(ciphertext) // throws AEADBadTagException if tampered
    }

    fun hasSessionKey(): Boolean = sharedSecretKey != null

    /** Wipes the session key, e.g. on disconnect, so it can't be reused if the peer reconnects. */
    fun clearSession() {
        sharedSecretKey = null
    }
}
