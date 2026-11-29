package com.slaytercitytv.slaytube.ui.browser

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Blokowanie reklam w przeglądarce YouTube, na dwóch poziomach:
 * 1) zapytania do serwerów reklamowych są odcinane, zanim wyjdą z telefonu,
 * 2) skrypt na stronie pomija reklamy w odtwarzaczu i ukrywa banery.
 */
object AdBlock {
    private val blockedHosts = listOf(
        "doubleclick.net",
        "googleadservices.com",
        "googlesyndication.com",
        "google-analytics.com",
        "googletagservices.com",
        "adservice.google.com",
        "imasdk.googleapis.com",
        "pagead2.googlesyndication.com",
    )

    private val blockedPaths = listOf(
        "/pagead/",
        "/ptracking",
        "/api/stats/ads",
        "/api/stats/qoe?adformat",
        "/get_midroll_info",
        "/youtubei/v1/player/ad_break",
        "/generate_204?ad",
        "/adview",
        "/pcs/activeview",
    )

    fun shouldBlock(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true
        if (host.endsWith("youtube.com") || host.endsWith("google.com")) {
            val path = (uri.encodedPath ?: "") + (uri.encodedQuery?.let { "?$it" } ?: "")
            if (blockedPaths.any { path.startsWith(it) || path.contains(it) }) return true
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    /**
     * Skrypt uruchamiany przed kodem YouTube: usuwa reklamy z danych odtwarzacza
     * (adPlacements, playerAds, adSlots), więc odtwarzacz w ogóle nie wie, że miał je pokazać.
     */
    val earlyScript: String = """
        (function() {
          if (window.__slayEarly) return;
          window.__slayEarly = true;
          var KEYS = ['adPlacements', 'playerAds', 'adSlots', 'adBreakHeartbeatParams', 'adBreakParams'];
          function prune(o) {
            try {
              if (!o || typeof o !== 'object') return o;
              for (var i = 0; i < KEYS.length; i++) { if (KEYS[i] in o) delete o[KEYS[i]]; }
              if (o.playerResponse) prune(o.playerResponse);
              if (o.playerConfig && o.playerConfig.daiConfig) delete o.playerConfig.daiConfig;
              if (Array.isArray(o)) for (var j = 0; j < o.length; j++) prune(o[j]);
              if (o.response) prune(o.response);
            } catch (e) {}
            return o;
          }
          function looksLikePlayer(o) {
            return o && typeof o === 'object' &&
              ('adPlacements' in o || 'playerAds' in o || 'adSlots' in o || 'playerResponse' in o || 'streamingData' in o);
          }

          // Dane wpisane w stronę (ytInitialPlayerResponse)
          var ipr;
          try {
            Object.defineProperty(window, 'ytInitialPlayerResponse', {
              configurable: true,
              get: function() { return ipr; },
              set: function(v) { ipr = prune(v); }
            });
          } catch (e) {}

          // JSON.parse
          var origParse = JSON.parse;
          JSON.parse = function() {
            var r = origParse.apply(this, arguments);
            if (looksLikePlayer(r)) prune(r);
            return r;
          };

          // Response.json() z fetch
          var origJson = Response.prototype.json;
          Response.prototype.json = function() {
            return origJson.apply(this, arguments).then(function(r) {
              if (looksLikePlayer(r)) prune(r);
              return r;
            });
          };

          // fetch do API odtwarzacza (odpowiedź tekstowa)
          var origFetch = window.fetch;
          window.fetch = function(input, init) {
            var url = typeof input === 'string' ? input : (input && input.url) || '';
            var p = origFetch.apply(this, arguments);
            if (url.indexOf('/youtubei/v1/player') === -1 && url.indexOf('/youtubei/v1/next') === -1) return p;
            return p.then(function(res) {
              try {
                return res.clone().text().then(function(t) {
                  try {
                    var j = origParse(t);
                    if (!looksLikePlayer(j) && !j.playerResponse) return res;
                    prune(j);
                    var h = new Headers(res.headers);
                    h.delete('content-length');
                    h.delete('content-encoding');
                    return new Response(JSON.stringify(j), { status: res.status, statusText: res.statusText, headers: h });
                  } catch (e) { return res; }
                });
              } catch (e) { return res; }
            });
          };

          // XMLHttpRequest
          var desc = Object.getOwnPropertyDescriptor(XMLHttpRequest.prototype, 'responseText');
          var origOpen = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function(m, u) {
            this.__slayUrl = u;
            return origOpen.apply(this, arguments);
          };
          if (desc && desc.get) {
            Object.defineProperty(XMLHttpRequest.prototype, 'responseText', {
              configurable: true,
              get: function() {
                var t = desc.get.call(this);
                if (this.__slayUrl && String(this.__slayUrl).indexOf('/youtubei/v1/player') !== -1) {
                  try { return JSON.stringify(prune(origParse(t))); } catch (e) { return t; }
                }
                return t;
              }
            });
          }
        })();
    """.trimIndent()

    /** Skrypt wstrzykiwany na stronę: pomija reklamy wideo i chowa elementy reklamowe. */
    val script: String = """
        (function() {
          if (window.__slayAdBlock) return;
          window.__slayAdBlock = true;
          var css = [
            'ytm-promoted-sparkles-web-renderer','ytm-promoted-sparkles-text-search-renderer',
            'ytm-companion-ad-renderer','ytm-ad-slot-renderer','ad-slot-renderer',
            'ytm-promoted-video-renderer','ytm-paid-content-overlay-renderer',
            'ytm-companion-slot','ytm-statement-banner-renderer','.ytp-ad-overlay-container',
            '.ytp-ad-image-overlay','.ytp-ad-text-overlay','.masthead-ad','#player-ads',
            'ytm-merch-shelf-renderer','.ytd-ad-slot-renderer','ytm-mealbar-promo-renderer',
            'ytm-in-feed-ad-layout-renderer','ytm-display-ad-renderer'
          ].join(',') + '{display:none !important;}';
          var style = document.createElement('style');
          style.textContent = css;
          (document.head || document.documentElement).appendChild(style);

          function skip() {
            try {
              var player = document.querySelector('.html5-video-player, #movie_player');
              var video = document.querySelector('video');
              var adShowing = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
              if (adShowing && video) {
                video.muted = true;
                video.playbackRate = 16;
                if (isFinite(video.duration) && video.duration > 0) video.currentTime = video.duration;
              } else if (video && video.playbackRate === 16) {
                video.playbackRate = 1;
                video.muted = false;
              }
              var buttons = document.querySelectorAll(
                '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, ' +
                '.ytp-ad-overlay-close-button, button.ytp-ad-skip-button-container, .ytm-ad-skip-button'
              );
              buttons.forEach(function(b) { try { b.click(); } catch (e) {} });
            } catch (e) {}
          }
          // Reklamy w kanale i wynikach: po nazwie elementu albo po napisie "Sponsorowane"
          var AD_TAG = /(^|-)(ad|ads|promoted|sponsored|sparkles)(-|$)/;
          var AD_WORDS = ['Sponsored', 'Sponsorowane', 'Sponsorowany', 'Patrocinado', 'Patrocinada', 'Anuncio',
                          'Gesponsert', 'Sponsorisé', 'Sponsorizzato', 'Реклама', 'Ad', 'Reklama'];
          var CONTAINERS = 'ytm-rich-item-renderer, ytm-rich-section-renderer, ytm-video-with-context-renderer, ' +
            'ytm-compact-video-renderer, ytm-shelf-renderer, ytm-reel-shelf-renderer, ytm-item-section-renderer';
          function hide(el) { if (el && el.style) el.style.setProperty('display', 'none', 'important'); }
          function feedItem(el) {
            var c = el.closest(CONTAINERS);
            if (c) return c;
            // Brak znanego kontenera: idziemy w górę do elementu, który jest pozycją listy
            var x = el;
            while (x && x.parentElement && x.parentElement !== document.body) {
              var p = x.parentElement;
              var pt = p.tagName.toLowerCase();
              if (p.children.length > 2 && (pt.indexOf('ytm-') === 0 || pt === 'lazy-list' || pt.indexOf('-list') > 0 || pt.indexOf('grid') >= 0)) return x;
              x = p;
            }
            return null;
          }
          function hideFeedAds() {
            try {
              var all = document.querySelectorAll('body *');
              for (var i = 0; i < all.length; i++) {
                var tag = all[i].tagName.toLowerCase();
                if (tag.indexOf('-') > 0 && AD_TAG.test(tag)) hide(feedItem(all[i]) || all[i]);
              }
              var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
              var n;
              while ((n = walker.nextNode())) {
                var v = n.nodeValue;
                if (!v || v.length > 24) continue;
                var w = v.replace(/[\s\u00b7•|]/g, '');
                if (AD_WORDS.indexOf(w) === -1) continue;
                var el = n.parentElement;
                if (!el || el.closest('#player, .html5-video-player, ytm-slim-video-metadata-section-renderer')) continue;
                var item = feedItem(el);
                if (item && item.offsetParent !== null) hide(item);
              }
            } catch (e) {}
          }
          setInterval(skip, 400);
          setInterval(hideFeedAds, 1000);
        })();
    """.trimIndent()
}
