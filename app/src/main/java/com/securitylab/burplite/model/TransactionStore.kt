package com.securitylab.burplite.model

import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList

/**
 * مخزن بسيط في الذاكرة لكل المعاملات التي يعترضها البروكسي.
 * يُستخدم من خيط الشبكة (proxy thread) ومن واجهة المستخدم (UI thread) معًا.
 */
object TransactionStore {

    private val mainHandler = Handler(Looper.getMainLooper())
    val transactions = CopyOnWriteArrayList<HttpTransaction>()

    interface Listener {
        fun onTransactionsChanged()
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    fun addListener(l: Listener) {
        listeners.add(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun add(tx: HttpTransaction) {
        transactions.add(0, tx)
        notifyChanged()
    }

    fun update(tx: HttpTransaction) {
        notifyChanged()
    }

    fun clear() {
        transactions.clear()
        notifyChanged()
    }

    private fun notifyChanged() {
        mainHandler.post {
            listeners.forEach { it.onTransactionsChanged() }
        }
    }

    // حالة البروكسي: تشغيل/إيقاف + وضع الاعتراض اليدوي
    @Volatile var isRunning: Boolean = false
    @Volatile var interceptEnabled: Boolean = false
    var listenPort: Int = 8080
}
