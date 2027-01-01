package app.breeze.browser.browser.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import app.breeze.browser.browser.privacy.SiteSecurityValidator
import app.breeze.browser.data.SavedCredential
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import java.util.Base64
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class VaultStatus(val label: String) {
    EMPTY("Ready · Keystore AES-256"),
    ENCRYPTED("Encrypted · Keystore AES-256"),
    KEY_INVALIDATED("Key invalidated · Action required"),
    MIGRATION_FAILED("Migration pending · Legacy preserved")
}

data class VaultLoadResult(
    val credentials: List<SavedCredential>,
    val status: VaultStatus,
    val legacyPreserved: Boolean = false,
    val errorMessage: String? = null
)

class VaultInvalidatedException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface VaultCrypto {
    @Throws(VaultInvalidatedException::class, Exception::class)
    fun encrypt(plaintext: String): String

    @Throws(VaultInvalidatedException::class, Exception::class)
    fun decrypt(payload: String): String

    fun recreateKey(): Boolean

    fun deleteKey(): Boolean
}

/**
 * Android Keystore-backed AES-256-GCM cipher.
 * Uses random 96-bit IVs and 128-bit authentication tags per encryption call.
 * Uses java.util.Base64 (API 26+) so encoding/decoding works identically on Android and JVM tests.
 */
class AndroidKeystoreVaultCrypto(
    private val keyAlias: String
) : VaultCrypto {

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = try {
            ks.getKey(keyAlias, null) as? SecretKey
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw VaultInvalidatedException("Security key invalidated after lock screen change.", e)
        } catch (e: UnrecoverableKeyException) {
            throw VaultInvalidatedException("Security key cannot be recovered.", e)
        }
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            builder.setUnlockedDeviceRequired(true)
        }
        generator.init(builder.build())
        return generator.generateKey()
    }

    override fun encrypt(plaintext: String): String {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.ENCRYPT_MODE, key)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw VaultInvalidatedException("Security key invalidated.", e)
        }
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder()
        return "$PREFIX_V2${encoder.encodeToString(iv)}:${encoder.encodeToString(ciphertext)}"
    }

    override fun decrypt(payload: String): String {
        if (!payload.startsWith(PREFIX_V2)) {
            throw IllegalArgumentException("Unsupported vault payload format.")
        }
        val body = payload.removePrefix(PREFIX_V2)
        val sep = body.indexOf(':')
        if (sep <= 0 || sep >= body.lastIndex) {
            throw IllegalArgumentException("Malformed vault payload.")
        }
        val decoder = Base64.getDecoder()
        val iv = decoder.decode(body.substring(0, sep))
        val ciphertext = decoder.decode(body.substring(sep + 1))

        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        try {
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plain = cipher.doFinal(ciphertext)
            return String(plain, Charsets.UTF_8)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw VaultInvalidatedException("Security key invalidated.", e)
        } catch (e: UnrecoverableKeyException) {
            throw VaultInvalidatedException("Security key cannot be recovered.", e)
        } catch (e: AEADBadTagException) {
            throw SecurityException("Encrypted vault integrity check failed.", e)
        }
    }

    override fun recreateKey(): Boolean {
        return try {
            deleteKey()
            getOrCreateKey()
            true
        } catch (_: Exception) {
            false
        }
    }

    override fun deleteKey(): Boolean {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(keyAlias)) {
                ks.deleteEntry(keyAlias)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        const val PREFIX_V2 = "v2:"
    }
}

/**
 * Pure Kotlin encrypted credential codec & safe migration engine.
 * Guarantees legacy plaintext data is never removed until encrypted payload is written
 * and verified via decrypt round-trip. Never logs secrets.
 */
object CredentialVaultCodec {

    fun encodeJson(items: List<SavedCredential>): String {
        val sb = StringBuilder()
        sb.append('[')
        items.forEachIndexed { idx, c ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":\"").append(escapeJsonString(c.id)).append("\",")
            sb.append("\"host\":\"").append(escapeJsonString(c.host)).append("\",")
            sb.append("\"username\":\"").append(escapeJsonString(c.username)).append("\",")
            sb.append("\"password\":\"").append(escapeJsonString(c.password)).append("\",")
            sb.append("\"updatedAtMs\":").append(c.updatedAtMs)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decodeJson(raw: String): List<SavedCredential> {
        if (raw.isBlank()) return emptyList()
        val parsed = SimpleJsonReader(raw).parseArrayOfObjects()
        return buildList(parsed.size) {
            for (obj in parsed) {
                val id = (obj["id"] as? String).orEmpty().trim()
                val host = (obj["host"] as? String).orEmpty().trim()
                val user = (obj["username"] as? String).orEmpty()
                val pass = (obj["password"] as? String).orEmpty()
                val updated = (obj["updatedAtMs"] as? Number)?.toLong() ?: 0L
                if (id.isNotEmpty() && host.isNotEmpty()) {
                    add(
                        SavedCredential(
                            id = id,
                            host = host,
                            username = user,
                            password = pass,
                            updatedAtMs = updated
                        )
                    )
                }
            }
        }
    }

    internal fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    private class SimpleJsonReader(private val src: String) {
        private var pos = 0

        fun parseArrayOfObjects(): List<Map<String, Any?>> {
            skipWs()
            expect('[')
            val out = mutableListOf<Map<String, Any?>>()
            skipWs()
            if (peek() == ']') {
                pos++
                return out
            }
            while (true) {
                skipWs()
                out.add(parseObject())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        break
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in credential JSON")
                }
            }
            return out
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                skipWs()
                val value = parseValue()
                map[key] = value
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        break
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' in object")
                }
            }
            return map
        }

        private fun parseValue(): Any? {
            skipWs()
            return when (val ch = peek()) {
                '"' -> parseString()
                '{' -> parseObject()
                '[' -> parseGenericArray()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char '$ch' in JSON")
            }
        }

        private fun parseGenericArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; break }
                    else -> throw IllegalArgumentException("Expected ',' or ']'")
                }
            }
            return list
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] in setOf('.', 'e', 'E', '+', '-'))) {
                pos++
            }
            val rawNum = src.substring(start, pos)
            return if (rawNum.contains('.') || rawNum.contains('e', true)) {
                rawNum.toDouble()
            } else {
                rawNum.toLong()
            }
        }

        private fun expectLiteral(lit: String) {
            if (!src.startsWith(lit, pos)) throw IllegalArgumentException("Expected $lit")
            pos += lit.length
        }

        private fun expect(c: Char) {
            if (pos >= src.length || src[pos] != c) throw IllegalArgumentException("Expected '$c'")
            pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }

    fun saveEncrypted(
        items: List<SavedCredential>,
        crypto: VaultCrypto,
        writeEncrypted: (String) -> Boolean,
        readBackEncrypted: () -> String?
    ): VaultStatus {
        return try {
            val json = encodeJson(items)
            val encrypted = crypto.encrypt(json)
            val decryptedCheck = decodeJson(crypto.decrypt(encrypted))
            if (decryptedCheck != items) {
                return VaultStatus.MIGRATION_FAILED
            }
            if (!writeEncrypted(encrypted)) {
                return VaultStatus.MIGRATION_FAILED
            }
            val persisted = readBackEncrypted() ?: return VaultStatus.MIGRATION_FAILED
            val persistedVerify = decodeJson(crypto.decrypt(persisted))
            if (persistedVerify != items) {
                return VaultStatus.MIGRATION_FAILED
            }
            if (items.isEmpty()) VaultStatus.EMPTY else VaultStatus.ENCRYPTED
        } catch (_: VaultInvalidatedException) {
            VaultStatus.KEY_INVALIDATED
        } catch (_: Exception) {
            VaultStatus.MIGRATION_FAILED
        }
    }

    /**
     * Loads credentials from the encrypted vault, or performs safe verified migration from
     * legacy plaintext storage. On any encryption/verification/write failure, legacy plaintext
     * is preserved untouched.
     */
    fun loadAndMigrate(
        encryptedRaw: String?,
        legacyPlaintextRaw: String?,
        crypto: VaultCrypto,
        writeEncrypted: (String) -> Boolean,
        readBackEncrypted: () -> String?,
        removeLegacy: () -> Boolean
    ): VaultLoadResult {
        if (!encryptedRaw.isNullOrBlank()) {
            return try {
                val decoded = decodeJson(crypto.decrypt(encryptedRaw))
                VaultLoadResult(
                    credentials = decoded,
                    status = if (decoded.isEmpty()) VaultStatus.EMPTY else VaultStatus.ENCRYPTED,
                    legacyPreserved = !legacyPlaintextRaw.isNullOrBlank()
                )
            } catch (e: VaultInvalidatedException) {
                VaultLoadResult(
                    credentials = emptyList(),
                    status = VaultStatus.KEY_INVALIDATED,
                    legacyPreserved = !legacyPlaintextRaw.isNullOrBlank(),
                    errorMessage = "Device security key invalidated. Reset vault key to store new passwords."
                )
            } catch (_: Exception) {
                // If an unmigrated legacy copy still exists, preserve it safely and surface failure.
                val fallback = runCatching {
                    if (!legacyPlaintextRaw.isNullOrBlank()) decodeJson(legacyPlaintextRaw) else emptyList()
                }.getOrDefault(emptyList())
                VaultLoadResult(
                    credentials = fallback,
                    status = VaultStatus.MIGRATION_FAILED,
                    legacyPreserved = !legacyPlaintextRaw.isNullOrBlank(),
                    errorMessage = "Could not decrypt saved vault. Existing data was kept untouched."
                )
            }
        }

        if (!legacyPlaintextRaw.isNullOrBlank()) {
            val legacyItems = try {
                decodeJson(legacyPlaintextRaw)
            } catch (_: Exception) {
                return VaultLoadResult(
                    credentials = emptyList(),
                    status = VaultStatus.MIGRATION_FAILED,
                    legacyPreserved = true,
                    errorMessage = "Could not parse legacy saved passwords; original data preserved."
                )
            }

            if (legacyItems.isEmpty()) {
                removeLegacy()
                return VaultLoadResult(emptyList(), VaultStatus.EMPTY)
            }

            val writeStatus = saveEncrypted(
                items = legacyItems,
                crypto = crypto,
                writeEncrypted = writeEncrypted,
                readBackEncrypted = readBackEncrypted
            )
            if (writeStatus == VaultStatus.ENCRYPTED || writeStatus == VaultStatus.EMPTY) {
                removeLegacy()
                return VaultLoadResult(
                    credentials = legacyItems,
                    status = VaultStatus.ENCRYPTED,
                    legacyPreserved = false
                )
            }
            return VaultLoadResult(
                credentials = legacyItems,
                status = writeStatus,
                legacyPreserved = true,
                errorMessage = if (writeStatus == VaultStatus.KEY_INVALIDATED) {
                    "Keystore key invalidated during migration; original logins preserved."
                } else {
                    "Encrypted migration failed verification; original logins preserved."
                }
            )
        }

        return VaultLoadResult(emptyList(), VaultStatus.EMPTY)
    }
}

enum class PasswordStrength(val label: String) {
    WEAK("Weak"),
    FAIR("Fair"),
    STRONG("Strong")
}

/**
 * Pure Kotlin helpers for strict autofill origin verification, password generation,
 * reuse detection, and confirmed export formatting. Zero secret logging.
 */
object PasswordSecurityHelper {

    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}"

    /**
     * Strict HTTPS exact-origin host matching for autofill.
     * Rejects HTTP, file/javascript/blank URLs, invalid hosts, and unrelated or suffix-spoofed domains.
     */
    fun isStrictOriginMatch(savedHostOrUrl: String, activePageUrl: String): Boolean {
        val pageTrimmed = activePageUrl.trim()
        val uri = try {
            URI(pageTrimmed)
        } catch (_: Exception) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return false

        val savedTrimmed = savedHostOrUrl.trim()
        if (savedTrimmed.isEmpty()) return false
        val savedScheme = extractExplicitScheme(savedTrimmed)
        if (savedScheme != null && !savedScheme.equals("https", ignoreCase = true)) {
            return false
        }

        val activeHost = SiteSecurityValidator.normalizeAndValidateHost(uri.host.orEmpty())
        val savedHost = SiteSecurityValidator.normalizeAndValidateHost(savedTrimmed)
        if (activeHost.isEmpty() || savedHost.isEmpty()) return false

        val savedPort = extractExplicitPort(savedTrimmed) ?: 443
        val activePort = if (uri.port > 0) uri.port else 443
        if (savedPort != activePort) return false

        return savedHost == activeHost
    }

    private fun extractExplicitScheme(raw: String): String? {
        val idx = raw.indexOf("://")
        if (idx <= 0) return null
        return raw.substring(0, idx).trim().lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }
    }

    private fun extractExplicitPort(raw: String): Int? {
        val trimmed = raw.trim()
        return try {
            if (trimmed.contains("://")) {
                val p = URI(trimmed).port
                if (p > 0) p else null
            } else {
                val portStr = trimmed.substringAfter(':', "").substringBefore('/')
                portStr.toIntOrNull()?.takeIf { it in 1..65535 }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun generateStrongPassword(
        length: Int = 16,
        includeSymbols: Boolean = true,
        random: SecureRandom = SecureRandom()
    ): String {
        val safeLen = length.coerceIn(12, 32)
        val pools = buildList {
            add(UPPER)
            add(LOWER)
            add(DIGITS)
            if (includeSymbols) add(SYMBOLS)
        }
        val allChars = pools.joinToString("")
        val chars = ArrayList<Char>(safeLen)
        pools.forEach { pool ->
            chars.add(pool[random.nextInt(pool.length)])
        }
        while (chars.size < safeLen) {
            chars.add(allChars[random.nextInt(allChars.length)])
        }
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    fun assessPasswordStrength(password: String): PasswordStrength {
        if (password.length < 8) return PasswordStrength.WEAK
        var classes = 0
        if (password.any { it.isLowerCase() }) classes++
        if (password.any { it.isUpperCase() }) classes++
        if (password.any { it.isDigit() }) classes++
        if (password.any { !it.isLetterOrDigit() }) classes++
        return when {
            password.length >= 12 && classes >= 3 -> PasswordStrength.STRONG
            password.length >= 8 && classes >= 2 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    /**
     * Returns map of credentialId -> total entries sharing that exact password (only when > 1).
     * Hashes passwords with SHA-256 in memory for grouping.
     */
    fun findReusedCredentialIds(credentials: List<SavedCredential>): Map<String, Int> {
        if (credentials.size < 2) return emptyMap()
        val digest = MessageDigest.getInstance("SHA-256")
        val buckets = HashMap<String, MutableList<SavedCredential>>()
        for (cred in credentials) {
            if (cred.password.isEmpty()) continue
            val key = Base64.getEncoder().encodeToString(
                digest.digest(cred.password.toByteArray(Charsets.UTF_8))
            )
            buckets.getOrPut(key) { mutableListOf() }.add(cred)
        }
        val reused = HashMap<String, Int>()
        buckets.values.forEach { group ->
            if (group.size > 1) {
                group.forEach { c -> reused[c.id] = group.size }
            }
        }
        return reused
    }

    fun buildCredentialExportJson(credentials: List<SavedCredential>, exportedAtMs: Long): String {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"schema\": \"breeze_passwords_export_v1\",\n")
        sb.append("  \"exportedAtMs\": ").append(exportedAtMs).append(",\n")
        sb.append("  \"warning\": \"Unencrypted export. Store safely and delete after importing.\",\n")
        sb.append("  \"credentials\": [\n")
        credentials.forEachIndexed { idx, c ->
            sb.append("    {\n")
            sb.append("      \"host\": \"").append(CredentialVaultCodec.escapeJsonString(c.host)).append("\",\n")
            sb.append("      \"username\": \"").append(CredentialVaultCodec.escapeJsonString(c.username)).append("\",\n")
            sb.append("      \"password\": \"").append(CredentialVaultCodec.escapeJsonString(c.password)).append("\",\n")
            sb.append("      \"updatedAtMs\": ").append(c.updatedAtMs).append('\n')
            sb.append("    }")
            if (idx < credentials.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("  ]\n")
        sb.append('}')
        return sb.toString()
    }

    /**
     * Exports saved credentials using standard browser-compatible RFC-4180 CSV columns
     * (name,url,username,password,note) so round-trip imports preserve exact passwords.
     */
    fun buildCredentialExportCsv(credentials: List<SavedCredential>): String {
        val sb = StringBuilder()
        sb.append("name,url,username,password,note\n")
        for (c in credentials) {
            val cleanHost = normalizeCredentialHost(c.host).ifBlank { c.host.trim() }
            val urlValue = if (cleanHost.contains("://")) cleanHost else "https://$cleanHost"
            sb.append(escapeCsvField(cleanHost)).append(',')
            sb.append(escapeCsvField(urlValue)).append(',')
            sb.append(escapeCsvField(c.username)).append(',')
            sb.append(escapeCsvField(c.password)).append(',')
            sb.append(escapeCsvField("")).append('\n')
        }
        return sb.toString()
    }

    /**
     * Parses browser-exported password CSV files (Chrome, Firefox, Edge, Breeze).
     * Handles UTF-8 BOM, quoted commas/newlines, escaped quotes, and caps imports at 2000 rows.
     */
    fun parseCredentialImportCsv(
        rawCsv: String,
        idGenerator: () -> String,
        nowMs: Long = System.currentTimeMillis(),
        maxEntries: Int = 2000
    ): PasswordCsvParseResult {
        val cleaned = rawCsv.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return PasswordCsvParseResult(emptyList(), skippedRows = 0, errorMessage = "CSV file is empty")
        val rows = parseRfc4180Rows(cleaned, maxRows = maxEntries + 1)
        if (rows.isEmpty()) return PasswordCsvParseResult(emptyList(), skippedRows = 0, errorMessage = "No rows found in CSV file")

        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val urlIdx = header.indexOfFirst { it == "url" || it == "origin" || it == "site" || it == "host" || it == "hostname" }
        val nameIdx = header.indexOfFirst { it == "name" || it == "title" }
        val userIdx = header.indexOfFirst { it == "username" || it == "user" || it == "login" || it == "email" }
        val passIdx = header.indexOfFirst { it == "password" || it == "pass" }

        val hasHeader = urlIdx >= 0 || userIdx >= 0 || passIdx >= 0
        if (!hasHeader || passIdx < 0 || (urlIdx < 0 && nameIdx < 0)) {
            return PasswordCsvParseResult(
                credentials = emptyList(),
                skippedRows = 0,
                errorMessage = "Missing required CSV columns (url, username, password)"
            )
        }

        val effectiveUrlIdx = if (urlIdx >= 0) urlIdx else nameIdx
        val parsed = mutableListOf<SavedCredential>()
        var skipped = 0

        for (i in 1 until rows.size) {
            if (parsed.size >= maxEntries) break
            val row = rows[i]
            if (row.all { it.isBlank() }) continue
            val rawUrl = row.getOrNull(effectiveUrlIdx).orEmpty().trim()
            val rawUser = if (userIdx >= 0) row.getOrNull(userIdx).orEmpty().trim() else ""
            val rawPass = row.getOrNull(passIdx).orEmpty()
            val host = normalizeCredentialHost(rawUrl)
            if (host.isEmpty() || rawPass.isEmpty()) {
                skipped++
                continue
            }
            parsed.add(
                SavedCredential(
                    id = idGenerator(),
                    host = host,
                    username = rawUser,
                    password = rawPass,
                    updatedAtMs = nowMs
                )
            )
        }

        return PasswordCsvParseResult(
            credentials = parsed,
            skippedRows = skipped,
            errorMessage = if (parsed.isEmpty()) "No valid logins found in CSV file" else null
        )
    }

    private fun escapeCsvField(raw: String): String {
        val needsQuotes = raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (!needsQuotes) raw else "\"" + raw.replace("\"", "\"\"") + "\""
    }

    private fun parseRfc4180Rows(input: String, maxRows: Int): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val currentRow = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length && rows.size < maxRows) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if ((field.isNotEmpty() || currentRow.isNotEmpty()) && rows.size < maxRows) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }

    fun normalizeCredentialHost(rawHostOrUrl: String): String {
        val baseHost = SiteSecurityValidator.normalizeAndValidateHost(rawHostOrUrl)
        if (baseHost.isEmpty()) return ""
        val port = extractExplicitPort(rawHostOrUrl)
        return if (port != null && port != 443) "$baseHost:$port" else baseHost
    }

    fun findMatchingCredentials(
        credentials: List<SavedCredential>,
        activePageUrl: String
    ): List<SavedCredential> {
        val seenKeys = HashSet<String>()
        val matched = mutableListOf<SavedCredential>()
        for (cred in credentials) {
            if (!isStrictOriginMatch(cred.host, activePageUrl)) continue
            val normHost = normalizeCredentialHost(cred.host)
            val normUser = cred.username.trim()
            val key = "$normHost\u0000$normUser"
            if (seenKeys.add(key)) {
                matched.add(cred)
            }
        }
        return matched
    }

    fun upsertOrDetectDuplicate(
        credentials: List<SavedCredential>,
        hostOrUrl: String,
        rawUsername: String,
        password: String,
        idGenerator: () -> String,
        nowMs: Long
    ): CredentialUpsertResult {
        val normHost = normalizeCredentialHost(hostOrUrl).ifBlank { hostOrUrl.trim().lowercase() }
        val cleanUser = rawUsername.trim()
        val existingIdx = credentials.indexOfFirst {
            normalizeCredentialHost(it.host) == normHost &&
                it.username.trim() == cleanUser
        }
        if (existingIdx >= 0) {
            val existing = credentials[existingIdx]
            if (existing.password == password) {
                return CredentialUpsertResult(
                    updatedList = credentials,
                    outcome = CredentialUpsertOutcome.ALREADY_SAVED,
                    host = normHost,
                    username = cleanUser
                )
            }
            val updated = credentials.toMutableList()
            updated[existingIdx] = existing.copy(
                host = normHost,
                username = cleanUser,
                password = password,
                updatedAtMs = nowMs
            )
            return CredentialUpsertResult(
                updatedList = updated,
                outcome = CredentialUpsertOutcome.UPDATED,
                host = normHost,
                username = cleanUser
            )
        }
        val added = SavedCredential(
            id = idGenerator(),
            host = normHost,
            username = cleanUser,
            password = password,
            updatedAtMs = nowMs
        )
        return CredentialUpsertResult(
            updatedList = listOf(added) + credentials,
            outcome = CredentialUpsertOutcome.ADDED,
            host = normHost,
            username = cleanUser
        )
    }

    /**
     * Computes viewport-clamped anchor coordinates (px) for the compact Autofill popup,
     * placing it cleanly below the focused field or flipping above if space near the bottom/IME is tight.
     */
    fun computeAutofillPlacement(
        containerWidthPx: Int,
        containerHeightPx: Int,
        popupWidthPx: Int,
        popupHeightPx: Int,
        anchor: AutofillAnchorRect,
        topClearancePx: Int,
        bottomClearancePx: Int,
        edgeMarginPx: Int,
        gapPx: Int
    ): AutofillPlacement {
        if (containerWidthPx <= 0 || containerHeightPx <= 0) {
            return AutofillPlacement(xPx = edgeMarginPx, yPx = topClearancePx, placedAboveField = false)
        }
        val safeW = containerWidthPx
        val safeH = containerHeightPx
        val maxX = (safeW - popupWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        val anchorLeftPx = (anchor.leftRatio.coerceIn(0f, 1f) * safeW).toInt()
        val xPx = anchorLeftPx.coerceIn(edgeMarginPx, maxX)

        val fieldTopPx = (anchor.topRatio.coerceIn(0f, 1f) * safeH).toInt()
        val fieldBottomPx = (anchor.bottomRatio.coerceIn(0f, 1f) * safeH).toInt()
            .coerceAtLeast(fieldTopPx)

        val maxBottomAllowed = (safeH - bottomClearancePx - edgeMarginPx).coerceAtLeast(topClearancePx + popupHeightPx)
        val belowY = fieldBottomPx + gapPx
        val aboveY = fieldTopPx - gapPx - popupHeightPx

        return if (belowY + popupHeightPx <= maxBottomAllowed) {
            AutofillPlacement(
                xPx = xPx,
                yPx = belowY.coerceAtLeast(topClearancePx + edgeMarginPx),
                placedAboveField = false
            )
        } else if (aboveY >= topClearancePx + edgeMarginPx) {
            AutofillPlacement(
                xPx = xPx,
                yPx = aboveY,
                placedAboveField = true
            )
        } else {
            val clampedY = belowY.coerceIn(
                topClearancePx + edgeMarginPx,
                (maxBottomAllowed - popupHeightPx).coerceAtLeast(topClearancePx + edgeMarginPx)
            )
            AutofillPlacement(
                xPx = xPx,
                yPx = clampedY,
                placedAboveField = clampedY < fieldTopPx
            )
        }
    }

    /**
     * Returns true when a user modifies or clears a previously autofilled field and has matching
     * credentials for the active secure origin, allowing the autofill popup to reappear cleanly.
     */
    fun shouldReappearAfterEdit(
        hasPreviouslyAutofilledInTab: Boolean,
        isHttpsActivePage: Boolean,
        isIncognito: Boolean,
        autofillEnabled: Boolean,
        hasMatchingCredentials: Boolean
    ): Boolean = hasPreviouslyAutofilledInTab &&
        isHttpsActivePage &&
        !isIncognito &&
        autofillEnabled &&
        hasMatchingCredentials
}

enum class CredentialUpsertOutcome {
    ALREADY_SAVED,
    UPDATED,
    ADDED
}

data class CredentialUpsertResult(
    val updatedList: List<SavedCredential>,
    val outcome: CredentialUpsertOutcome,
    val host: String,
    val username: String
)

data class AutofillAnchorRect(
    val leftRatio: Float,
    val topRatio: Float,
    val rightRatio: Float,
    val bottomRatio: Float
)

data class AutofillPlacement(
    val xPx: Int,
    val yPx: Int,
    val placedAboveField: Boolean
)

data class PasswordCsvParseResult(
    val credentials: List<SavedCredential>,
    val skippedRows: Int,
    val errorMessage: String? = null
)
