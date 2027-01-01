package app.breeze.browser.browser.adblock

import java.util.Locale

/**
 * Pure Kotlin anti-adblock signal classifier + conservative WebView DOM overlay detector script.
 *
 * Honest Behavior & Policy Rules:
 * - Best-effort heuristic only; anti-adblock detection is NOT guaranteed against obfuscated scripts.
 * - NEVER automatically permanently whitelists websites.
 * - Skips login, banking, CAPTCHA, and government/disabled hosts to eliminate false alarms.
 */
object AntiAdblockDetector {

    data class DetectionSignal(
        val confidence: String,
        val matchedPhrase: String,
        val summary: String
    )

    private val HIGH_CONFIDENCE_PHRASES: List<String> = listOf(
        "ad blocker detected",
        "adblocker detected",
        "we noticed you are using an ad blocker",
        "we detected an ad blocker",
        "please disable your ad blocker",
        "please disable adblock",
        "turn off your ad blocker",
        "disable ad blocker to continue",
        "whitelist our website",
        "whitelist this site to continue",
        "looks like you're using an adblocker",
        "using an ad blocker"
    )

    fun shouldInspectHost(host: String, disabledHosts: Set<String>): Boolean {
        val clean = DomainMatcher.canonicalHost(host)
        if (clean.isEmpty()) return false
        if (clean.endsWith(".gov") || clean.contains(".gov.") || clean.endsWith(".nic.in")) return false
        if (DomainMatcher.isHostOrParentInSet(clean, disabledHosts)) return false
        return true
    }

    fun classifyVisibleOverlaySignal(
        visibleText: String,
        isOverlayBlocking: Boolean,
        hasPasswordOrCaptcha: Boolean
    ): DetectionSignal? {
        if (!isOverlayBlocking || hasPasswordOrCaptcha) return null
        val lower = visibleText.trim().lowercase(Locale.ROOT)
        if (lower.length < 18 || lower.length > 4000) return null
        val phrase = HIGH_CONFIDENCE_PHRASES.firstOrNull { lower.contains(it) } ?: return null
        return DetectionSignal(
            confidence = "heuristic_overlay",
            matchedPhrase = phrase,
            summary = "Possible anti-adblock prompt detected (\"$phrase\")."
        )
    }

    /**
     * Injected into finished pages when ad-blocking & anti-adblock detection are enabled.
     * Scans only visible fixed/modal/overlay containers and bails out on auth/captcha pages.
     */
    const val ANTI_ADBLOCK_DETECTOR_JS: String = """
        (function() {
          try {
            var bridge = window.BreezeAdBlockBridge;
            if (!bridge || (!bridge.postMessage && !bridge.onAntiAdblockDetected)) return;
            if (window.__breezeAntiAdblockChecked === location.href) return;
            window.__breezeAntiAdblockChecked = location.href;
            setTimeout(function() {
              try {
                if (document.querySelector('input[type="password"], iframe[src*="captcha"], iframe[src*="recaptcha"], iframe[src*="hcaptcha"]')) {
                  return;
                }
                var phrases = [
                  'ad blocker detected',
                  'adblocker detected',
                  'we noticed you are using an ad blocker',
                  'we detected an ad blocker',
                  'please disable your ad blocker',
                  'please disable adblock',
                  'turn off your ad blocker',
                  'disable ad blocker to continue',
                  'whitelist our website',
                  'whitelist this site to continue',
                  'using an ad blocker'
                ];
                var vw = window.innerWidth || 360;
                var vh = window.innerHeight || 640;
                var nodes = document.querySelectorAll('div, section, aside, dialog, [role="dialog"], [role="alertdialog"]');
                var scanned = 0;
                for (var i = 0; i < nodes.length && scanned < 140; i++) {
                  var el = nodes[i];
                  var st = window.getComputedStyle(el);
                  if (!st || st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') < 0.1) continue;
                  var pos = st.position;
                  var isModal = pos === 'fixed' || pos === 'sticky' || el.getAttribute('role') === 'dialog' || el.getAttribute('role') === 'alertdialog' || el.tagName === 'DIALOG';
                  if (!isModal) continue;
                  scanned++;
                  var rect = el.getBoundingClientRect();
                  if (rect.width < vw * 0.45 || rect.height < 90) continue;
                  var txt = (el.innerText || '').replace(/\s+/g, ' ').trim();
                  if (!txt || txt.length < 18 || txt.length > 3000) continue;
                  var lower = txt.toLowerCase();
                  for (var p = 0; p < phrases.length; p++) {
                    if (lower.indexOf(phrases[p]) >= 0) {
                      if (bridge.postMessage) {
                        bridge.postMessage(JSON.stringify({ phrase: phrases[p] }));
                      } else if (bridge.onAntiAdblockDetected) {
                        bridge.onAntiAdblockDetected('', phrases[p]);
                      }
                      return;
                    }
                  }
                }
              } catch (innerErr) {}
            }, 900);
          } catch (err) {}
        })();
    """
}
