package com.omako.asmr.core.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.omako.asmr.core.config.ConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

object PinHasher {
    private const val SALT = "OMAKO_PIN_V1:"

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((SALT + pin).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank() || pin.length != 4) return false
        return hashPin(pin) == storedHash
    }
}

@Singleton
class AppLockManager @Inject constructor(
    private val configRepository: ConfigRepository
) : DefaultLifecycleObserver {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    var onLockTriggered: (() -> Unit)? = null

    fun init() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch {
            val cfg = configRepository.current()
            if (cfg.pinHash.isNotBlank()) {
                _isLocked.value = true
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        scope.launch {
            val cfg = configRepository.current()
            if (cfg.pinHash.isNotBlank() && cfg.autoLockOnBackground) {
                _isLocked.value = true
                if (cfg.pauseOnLock) {
                    onLockTriggered?.invoke()
                }
            }
        }
    }

    suspend fun unlock(pin: String): Boolean {
        val cfg = configRepository.current()
        return if (PinHasher.verifyPin(pin, cfg.pinHash)) {
            _isLocked.value = false
            true
        } else {
            false
        }
    }

    suspend fun setPin(pin: String) {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be 4 digits" }
        configRepository.update { it.copy(pinHash = PinHasher.hashPin(pin)) }
        _isLocked.value = false
    }

    suspend fun clearPin() {
        configRepository.update { it.copy(pinHash = "") }
        _isLocked.value = false
    }

    fun lockNow() {
        scope.launch {
            val cfg = configRepository.current()
            if (cfg.pinHash.isNotBlank()) {
                _isLocked.value = true
                if (cfg.pauseOnLock) {
                    onLockTriggered?.invoke()
                }
            }
        }
    }
}
