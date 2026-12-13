package com.securitylab.burplite.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.securitylab.burplite.R
import com.securitylab.burplite.model.TransactionStore
import com.securitylab.burplite.net.ProxyService
import java.util.concurrent.Executor

/**
 * متصفّح داخلي: كل حركته (HTTP و HTTPS) تمرّ تلقائيًا عبر بروكسي BurpLite
 * دون الحاجة لتغيير إعدادات شبكة الهاتف يدويًا. مناسب لاختبار تطبيقات الويب
 * الخاصة بك مباشرة من نفس الجهاز.
 */
class BrowserFragment : Fragment(R.layout.fragment_browser) {

    private val immediateExecutor = Executor { it.run() }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val webView = view.findViewById<WebView>(R.id.webView)
        val etUrl = view.findViewById<EditText>(R.id.etUrl)
        val btnGo = view.findViewById<Button>(R.id.btnGo)
        val tvStatus = view.findViewById<TextView>(R.id.tvProxyStatus)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.webViewClient = WebViewClient()

        fun ensureProxyRunning() {
            if (!TransactionStore.isRunning) {
                val intent = Intent(requireContext(), ProxyService::class.java)
                intent.putExtra("port", TransactionStore.listenPort)
                requireContext().startForegroundService(intent)
            }
        }

        fun applyProxyOverride() {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                tvStatus.text = "⚠️ جهازك لا يدعم توجيه WebView عبر بروكسي برمجيًا — استخدم إعدادات Wi-Fi اليدوية بدلًا من هذا التبويب."
                return
            }
            val config = ProxyConfig.Builder()
                .addProxyRule("127.0.0.1:${TransactionStore.listenPort}")
                .build()
            ProxyController.getInstance().setProxyOverride(config, immediateExecutor) {
                tvStatus.text = "يعمل عبر بروكسي BurpLite (127.0.0.1:${TransactionStore.listenPort})"
            }
        }

        fun load(url: String) {
            ensureProxyRunning()
            applyProxyOverride()
            val finalUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            view.postDelayed({ webView.loadUrl(finalUrl) }, 400) // مهلة بسيطة ليبدأ البروكسي
        }

        btnGo.setOnClickListener {
            val url = etUrl.text.toString().trim()
            if (url.isNotEmpty()) load(url)
        }

        ensureProxyRunning()
        applyProxyOverride()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // نزيل تجاوز البروكسي حتى لا يؤثر على WebViews أخرى في التطبيق
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(immediateExecutor) {}
        }
    }
}
