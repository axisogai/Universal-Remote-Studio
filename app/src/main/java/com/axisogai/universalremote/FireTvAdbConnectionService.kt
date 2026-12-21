package com.axisogai.universalremote

import android.content.Context
import java.io.Closeable

/**
 * Application boundary for the optional Fire TV ADB transport.
 *
 * The RSA key pair stays inside this adapter: callers select a discovered target and receive
 * only a handshake-complete connection. No shell channel or arbitrary command API is exposed.
 * Call connect from a worker/IO dispatcher; closing the returned connection disconnects it.
 */
internal class FireTvAdbConnectionService(context: Context) {
    private val identityStore = FireTvAdbIdentityStore(context.applicationContext)

    fun connect(selectedTarget: FireTvAdbTarget): FireTvAdbConnection {
        val identity = identityStore.getOrCreateKeyPair()
        return FireTvAdbTcpClient.connect(selectedTarget, identity)
    }

    fun forgetIdentity() {
        identityStore.forgetIdentity()
    }
}
