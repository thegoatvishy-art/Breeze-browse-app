package app.breeze.browser.webapp

import android.content.Context
import android.content.SharedPreferences
import app.breeze.browser.data.HistoryItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistent global storage for Installed Web Apps, per-app icon files, and isolated per-app
 * browsing history (so isolated apps never leak entries into the main browser's history).
 */
object WebAppStore {

    private const val PREFS_NAME = "breeze_installed_webapps_v1"
    private const val KEY_APPS = "installed_apps"
    private const val KEY_HISTORY_PREFIX = "isolated_history_"
    private const val MAX_ISOLATED_HISTORY = 100

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun appsDir(context: Context): File =
        File(context.applicationContext.filesDir, "webapps").apply { if (!exists()) mkdirs() }

    fun appDir(context: Context, appId: String): File {
        val safe = appId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }
        return File(appsDir(context), safe).apply { if (!exists()) mkdirs() }
    }

    fun customIconFile(context: Context, appId: String): File =
        File(appDir(context, appId), "icon.png")

    fun detectedIconFile(context: Context, appId: String): File =
        File(appDir(context, appId), "detected_icon.png")

    fun loadAll(context: Context): List<InstalledWebApp> {
        val raw = prefs(context).getString(KEY_APPS, null) ?: return emptyList()
        return parseAppsJson(raw)
    }

    fun getById(context: Context, appId: String): InstalledWebApp? =
        loadAll(context).firstOrNull { it.id == appId }

    fun saveAll(context: Context, apps: List<InstalledWebApp>) {
        prefs(context).edit().putString(KEY_APPS, serializeAppsJson(apps)).apply()
    }

    fun upsert(context: Context, app: InstalledWebApp): List<InstalledWebApp> {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == app.id }
        if (idx >= 0) {
            current[idx] = app
        } else {
            current.add(0, app)
        }
        saveAll(context, current)
        return current
    }

    fun delete(context: Context, appId: String): List<InstalledWebApp> {
        val updated = loadAll(context).filterNot { it.id == appId }
        saveAll(context, updated)
        clearIsolatedHistory(context, appId)
        runCatching { appDir(context, appId).deleteRecursively() }
        return updated
    }

    fun touchLaunched(context: Context, appId: String) {
        val current = loadAll(context).toMutableList()
        val idx = current.indexOfFirst { it.id == appId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(lastLaunchedMs = System.currentTimeMillis())
            saveAll(context, current)
        }
    }

    fun loadIsolatedHistory(context: Context, appId: String): List<HistoryItem> {
        val raw = prefs(context).getString("$KEY_HISTORY_PREFIX$appId", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isBlank()) continue
                    add(
                        HistoryItem(
                            id = obj.optLong("id", i.toLong()),
                            title = obj.optString("title", url),
                            url = url,
                            visitedAt = obj.optLong("visitedAt", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordIsolatedHistory(context: Context, appId: String, title: String, url: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
        val existing = loadIsolatedHistory(context, appId).toMutableList()
        val now = System.currentTimeMillis()
        existing.removeAll { it.url == cleanUrl }
        existing.add(0, HistoryItem(id = now, title = title.ifBlank { cleanUrl }, url = cleanUrl, visitedAt = now))
        val trimmed = existing.take(MAX_ISOLATED_HISTORY)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("url", item.url)
                    .put("visitedAt", item.visitedAt)
            )
        }
        prefs(context).edit().putString("$KEY_HISTORY_PREFIX$appId", arr.toString()).apply()
    }

    fun clearIsolatedHistory(context: Context, appId: String) {
        prefs(context).edit().remove("$KEY_HISTORY_PREFIX$appId").apply()
    }

    fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length().coerceAtLeast(0L)
        }
        return total
    }

    internal fun serializeAppsJson(apps: List<InstalledWebApp>): String {
        val arr = JSONArray()
        apps.forEach { app ->
            val candidatesArr = JSONArray()
            app.candidateIconUrls.forEach { candidatesArr.put(it) }
            val permsObj = JSONObject()
            app.perAppPermissions.forEach { (k, v) -> permsObj.put(k, v) }
            arr.put(
                JSONObject()
                    .put("id", app.id)
                    .put("url", app.url)
                    .put("startUrl", app.startUrl)
                    .put("scope", app.scope)
                    .put("originHost", app.originHost)
                    .put("name", app.name)
                    .put("detectedName", app.detectedName)
                    .putOpt("customName", app.customName)
                    .putOpt("manifestUrl", app.manifestUrl)
                    .putOpt("iconPath", app.iconPath)
                    .putOpt("detectedIconPath", app.detectedIconPath)
                    .putOpt("detectedIconUrl", app.detectedIconUrl)
                    .put("customIconSelected", app.customIconSelected)
                    .put("candidateIconUrls", candidatesArr)
                    .put("fullScreen", app.fullScreen)
                    .put("standalone", app.standalone)
                    .put("openExternalSeparately", app.openExternalSeparately)
                    .put("isolatedData", app.isolatedData)
                    .putOpt("themeColorHex", app.themeColorHex)
                    .putOpt("backgroundColorHex", app.backgroundColorHex)
                    .put("installedAtMs", app.installedAtMs)
                    .put("updatedAtMs", app.updatedAtMs)
                    .put("lastLaunchedMs", app.lastLaunchedMs)
                    .put("perAppPermissions", permsObj)
            )
        }
        return arr.toString()
    }

    internal fun parseAppsJson(raw: String): List<InstalledWebApp> {
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val url = obj.optString("url").trim()
                    if (id.isEmpty() || url.isEmpty()) continue
                    val candidates = mutableListOf<String>()
                    val candArr = obj.optJSONArray("candidateIconUrls")
                    if (candArr != null) {
                        for (j in 0 until candArr.length()) {
                            val u = candArr.optString(j).trim()
                            if (u.isNotEmpty()) candidates.add(u)
                        }
                    }
                    val perms = LinkedHashMap<String, String>()
                    val permsObj = obj.optJSONObject("perAppPermissions")
                    if (permsObj != null) {
                        val keys = permsObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = permsObj.optString(k)
                            if (v.isNotEmpty()) perms[k] = v
                        }
                    }
                    val originHost = obj.optString("originHost")
                        .ifBlank { InstalledWebApp.parseHttpUri(url)?.host?.let(InstalledWebApp::normalizeHost).orEmpty() }
                    add(
                        InstalledWebApp(
                            id = id,
                            url = url,
                            startUrl = obj.optString("startUrl").ifBlank { url },
                            scope = obj.optString("scope"),
                            originHost = originHost,
                            name = obj.optString("name").ifBlank { originHost.ifBlank { "Web App" } },
                            detectedName = obj.optString("detectedName").ifBlank { obj.optString("name") },
                            customName = obj.optString("customName").takeIf { obj.has("customName") && !obj.isNull("customName") && it.isNotBlank() },
                            manifestUrl = obj.optString("manifestUrl").takeIf { obj.has("manifestUrl") && !obj.isNull("manifestUrl") && it.isNotBlank() },
                            iconPath = obj.optString("iconPath").takeIf { obj.has("iconPath") && !obj.isNull("iconPath") && it.isNotBlank() },
                            detectedIconPath = obj.optString("detectedIconPath").takeIf { obj.has("detectedIconPath") && !obj.isNull("detectedIconPath") && it.isNotBlank() },
                            detectedIconUrl = obj.optString("detectedIconUrl").takeIf { obj.has("detectedIconUrl") && !obj.isNull("detectedIconUrl") && it.isNotBlank() },
                            customIconSelected = obj.optBoolean("customIconSelected", false),
                            candidateIconUrls = candidates,
                            fullScreen = obj.optBoolean("fullScreen", true),
                            standalone = obj.optBoolean("standalone", true),
                            openExternalSeparately = obj.optBoolean("openExternalSeparately", true),
                            isolatedData = obj.optBoolean("isolatedData", false),
                            themeColorHex = obj.optString("themeColorHex").takeIf { obj.has("themeColorHex") && !obj.isNull("themeColorHex") && it.isNotBlank() },
                            backgroundColorHex = obj.optString("backgroundColorHex").takeIf { obj.has("backgroundColorHex") && !obj.isNull("backgroundColorHex") && it.isNotBlank() },
                            installedAtMs = obj.optLong("installedAtMs", 0L),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L),
                            lastLaunchedMs = obj.optLong("lastLaunchedMs", 0L),
                            perAppPermissions = perms
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
