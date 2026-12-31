package com.capybara.animes

import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts

/** o painel admin é o mesmo do site: abre o site aqui dentro e chama o painel (igual Shift+B) */
class AdminActivity : ComponentActivity() {
    private var picking: ValueCallback<Array<Uri>>? = null
    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        picking?.onReceiveValue(if (uri == null) emptyArray() else arrayOf(uri))
        picking = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.setBackgroundColor(android.graphics.Color.parseColor("#111111"))
        var opened = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (opened) return
                opened = true
                view.postDelayed({
                    view.evaluateJavascript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'B',shiftKey:true,bubbles:true}))", null)
                }, 800)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            // pra escolher arquivo de legenda
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                picking?.onReceiveValue(emptyArray())
                picking = callback
                picker.launch("*/*")
                return true
            }
        }
        setContentView(web)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })
        web.loadUrl("https://capybara-mobile.vercel.app/")
    }
}
