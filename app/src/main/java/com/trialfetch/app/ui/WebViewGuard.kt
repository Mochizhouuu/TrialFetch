package com.trialfetch.app.ui

import android.util.Base64
import android.webkit.WebSettings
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
        "jjaptoon008.com", "jjaptoon009.com", "jjaptoon010.com", "jjaptoon.net", "jjabtoon001.com",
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

    /**
     * Anti-watermark Jjaptoon, port dari `Jjaptoonantiwm320.user.js` v3.2.
     * Watermark sekarang berupa URL derivatif `/_reader/{w}/prod-obj/...`;
     * overlay DOM lama tetap disembunyikan lewat CSS untuk kompatibilitas.
     *
     * Dipanggil di onPageFinished dan aman dipanggil ulang.
     */
    fun injectAntiWatermark(view: WebView, url: String?) {
        val host = hostOf(url ?: "") ?: return
        if (!host.contains("jjaptoon")) return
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

              var id = '__tf_no_wm__', style = document.getElementById(id);
              if (!style) {
                style = document.createElement('style');
                style.id = id;
                (document.head || document.documentElement).appendChild(style);
              }
              style.textContent = atob('$b64');

              // /_reader/{w}[/r2][/tile/{n}][/info] sebelum /prod-obj/
              var PREFIX = /\/_reader\/\d+(?:\/r2)?(?:\/tile\/\d+)?(?:\/info)?(?=\/prod-obj\/)/;
              var failed = {};
              var originals = new WeakMap();
              var disabled = false, ok = 0, fail = 0;

              function clean(u) {
                if (disabled || typeof u !== 'string') return u;
                if (u.indexOf('/_reader/') < 0 || u.indexOf('/prod-obj/') < 0) return u;
                if (failed[u]) return u;
                var m = PREFIX.exec(u);
                if (!m) return u;
                if (/\/info$/.test(m[0])) return u;      // metadata reader
                if (m[0].indexOf('/tile/') !== -1) return u; // potongan gambar
                return u.slice(0, m.index) + u.slice(m.index + m[0].length);
              }

              function parts(ss) {
                return (ss || '').split(',').map(function (p) {
                  return p.trim().split(/\s+/)[0];
                }).filter(Boolean);
              }

              function cleanSet(ss) {
                if (!ss || ss.indexOf('/_reader/') < 0) return ss;
                return ss.split(',').map(function (part) {
                  var p = part.trim();
                  var m = p.match(/^(\S+)(\s+\S+)?$/);
                  var url = m ? m[1] : p;
                  var c = clean(url);
                  return m ? c + (m[2] || '') : c;
                }).join(', ');
              }

              function revert(img) {
                var rec = originals.get(img);
                if (!rec) return;
                originals.delete(img);
                if (rec.src) failed[rec.src] = true;
                parts(rec.set).forEach(function (u) { failed[u] = true; });
                if (rec.src) img.setAttribute('src', rec.src);
                if (rec.set) img.setAttribute('srcset', rec.set);
                fail++;
                if (fail >= 4 && ok === 0) disabled = true;
              }

              function fix(img) {
                if (disabled) return;
                var src = img.getAttribute('src') || '';
                var set = img.getAttribute('srcset') || '';
                var nsrc = clean(src), nset = cleanSet(set);
                var sources = [];
                var pic = img.parentElement && img.parentElement.tagName === 'PICTURE'
                  ? img.parentElement : null;
                if (pic) {
                  Array.prototype.forEach.call(pic.querySelectorAll('source[srcset]'), function (s) {
                    var v = s.getAttribute('srcset'), nv = cleanSet(v);
                    if (nv !== v) sources.push([s, v, nv]);
                  });
                }
                if (nsrc === src && nset === set && !sources.length) return;
                originals.set(img, { src: nsrc !== src ? src : '', set: nset !== set ? set : '' });
                if (nsrc !== src) img.setAttribute('src', nsrc);
                if (nset !== set) img.setAttribute('srcset', nset);
                sources.forEach(function (p) { p[0].setAttribute('srcset', p[2]); });
              }

              document.addEventListener('error', function (e) {
                var t = e.target;
                if (t && t.tagName === 'IMG' && originals.has(t)) revert(t);
              }, true);
              document.addEventListener('load', function (e) {
                var t = e.target;
                if (t && t.tagName === 'IMG' && originals.has(t)) ok++;
              }, true);

              var origFetch = window.fetch;
              if (typeof origFetch === 'function' && !origFetch.__tfWrapped) {
                var wrapped = function (input, init) {
                  var self = this;
                  var url = typeof input === 'string' ? input : (input && (input.href || input.url));
                  var next = clean(url);
                  if (typeof next !== 'string' || next === url) {
                    return origFetch.apply(self, arguments);
                  }
                  var fallback = function () {
                    failed[url] = true;
                    fail++;
                    if (fail >= 4 && ok === 0) disabled = true;
                    return origFetch.apply(self, arguments);
                  };
                  try {
                    return origFetch.call(self, next, init).then(function (res) {
                      var ct = (res.headers && res.headers.get && res.headers.get('content-type')) || '';
                      if (res.ok && !/json|html|xml|text\//i.test(ct)) { ok++; return res; }
                      return fallback();
                    }, function (err) {
                      if (err && err.name === 'AbortError') throw err;
                      return fallback();
                    });
                  } catch (e) { return origFetch.apply(self, arguments); }
                };
                wrapped.__tfWrapped = true;
                window.fetch = wrapped;
              }

              function sweep() {
                if (!disabled) {
                  Array.prototype.forEach.call(document.querySelectorAll('img[src], img[srcset]'), fix);
                }
              }
              var obs = new MutationObserver(function (muts) {
                muts.forEach(function (m) {
                  if (m.type === 'attributes') {
                    var t = m.target;
                    if (t && t.tagName === 'IMG') fix(t);
                  } else if (m.type === 'childList') {
                    Array.prototype.forEach.call(m.addedNodes, function (n) {
                      if (n.nodeType !== 1) return;
                      if (n.tagName === 'IMG') fix(n);
                      if (n.querySelectorAll) {
                        Array.prototype.forEach.call(n.querySelectorAll('img'), fix);
                      }
                    });
                  }
                });
              });
              obs.observe(document.documentElement, {
                childList: true, subtree: true, attributes: true,
                attributeFilter: ['src', 'srcset']
              });
              sweep();
              document.addEventListener('DOMContentLoaded', sweep, { once: true });
              setInterval(sweep, 3000);
            })()
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }
}
