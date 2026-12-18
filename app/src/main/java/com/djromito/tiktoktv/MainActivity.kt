package com.djromito.tiktoktv

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private var lastOkPressTime = 0L

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        // Mantener sesión del código QR
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            // User-Agent de escritorio para que cargue el login por QR y los atajos de teclado
            userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        }

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectTvScript()
            }
        }

        webView.loadUrl("https://www.tiktok.com/foryou")
    }

    private fun injectTvScript() {
        val js = """
            (function() {
                if (window.__tvInjected) return;
                window.__tvInjected = true;

                // Función para ir al siguiente vídeo
                window.__nextVideo = function() {
                    window.dispatchEvent(new KeyboardEvent('keydown', {
                        key: 'ArrowDown', code: 'ArrowDown', keyCode: 40, bubbles: true
                    }));
                };

                // Función para ir al vídeo anterior
                window.__prevVideo = function() {
                    window.dispatchEvent(new KeyboardEvent('keydown', {
                        key: 'ArrowUp', code: 'ArrowUp', keyCode: 38, bubbles: true
                    }));
                };

                // Función Me Gusta
                window.__likeVideo = function() {
                    const btn = document.querySelector('[data-e2e="like-icon"], [data-e2e="browse-like-icon"]');
                    if (btn) btn.click();
                };

                // Función Comentarios
                window.__toggleComments = function() {
                    const btn = document.querySelector('[data-e2e="comment-icon"], [data-e2e="browse-comment-icon"]');
                    if (btn) btn.click();
                };

                // 1. Auto-scroll al finalizar el vídeo
                setInterval(() => {
                    document.querySelectorAll('video').forEach(video => {
                        if (video.dataset.tvHooked) return;
                        video.dataset.tvHooked = 'true';
                        video.loop = false; // Desactiva bucle para que dispare 'ended'
                        video.addEventListener('ended', () => {
                            window.__nextVideo();
                        });
                    });
                }, 1500);

                // 2. Doble clic en pantalla -> Me gusta
                document.addEventListener('dblclick', () => {
                    window.__likeVideo();
                });

                // 3. Barra flotante TV (Comentarios)
                const bar = document.createElement('div');
                bar.style.cssText = 'position:fixed;bottom:24px;right:24px;z-index:99999;display:flex;gap:10px;';
                
                const cBtn = document.createElement('button');
                cBtn.textContent = '💬 Comentarios';
                cBtn.style.cssText = 'padding:10px 18px;font-size:15px;border:none;border-radius:999px;background:rgba(0,0,0,0.75);color:#fff;cursor:pointer;';
                cBtn.onclick = () => window.__toggleComments();

                bar.appendChild(cBtn);
                document.body.appendChild(bar);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    // Control con el mando del Firestick / Chromecast
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                webView.evaluateJavascript("window.__nextVideo && window.__nextVideo();", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                webView.evaluateJavascript("window.__prevVideo && window.__prevVideo();", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                val now = System.currentTimeMillis()
                if (now - lastOkPressTime < 450) {
                    // Doble pulsación rápida en OK -> Me gusta
                    webView.evaluateJavascript("window.__likeVideo && window.__likeVideo();", null)
                }
                lastOkPressTime = now
                super.onKeyDown(keyCode, event)
            }
            KeyEvent.KEYCODE_MENU -> {
                // Botón menú del mando -> Abrir/cerrar comentarios
                webView.evaluateJavascript("window.__toggleComments && window.__toggleComments();", null)
                true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (webView.canGoBack()) {
                    webView.goBack()
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}
