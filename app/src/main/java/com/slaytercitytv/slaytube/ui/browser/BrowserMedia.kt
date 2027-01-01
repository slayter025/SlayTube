package com.slaytercitytv.slaytube.ui.browser

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import com.slaytercitytv.slaytube.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow

/** Stan filmu w przeglądarce: czy gra, czy zakładka jest widoczna, tryb obrazu w obrazie */
object BrowserMedia {
    val playing = MutableStateFlow(false)
    val tabVisible = MutableStateFlow(false)
    val inPip = MutableStateFlow(false)
    @Volatile var title: String = ""

    /** położenie grającego filmu na stronie, w pikselach CSS, plus szerokość strony */
    data class VideoRect(val x: Float, val y: Float, val w: Float, val h: Float, val viewport: Float)
    val videoRect = MutableStateFlow<VideoRect?>(null)
    val rect: VideoRect? get() = videoRect.value

    private val main = Handler(Looper.getMainLooper())
    /** ustawia BrowserScreen, wykonuje skrypt w WebView */
    @Volatile var runJs: ((String) -> Unit)? = null

    fun js(code: String) {
        main.post { runJs?.invoke(code) }
    }

    fun pause() = js(PAUSE)
    fun toggle() = js(TOGGLE)

    val canPip: Boolean get() = Settings.current.browserPip && tabVisible.value && playing.value
    val keepAudio: Boolean get() = Settings.current.browserAudio && tabVisible.value && playing.value

    /** widoczne dla stron, tylko stan odtwarzania */
    class Bridge {
        @JavascriptInterface
        fun playing(p: Boolean) {
            BrowserMedia.playing.value = p
        }

        @JavascriptInterface
        fun rect(x: Double, y: Double, w: Double, h: Double, vw: Double) {
            if (w > 0 && h > 0 && vw > 0) BrowserMedia.videoRect.value = VideoRect(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), vw.toFloat())
        }
    }

    const val PAUSE = "document.querySelectorAll('video,audio').forEach(function(v){v.pause()})"

    const val TOGGLE = """(function(){var v=window.__slayLast||document.querySelector('video');if(!v)return;
if(v.paused){v.play()}else{v.pause()}})()"""

    /** strona zawsze "widoczna" (YouTube pauzuje w tle), zmiany odtwarzania idą do aplikacji */
    const val SCRIPT = """(function(){if(window.__slayMedia)return;window.__slayMedia=1;
try{Object.defineProperty(document,'hidden',{get:function(){return false},configurable:true});
Object.defineProperty(document,'visibilityState',{get:function(){return 'visible'},configurable:true});
Object.defineProperty(document,'webkitVisibilityState',{get:function(){return 'visible'},configurable:true});}catch(e){}
document.addEventListener('visibilitychange',function(e){e.stopImmediatePropagation()},true);
document.addEventListener('webkitvisibilitychange',function(e){e.stopImmediatePropagation()},true);
function rep(e){if(e&&e.type=='play')window.__slayLast=e.target;
var p=false;document.querySelectorAll('video,audio').forEach(function(v){if(!v.paused&&!v.ended)p=true});
try{SlayBridge.playing(p)}catch(x){}rr()}
function rr(){var v=window.__slayLast;if(!v||!v.isConnected||v.tagName!='VIDEO')return;var r=v.getBoundingClientRect();
try{SlayBridge.rect(r.left,r.top,r.width,r.height,innerWidth)}catch(x){}}
var rt=0;function later(){if(rt)return;rt=setTimeout(function(){rt=0;rr()},300)}
window.addEventListener('scroll',later,true);window.addEventListener('resize',later,true);
['play','playing','pause','ended','emptied'].forEach(function(n){document.addEventListener(n,rep,true)});
})()"""

}
