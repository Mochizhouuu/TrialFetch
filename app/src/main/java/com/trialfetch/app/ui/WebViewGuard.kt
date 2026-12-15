package com.trialfetch.app.ui

import android.util.Base64
import android.webkit.WebSettings
import com.trialfetch.app.core.UserScript
import android.webkit.WebView
import java.net.URI

/**
 * Hardening WebView untuk dua layar yang memuat konten eksternal:
 * verifikasi Cloudflare dan reader alternatif. Keduanya butuh JavaScript,
 * tetapi tidak boleh mengakses berkas lokal atau berpindah ke host sembarangan.
 */
object WebViewGuard {

    /** Host sumber yang didukung aplikasi + host challenge Cloudflare. */
    private val ALLOWED_HOSTS = setOf(
        "twmanga.com", "baozimh.com",
        "manwang.net", "wmanhua.com", "koudaimh.com",
        "jjaptoon008.com", "jjaptoon009.com", "jjaptoon010.com",
        "jjaptoon011.com", "jjaptoon012.com", "jjaptoon013.com", "jjaptoon014.com",
        "jjaptoon.net", "jjabtoon001.com", "jjabtoon002.com", "jjabtoon004.com",
        "goodtoon009.com", "goodtoon005.com", "goodtoon013.com", "goodtoon014.com", "goodtoon015.com", "goodtoon.top",
        // CDN GoodToon (img.goodtoon9001.top, dst — host dinamis).
        "goodtoon9001.top",
        "rumanhua.org", "rumanhua2.com", "uslook.top", "ecombdimg.com", "byteimg.com",
        // Manwang/Rumanhua host gambar (mwp: img1.baipiaoguai.org, dmw.546457.xyz).
        "baipiaoguai.org", "546457.xyz",
        "manhuahao.com", "img.manhuahao.com", "mgeko.cc",
        "hipmh.com", "reader.hipmh.top", "s3file.top", "s3imgs.top"
    )

    /**
     * Terapkan pengaturan aman. JavaScript sengaja tidak diubah di sini:
     * caller menentukan sendiri apakah diperlukan.
     */
    fun harden(settings: WebSettings) {
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        @Suppress("DEPRECATION")
        settings.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        settings.allowUniversalAccessFromFileURLs = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
    }

    /** Izinkan hanya HTTPS ke host yang dikenal (atau host awal halaman). */
    fun isAllowed(rawUrl: String, initialHost: String? = null): Boolean {
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val httpAllowed = host == "rumanhua2.com" || host.endsWith(".rumanhua2.com") ||
            host == "uslook.top" || host.endsWith(".uslook.top")
        if (!uri.scheme.equals("https", ignoreCase = true) &&
            !(uri.scheme.equals("http", ignoreCase = true) && httpAllowed)
        ) return false
        val matches: (String) -> Boolean = { allowed ->
            val a = allowed.lowercase()
            host == a || host.endsWith(".$a")
        }
        return initialHost?.let(matches) == true || ALLOWED_HOSTS.any(matches)
    }

    fun hostOf(rawUrl: String): String? =
        runCatching { URI(rawUrl).host?.lowercase() }.getOrNull()

    /** Shal `GM_xmlhttpRequest` yang diteruskan ke jembatan native. */
    fun userscriptBridgeJs(): String = """
        (() => {
          if (window.__tfBridgeReady) return;
          window.__tfBridgeReady = true;
          window.__tfXhrSeq = 0;
          window.__tfXhrRes = {};
          window.GM_xmlhttpRequest = function (details) {
            if (!window.TFJjap) { details.onerror && details.onerror({ status: 0 }); return; }
            var id = 'x' + (++window.__tfXhrSeq);
            window.__tfXhrRes[id] = details;
            try {
              window.TFJjap.xhr(JSON.stringify({
                id: id,
                method: details.method || 'GET',
                url: details.url,
                headers: details.headers || {},
                data: details.data
              }), id);
            } catch (e) { delete window.__tfXhrRes[id]; details.onerror && details.onerror({ status: 0 }); }
          };
          window.__tfXhrCb = function (id, status, b64) {
            var d = window.__tfXhrRes[id];
            delete window.__tfXhrRes[id];
            if (!d) return;
            var bin = atob(b64);
            var ab = new ArrayBuffer(bin.length), view = new Uint8Array(ab);
            for (var i = 0; i < bin.length; i++) view[i] = bin.charCodeAt(i);
            var r = { status: status, readyState: 4, response: ab,
              responseText: new TextDecoder().decode(view) };
            if (status >= 200 && status < 300) { if (d.onload) d.onload(r); }
            else { if (d.onerror) d.onerror(r); }
          };
        })()
    """.trimIndent()

    /**
     * Anti-watermark Jjaptoon v3.6 (port dari jjaptoon-anti-watermark.user.js).
     * Watermark kini tertanam di URL derivatif `/_reader/{w}/prod-obj/...`.
     * Jalur utama: <img> di-rehost langsung ke host CDN bersih
     * `image-*.jjaptoon.net` (tag img bebas CORS; fetch ke host itu kini
     * diblokir CORS dari origin situs baru), lalu dipotong dengan CSS
     * memakai metadata /info bila tile-nya multi-potongan. Overlay DOM lama
     * tetap disembunyikan lewat CSS untuk kompatibilitas.
     *
     * Dipanggil di onPageFinished/onPageStarted; aman dipanggil ulang.
     */
    fun injectAntiWatermark(view: WebView, url: String?, script: UserScript? = null) {
        val host = hostOf(url ?: "") ?: return
        if (!host.contains("jjaptoon")) return
        // Mode userscript: teks sudah tervalidasi UserScript.parse (grant none,
        // host allowlist, tanpa @require/@connect). Tetap jalankan di WebView
        // yang sudah di-hardening — bukan di lapisan native.
        if (script != null) {
            view.evaluateJavascript(script.source, null)
            return
        }
        val css = listOf(
            ".reader-watermark",
            "[class*=\"watermark\" i]", "[id*=\"watermark\" i]",
            "[data-watermark]", "[class*=\"wm-overlay\" i]", "[class*=\"wmark\" i]"
        ).joinToString(",") + "{" +
            "display:none!important;visibility:hidden!important;" +
            "opacity:0!important;pointer-events:none!important;" +
            "background:none!important}"
        val b64 = Base64.encodeToString(css.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val js = """
            (() => {
              if (window.__tfNoWm) return;
              window.__tfNoWm = true;

              var cssId = '__tf_no_wm__', style = document.getElementById(cssId);
              if (!style) {
                style = document.createElement('style');
                style.id = cssId;
                (document.head || document.documentElement).appendChild(style);
              }
              style.textContent = atob('$b64');

              var MAX_FAIL = 6, TILE_TIMEOUT = 30000, MAX_RESWAP = 3;
              var RAW_HOSTS = ['image-e9a3dae.jjaptoon.net'];
              var state = { ok: 0, fail: 0, disabled: false };
              var failed = {};
              var imgTrack = new WeakMap();
              var realFetch = null;
              var RAW_HOST = null, FETCH_OK = null;
              var warned = {};

              var PREFIX = /\/_reader\/\d+(?:\/r2)?(?:\/tile\/\d+)?(?:\/info)?(?=\/prod-obj\/)/;
              var TILE_RE = /\/_reader\/\d+(?:\/r2)?\/tile\/\d+(?=\/prod-obj\/)/;
              var INFO_RE = /\/_reader\/\d+(?:\/r2)?\/info(?=\/prod-obj\/)/;
              function infoFromTile(u) { return u.replace(/\/tile\/\d+(?=\/prod-obj\/)/, '/info'); }
              function rawPath(u) {
                var m = PREFIX.exec(u);
                if (!m) return null;
                return u.slice(0, m.index) + u.slice(m.index + m[0].length);
              }
              function resolveHost() {
                if (RAW_HOST) return;
                try {
                  var sc = document.getElementById('__NUXT_DATA__') ||
                    document.querySelector('script[type="application/json"]');
                  var m = sc && sc.textContent.match(/https:\/\/(image-[a-z0-9-]+\.jjaptoon\.net)/i);
                  if (m) { RAW_HOST = m[1]; return; }
                } catch (e) {}
                RAW_HOST = RAW_HOSTS[0];
              }
              function rawUrlFor(u) {
                resolveHost();
                var p = rawPath(u);
                if (!p || !RAW_HOST) return null;
                var pathOnly = p.replace(/^https?:\/\/[^/]+/, '');
                return 'https://' + RAW_HOST + pathOnly;
              }
              function warnOnce(k, msg) {
                if (!warned[k]) { warned[k] = true; console.warn('[jjaptoon-nowm]', msg); }
              }
              function noteFail() {
                state.fail++;
                if (!state.disabled && state.fail >= MAX_FAIL && state.ok === 0) {
                  state.disabled = true;
                  console.warn('[jjaptoon-nowm] cara bersih selalu gagal -> rewrite dimatikan.');
                }
              }
              function verifyFetchCors() {
                if (FETCH_OK !== null || !realFetch) return;
                var sample = document.querySelector('img[src*="/_reader/"][src*="/prod-obj/"]');
                if (!sample) return;
                var target = rawUrlFor(sample.getAttribute('src') || sample.currentSrc || '');
                if (!target) return;
                FETCH_OK = false;
                realFetch.call(window, target, { method: 'GET', credentials: 'omit' })
                  .then(function (r) {
                    var ct = (r.headers && r.headers.get && r.headers.get('content-type')) || '';
                    FETCH_OK = r.ok && !/json|html|xml|text\//i.test(ct);
                  })
                  .catch(function () { FETCH_OK = false; });
              }
              function applyCssCrop(img, n, H, TH, C) {
                if (!C || C <= 1 || !H || !TH) return;
                img.style.objectFit = 'cover';
                img.style.objectPosition = '0 ' + (((n * TH) / H) * 100).toFixed(4) + '%';
              }
              var infoCache = {};
              function getInfo(infoUrl) {
                if (infoCache[infoUrl]) return infoCache[infoUrl];
                var p = (realFetch || window.fetch).call(window, infoUrl).then(function (r) {
                  if (!r.ok) throw new Error('info HTTP ' + r.status);
                  return r.json();
                });
                infoCache[infoUrl] = p;
                p.catch(function () { delete infoCache[infoUrl]; });
                return p;
              }
              function rewriteImg(img, src) {
                if (state.disabled || failed[src]) return;
                var rec = imgTrack.get(img);
                if (!rec) {
                  rec = { orig: src, reswaps: 0, done: false, busy: false };
                  imgTrack.set(img, rec);
                } else if (rec.done) return;
                if (src !== rec.orig && src.indexOf('/_reader/') !== -1 && !rec.busy) {
                  rec.orig = src; rec.reswaps = 0; rec.done = false; rec.raw = null;
                  img.removeAttribute('style');
                }
                if (rec.done || !src || src.indexOf('/_reader/') === -1) return;
                var raw = rawUrlFor(src);
                if (!raw) return;
                rec.raw = raw;
                rec.busy = true;
                img.setAttribute('src', raw);
                rec.busy = false;
                if (TILE_RE.test(src)) {
                  getInfo(infoFromTile(src)).then(function (info) {
                    if (rec.done || img.getAttribute('src') !== raw) return;
                    var tm = /\/tile\/(\d+)/.exec(src);
                    if (tm) applyCssCrop(img, +tm[1], info.height, info.tileHeight, info.count);
                  }).catch(function () {});
                }
              }
              function enforceImg(img) {
                var rec = imgTrack.get(img);
                if (!rec || rec.done || !rec.raw) return;
                var cur = img.getAttribute('src') || '';
                if (cur === rec.raw) return;
                if (cur === rec.orig && cur.indexOf('blob:') !== 0) return;
                if (++rec.reswaps > MAX_RESWAP) {
                  rec.done = true;
                  warnOnce('reswap:' + cur.slice(0, 60), 'reader mengunci tampilan lama; img tetap watermarked');
                  return;
                }
                img.setAttribute('src', rec.raw);
              }
              function revertImg(img) {
                var rec = imgTrack.get(img);
                if (!rec) return;
                rec.done = true;
                failed[rec.orig] = true;
                if (img.style.objectFit) img.style.objectFit = '';
                if (img.style.objectPosition) img.style.objectPosition = '';
                img.setAttribute('src', rec.orig);
                noteFail();
              }
              document.addEventListener('error', function (e) {
                var t = e.target;
                if (!t || t.tagName !== 'IMG') return;
                var rec = imgTrack.get(t);
                if (!rec || rec.done) return;
                var cur = t.getAttribute('src') || '';
                if (cur && cur !== rec.orig) revertImg(t);
              }, true);
              document.addEventListener('load', function (e) {
                var t = e.target;
                if (t && t.tagName === 'IMG' && imgTrack.has(t) && t.getAttribute('src') === imgTrack.get(t).raw) {
                  state.ok++;
                }
              }, true);
              function withTimeout(p, ms) {
                return new Promise(function (res, rej) {
                  var t = setTimeout(function () { rej(new Error('timeout ' + ms)); }, ms);
                  p.then(function (v) { clearTimeout(t); res(v); }, function (e) { clearTimeout(t); rej(e); });
                });
              }
              function buildTileResponse(url) {
                return getInfo(infoFromTile(url)).then(function (info) {
                  var raw = rawUrlFor(url);
                  if (!raw) throw new Error('host raw belum diketahui');
                  return realFetch.call(window, raw, { credentials: 'omit' }).then(function (r) {
                    if (!r.ok) throw new Error('raw HTTP ' + r.status);
                    if (info.count <= 1) return r;
                    return r.blob().then(function (blob) {
                      return createImageBitmap(blob).then(function (bmp) {
                        var W = info.width, H = info.height, TH = info.tileHeight;
                        var tm = /\/tile\/(\d+)/.exec(url);
                        var n = tm ? +tm[1] : 0;
                        if (!(W > 0 && H > 0 && TH > 0 && n >= 0 && n < info.count)) {
                          throw new Error('info tidak valid');
                        }
                        var scale = bmp.width / W;
                        var y0 = n * TH, th = Math.min(TH, H - y0);
                        var c = document.createElement('canvas');
                        c.width = W; c.height = th;
                        c.getContext('2d').drawImage(bmp, 0, y0 * scale, bmp.width,
                          Math.min(th * scale, bmp.height - y0 * scale), 0, 0, W, th);
                        return new Promise(function (res2, rej2) {
                          c.toBlob(function (b) {
                            if (!b) { rej2(new Error('toBlob gagal')); return; }
                            res2(new Response(b, { status: 200, headers: { 'content-type': b.type || 'image/webp' } }));
                          }, 'image/webp', 0.92);
                        });
                      });
                    });
                  });
                });
              }
              function wrapFetch() {
                var origFetch = window.fetch;
                if (typeof origFetch !== 'function' || origFetch.__jjWrapped) return;
                realFetch = origFetch;
                var wrapped = function (input, init) {
                  var self = this, args = arguments;
                  var url = typeof input === 'string' ? input : (input && (input.href || input.url));
                  if (typeof url !== 'string' || url.indexOf('/_reader/') === -1 || url.indexOf('/prod-obj/') === -1) {
                    return origFetch.apply(self, args);
                  }
                  var isGet = !(input && input.method && input.method !== 'GET') &&
                    !(init && init.method && init.method !== 'GET');
                  if (INFO_RE.test(url) || !isGet) return origFetch.apply(self, args);
                  if (TILE_RE.test(url) && !failed[url] && FETCH_OK === true && !state.disabled) {
                    return withTimeout(buildTileResponse(url), TILE_TIMEOUT).then(function (r) {
                      state.ok++;
                      return r;
                    }, function () {
                      failed[url] = true;
                      noteFail();
                      return origFetch.apply(self, args);
                    });
                  }
                  return origFetch.apply(self, args);
                };
                wrapped.__jjWrapped = true;
                window.fetch = wrapped;
              }
              function sweep() {
                if (state.disabled) return;
                Array.prototype.forEach.call(
                  document.querySelectorAll('img[src*="/_reader/"][src*="/prod-obj/"]'),
                  function (img) {
                    var src = img.getAttribute('src');
                    var rec = imgTrack.get(img);
                    if (rec && rec.raw && img.getAttribute('src') === rec.raw) {
                      state.ok = Math.max(state.ok, 1);
                      return;
                    }
                    rewriteImg(img, src);
                  }
                );
                verifyFetchCors();
              }
              var obs = new MutationObserver(function (muts) {
                Array.prototype.forEach.call(muts, function (m) {
                  if (m.type === 'attributes') {
                    var t = m.target;
                    if (t && t.tagName === 'IMG') {
                      if (m.attributeName === 'src' && imgTrack.has(t) && !imgTrack.get(t).busy) enforceImg(t);
                      else if ((t.getAttribute('src') || '').indexOf('/_reader/') === 0) rewriteImg(t, t.getAttribute('src'));
                    }
                  } else if (m.type === 'childList') {
                    Array.prototype.forEach.call(m.addedNodes, function (n) {
                      if (n.nodeType !== 1) return;
                      if (n.tagName === 'IMG' && (n.getAttribute('src') || '').indexOf('/_reader/') === 0) {
                        rewriteImg(n, n.getAttribute('src'));
                      } else if (n.querySelectorAll) {
                        Array.prototype.forEach.call(n.querySelectorAll('img[src*="/_reader/"]'), function (i) {
                          rewriteImg(i, i.getAttribute('src'));
                        });
                      }
                    });
                  }
                });
              });
              function boot() {
                resolveHost();
                wrapFetch();
                if (document.documentElement) {
                  obs.observe(document.documentElement, {
                    childList: true, subtree: true, attributes: true,
                    attributeFilter: ['src', 'srcset']
                  });
                }
                sweep();
                document.addEventListener('DOMContentLoaded', sweep, { once: true });
                setInterval(sweep, 2500);
              }
              boot();
            })()
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }
}
