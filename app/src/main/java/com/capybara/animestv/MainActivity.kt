
package com.capybara.animestv

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.ServiceWorkerController
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private lateinit var webView: WebView

    private var cleanupAttempted = false
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    companion object {
        private const val BASE_URL =
            "https://capybara-animes-pwa-corrigido.vercel.app/"

        private const val CLEANUP_SCRIPT = """
            (async function() {
                try {
                    if ('serviceWorker' in navigator) {
                        const registrations =
                            await navigator.serviceWorker.getRegistrations();

                        await Promise.all(
                            registrations.map(reg => reg.unregister())
                        );
                    }

                    if ('caches' in window) {
                        const keys = await caches.keys();

                        await Promise.all(
                            keys.map(key => caches.delete(key))
                        );
                    }
                } catch (e) {
                    console.error('Capybara cleanup:', e);
                }

                window.location.replace(
                    'https://capybara-animes-pwa-corrigido.vercel.app/'
                );
            })();
        """
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemUI()

        if (android.os.Build.VERSION.SDK_INT >=
            android.os.Build.VERSION_CODES.N
        ) {
            ServiceWorkerController.getInstance()
                .serviceWorkerWebSettings.cacheMode =
                WebSettings.LOAD_NO_CACHE
        }

        webView = WebView(this)
        setContentView(webView)

        val settings = webView.settings

        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_NO_CACHE

        // Remove o identificador de Android WebView do User-Agent.
        settings.userAgentString = settings.userAgentString
            .replace("; wv", "")
            .replace("Version/4.0 ", "")

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance()
            .setAcceptThirdPartyCookies(webView, true)

        webView.clearCache(true)
        webView.clearHistory()
        WebStorage.getInstance().deleteAllData()

        webView.webViewClient = object : WebViewClient() {

            override fun onPageFinished(
                view: WebView,
                url: String
            ) {
                super.onPageFinished(view, url)

                if (!cleanupAttempted && url.startsWith(BASE_URL)) {
                    cleanupAttempted = true
                    view.evaluateJavascript(CLEANUP_SCRIPT, null)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {

            override fun onShowCustomView(
                view: View,
                callback: CustomViewCallback
            ) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }

                customView = view
                customViewCallback = callback

                webView.visibility = View.GONE

                addContentView(
                    view,
                    android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )

                hideSystemUI()
            }

            override fun onHideCustomView() {
                closeCustomView()
            }
        }

        webView.loadUrl(BASE_URL)
    }

    private fun closeCustomView() {
        customView?.let {
            (it.parent as? android.view.ViewGroup)?.removeView(it)
        }

        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null

        webView.visibility = View.VISIBLE
        hideSystemUI()
    }

    private fun hideSystemUI() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        )
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (customView != null) {
            closeCustomView()
        } else if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        webView.resumeTimers()
        hideSystemUI()
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
