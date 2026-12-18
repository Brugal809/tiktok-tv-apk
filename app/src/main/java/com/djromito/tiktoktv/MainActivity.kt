package com.djromito.tiktoktv

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var cursorView: View
    private var lastOkPressTime = 0L

    private var cursorX = 500f
    private var cursorY = 300f
    private val cursorSize = 28

    // Estado de arrastre (para puzzles de verificación humana)
    private var isDragging = false
    private var dragDownTime = 0L

    // Autodeslizamiento automático cada 3 minutos sin tocar el mando
    private val autoScrollDelayMs = 3 * 60 * 1000L
    private val autoScrollHandler = Handler(Looper.getMainLooper())
    private val autoScrollRunnable = object : Runnable {
        override fun run() {
            if (!isDragging && webView.width > 0 && webView.height > 0) {
                simulateClick(webView.width * 0.93f, webView.height * 0.60f)
            }
            autoScrollHandler.postDelayed(this, autoScrollDelayMs)
        }
    }

    private fun resetAutoScrollTimer() {
        autoScrollHandler.removeCallbacks(autoScrollRunnable)
        autoScrollHandler.postDelayed(autoScrollRunnable, autoScrollDelayMs)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)

        webView = WebView(this)
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        root.addView(webView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        cursorView = View(this)
        updateCursorAppearance(false)
        root.addView(cursorView, FrameLayout.LayoutParams(cursorSize, cursorSize))

        setContentView(root)

        webView.post {
            cursorX = webView.width / 2f
            cursorY = webView.height / 2f
            updateCursorPosition()
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            setRenderPriority(WebSettings.RenderPriority.HIGH)
            loadsImagesAutomatically = true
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
        resetAutoScrollTimer()
    }

    private fun updateCursorAppearance(dragging: Boolean) {
        val outer = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (dragging) Color.argb(200, 254, 44, 85) else Color.argb(210, 255, 255, 255))
            setStroke(3, Color.BLACK)
        }
        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (dragging) Color.WHITE else Color.RED)
        }
        val layer = LayerDrawable(arrayOf(outer, dot)).apply {
            setLayerInset(1, 10, 10, 10, 10)
        }
        cursorView.background = layer
    }

    private fun getCenterX() = cursorX + cursorSize / 2f
    private fun getCenterY() = cursorY + cursorSize / 2f

    private fun updateCursorPosition() {
        cursorX = cursorX.coerceIn(0f, (webView.width - cursorSize).toFloat().coerceAtLeast(0f))
        cursorY = cursorY.coerceIn(0f, (webView.height - cursorSize).toFloat().coerceAtLeast(0f))
        cursorView.x = cursorX
        cursorView.y = cursorY

        if (isDragging) {
            val moveEvent = MotionEvent.obtain(
                dragDownTime,
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_MOVE,
                getCenterX(),
                getCenterY(),
                0
            ).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            webView.dispatchTouchEvent(moveEvent)
            moveEvent.recycle()
        }
    }

    private fun toggleDrag() {
        val now = SystemClock.uptimeMillis()
        if (!isDragging) {
            isDragging = true
            dragDownTime = now
            updateCursorAppearance(true)
            val down = MotionEvent.obtain(dragDownTime, now, MotionEvent.ACTION_DOWN, getCenterX(), getCenterY(), 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            webView.dispatchTouchEvent(down)
            down.recycle()
        } else {
            isDragging = false
            updateCursorAppearance(false)
            val up = MotionEvent.obtain(dragDownTime, now, MotionEvent.ACTION_UP, getCenterX(), getCenterY(), 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            webView.dispatchTouchEvent(up)
            up.recycle()
        }
    }

    private fun simulateClick(x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        val up = MotionEvent.obtain(downTime, downTime + 40, MotionEvent.ACTION_UP, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    private fun injectTvScript() {
        val js = """
            (function() {
                if (window.__tvInjected) return;
                window.__tvInjected = true;

                const style = document.createElement('style');
                style.textContent = `
                    [data-e2e="nav-explore"], [data-e2e="nav-live"],
                    [data-e2e="nav-following"], [data-e2e="nav-upload"],
                    [class*="DivSideNavPlaceholderContainer"],
                    [class*="DivSideNavContainer"],
                    [class*="DivHeaderContainer"],
                    [class*="DivBannerContainer"],
                    [class*="DivPromotionBanner"],
                    footer { display: none !important; }
                    * {
                        animation-duration: 0.01ms !important;
                        transition-duration: 0.01ms !important;
                        backdrop-filter: none !important;
                        filter: none !important;
                        box-shadow: none !important;
                    }
                `;
                document.head.appendChild(style);

                window.__nextVideo = function() {
                    const nextBtn = document.querySelector('[data-e2e="arrow-right"], [data-e2e="feed-next"], button[aria-label*="next" i], button[aria-label*="siguiente" i]');
                    if (nextBtn) {
                        nextBtn.click();
                    } else {
                        window.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', code: 'ArrowDown', keyCode: 40, bubbles: true }));
                        window.scrollBy({ top: window.innerHeight, behavior: 'instant' });
                    }
                };

                window.__prevVideo = function() {
                    const prevBtn = document.querySelector('[data-e2e="arrow-left"], [data-e2e="feed-prev"], button[aria-label*="previous" i], button[aria-label*="anterior" i]');
                    if (prevBtn) {
                        prevBtn.click();
                    } else {
                        window.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowUp', code: 'ArrowUp', keyCode: 38, bubbles: true }));
                        window.scrollBy({ top: -window.innerHeight, behavior: 'instant' });
                    }
                };

                window.__likeVideo = function() {
                    const btn = document.querySelector('[data-e2e="like-icon"], [data-e2e="browse-like-icon"], [data-e2e="feed-like-icon"]');
                    if (btn) btn.click();
                };

                window.__toggleComments = function() {
                    const closeBtn = document.querySelector('[data-e2e="browse-close"]');
                    if (closeBtn) {
                        closeBtn.click();
                        return;
                    }
                    const btn = document.querySelector('[data-e2e="comment-icon"], [data-e2e="browse-comment-icon"], [data-e2e="feed-comment-icon"]');
                    if (btn) btn.click();
                };

                const hookVideo = (video) => {
                    if (video.dataset.tvHooked) return;
                    video.dataset.tvHooked = 'true';
                    video.loop = false;
                    video.preload = 'metadata';
                    video.addEventListener('ended', () => window.__nextVideo());
                };

                document.querySelectorAll('video').forEach(hookVideo);
                const observer = new MutationObserver(() => {
                    document.querySelectorAll('video').forEach(hookVideo);
                });
                observer.observe(document.body, { childList: true, subtree: true });

                document.addEventListener('dblclick', () => window.__likeVideo());
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            resetAutoScrollTimer()

            val step = when {
                isDragging -> 8f
                event.repeatCount > 5 -> 30f
                event.repeatCount > 2 -> 18f
                else -> 10f
            }

            when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    toggleDrag()
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                    // Pulsa directamente la flecha abajo (v) en pantalla
                    simulateClick(webView.width * 0.93f, webView.height * 0.60f)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_REWIND -> {
                    // Pulsa directamente la flecha arriba (^) en pantalla
                    simulateClick(webView.width * 0.93f, webView.height * 0.52f)
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP -> {
                    cursorY -= step
                    updateCursorPosition()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    cursorY += step
                    updateCursorPosition()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    cursorX -= step
                    updateCursorPosition()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    cursorX += step
                    updateCursorPosition()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    if (isDragging) {
                        toggleDrag()
                        return true
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastOkPressTime < 450) {
                        webView.evaluateJavascript("window.__likeVideo && window.__likeVideo();", null)
                        lastOkPressTime = 0L
                    } else {
                        simulateClick(getCenterX(), getCenterY())
                        lastOkPressTime = now
                    }
                    return true
                }
                KeyEvent.KEYCODE_MENU -> {
                    webView.evaluateJavascript("window.__toggleComments && window.__toggleComments();", null)
                    return true
                }
                KeyEvent.KEYCODE_BACK -> {
                    if (isDragging) {
                        toggleDrag()
                        return true
                    }
                    if (webView.canGoBack()) {
                        webView.goBack()
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        resetAutoScrollTimer()
    }

    override fun onPause() {
        super.onPause()
        autoScrollHandler.removeCallbacks(autoScrollRunnable)
        CookieManager.getInstance().flush()
    }
}
