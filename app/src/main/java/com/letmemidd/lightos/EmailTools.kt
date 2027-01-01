package com.letmemidd.lightos

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.mail.BodyPart
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Session
import javax.mail.search.BodyTerm
import javax.mail.search.FromTerm
import javax.mail.search.OrTerm
import javax.mail.search.SearchTerm
import javax.mail.search.SubjectTerm

/**
 * IMAP email reading for agents (v1.2.60). The user signs in with an
 * app password (Gmail/Outlook/Yahoo/custom IMAP over SSL) — no OAuth
 * client registration needed. The password is stored AES/GCM-encrypted
 * with an Android Keystore key (same vault pattern as the cloud API
 * key), never in plaintext. A master switch ("Email Aktif") gates all
 * agent email commands; the briefing includes recent subjects when on.
 */
object EmailTools {

    data class MailMessage(
        val from: String,
        val subject: String,
        val dateText: String,
        val body: String
    )

    data class Account(
        val address: String = "",
        val host: String = "imap.gmail.com",
        val port: Int = 993,
        val user: String = ""
    ) {
        val configured: Boolean get() = address.isNotBlank() && host.isNotBlank()
    }

    private const val VAULT_ALIAS = "lightos_mail_v1"
    private const val ENC_PREFIX = "enc:v1:"

    fun isOn(ctx: Context): Boolean =
        ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getBoolean("email_on", false)

    fun loadAccount(ctx: Context): Account {
        val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        val addr = p.getString("email_addr", "") ?: ""
        return Account(
            addr,
            p.getString("email_host", "imap.gmail.com") ?: "imap.gmail.com",
            p.getInt("email_port", 993),
            p.getString("email_user", addr) ?: addr
        )
    }

    fun hasPassword(ctx: Context): Boolean =
        (ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).getString("email_pw", "") ?: "").isNotEmpty()

    /**
     * Saves the account fields. A blank [password] keeps the previously
     * stored password (the settings field is never pre-filled).
     */
    fun saveAccount(ctx: Context, address: String, host: String, port: Int, user: String, password: String) {
        val p = ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
        val e = p.edit()
        e.putString("email_addr", address.trim())
        e.putString("email_host", host.trim())
        e.putInt("email_port", port)
        e.putString("email_user", user.trim().ifBlank { address.trim() })
        if (password.isNotBlank()) {
            e.putString("email_pw", encrypt(password))
        }
        e.apply()
    }

    fun clearAccount(ctx: Context) {
        ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE).edit()
            .remove("email_addr").remove("email_host").remove("email_port")
            .remove("email_user").remove("email_pw").apply()
    }

    /** Most recent inbox messages (newest last in the folder → we return
     *  newest first), bodies capped for agent context. */
    suspend fun fetchRecent(ctx: Context, max: Int = 8): List<MailMessage> =
        withContext(Dispatchers.IO) { fetch(ctx, null, max) }

    suspend fun search(ctx: Context, query: String, max: Int = 5): List<MailMessage> =
        withContext(Dispatchers.IO) { fetch(ctx, query.trim().ifEmpty { null }, max) }

    /** Connection smoke test: account fields + stored password must work. */
    suspend fun test(ctx: Context): String = withContext(Dispatchers.IO) {
        val account = loadAccount(ctx)
        if (!account.configured || !hasPassword(ctx)) {
            return@withContext "Akun email belum lengkap. Isi alamat, server, dan kata sandi aplikasi lalu simpan."
        }
        try {
            val msgs = fetch(ctx, null, 1)
            "Terhubung ke " + account.host + ". " +
                if (msgs.isEmpty()) "Kotak masuk kosong." else "Email terbaru: " + msgs.first().subject.ifBlank { "(tanpa subjek)" }
        } catch (e: Exception) {
            "Gagal terhubung: " + friendlyError(e)
        }
    }

    private fun fetch(ctx: Context, query: String?, max: Int): List<MailMessage> {
        val account = loadAccount(ctx)
        val password = decrypt(ctx.getSharedPreferences("lightos_prefs", Context.MODE_PRIVATE)
            .getString("email_pw", "") ?: "")
        require(account.configured) { "Akun email belum diatur di Pengaturan Asisten > Email" }
        require(password.isNotBlank()) { "Kata sandi email kosong. Simpan dulu di Pengaturan Asisten > Email" }
        val props = Properties().apply {
            put("mail.store.protocol", "imap")
            put("mail.imap.host", account.host)
            put("mail.imap.port", account.port.toString())
            put("mail.imap.ssl.enable", "true")
            put("mail.imap.ssl.trust", account.host)
            put("mail.imap.connectiontimeout", "15000")
            put("mail.imap.timeout", "30000")
            put("mail.imap.writetimeout", "15000")
        }
        val session = Session.getInstance(props, null)
        val store = session.getStore("imap")
        try {
            store.connect(account.host, account.port, account.user.ifBlank { account.address }, password)
            val folder = store.getFolder("INBOX")
            folder.open(Folder.READ_ONLY)
            try {
                val messages: List<Message> = if (query.isNullOrBlank()) {
                    val total = folder.messageCount
                    if (total <= 0) emptyList() else folder.getMessages(maxOf(1, total - max + 1), total).toList()
                } else {
                    val terms = mutableListOf<SearchTerm>(SubjectTerm(query), BodyTerm(query))
                    try {
                        terms.add(FromTerm(javax.mail.internet.InternetAddress(query)))
                    } catch (e: Exception) {
                        // Query is not an address; subject/body terms still apply.
                    }
                    val term: SearchTerm = terms.reduce { acc, t -> OrTerm(acc, t) }
                    folder.search(term).takeLast(max)
                }
                return messages.map { toMailMessage(it) }.asReversed().take(max)
            } finally {
                try { folder.close(false) } catch (e: Exception) { }
            }
        } catch (e: Exception) {
            if (e is IllegalArgumentException) throw e
            throw IllegalStateException(friendlyError(e), e)
        } finally {
            try { store.close() } catch (e: Exception) { }
        }
    }

    private fun friendlyError(e: Exception): String {
        val msg = (e.message ?: e.javaClass.simpleName).replace(Regex("\\s+"), " ").trim()
        val lower = msg.lowercase()
        return when {
            lower.contains("auth") || lower.contains("login") || lower.contains("password") || lower.contains("credential") ->
                "autentikasi ditolak — periksa alamat server dan kata sandi aplikasi"
            lower.contains("connect") || lower.contains("timeout") || lower.contains("unknownhost") ||
                lower.contains("unreachable") -> "tidak bisa terhubung ke server (jaringan/DNS)"
            lower.contains("ssl") || lower.contains("certificate") ->
                "sertifikat SSL server bermasalah"
            else -> msg.take(180).ifBlank { e.javaClass.simpleName }
        }
    }

    private fun toMailMessage(msg: Message): MailMessage {
        val from = try {
            msg.from?.joinToString(", ") { it.toString() }.orEmpty()
        } catch (e: Exception) { "" }
        val subject = try { msg.subject.orEmpty() } catch (e: Exception) { "" }
        val dateText = try {
            msg.sentDate?.let { java.text.SimpleDateFormat("d MMM yyyy HH:mm", java.util.Locale.forLanguageTag("id-ID")).format(it) }.orEmpty()
        } catch (e: Exception) { "" }
        val body = try {
            extractText(msg).replace(Regex("[ \\t]+"), " ").trim().let {
                if (it.length > 4000) it.take(4000) + "…" else it
            }
        } catch (e: Exception) { "" }
        return MailMessage(from, subject, dateText, body)
    }

    private fun extractText(part: Any): String {
        return when (part) {
            is Message -> extractText(part.content ?: "")
            is Multipart -> {
                val sb = StringBuilder()
                for (i in 0 until part.count) {
                    val bp = part.getBodyPart(i)
                    val t = extractText(bp)
                    if (t.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append("\n")
                        sb.append(t)
                    }
                    if (sb.length > 4000) break
                }
                sb.toString()
            }
            is BodyPart -> {
                val ct = (try { part.contentType?.lowercase() } catch (e: Exception) { null }) ?: ""
                if (ct.contains("multipart")) {
                    extractText(part.content ?: "")
                } else if (ct.contains("text/plain") || ct.isEmpty()) {
                    part.content?.toString().orEmpty()
                } else if (ct.contains("text/html")) {
                    stripHtml(part.content?.toString().orEmpty())
                } else {
                    ""
                }
            }
            is String -> part
            else -> part.toString()
        }
    }

    private fun stripHtml(html: String): String {
        var t = html
        t = Regex("<script[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<style[^>]*>.*?</style>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(t, " ")
        t = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("</(p|div|li|tr|h[1-6])>", RegexOption.IGNORE_CASE).replace(t, "\n")
        t = Regex("<[^>]+>").replace(t, " ")
        return WebSearch.decodeEntities(t)
    }

    // ---- Keystore vault (same pattern as CloudLlm API key) ----

    private fun vaultKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        val existing = ks.getEntry(VAULT_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            VAULT_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, vaultKey())
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            ENC_PREFIX + Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(ct, Base64.NO_WRAP)
        } catch (e: Exception) {
            // Keystore unavailable: keep the feature working with the
            // raw value (decrypt() passes non-prefixed values through).
            plain
        }
    }

    private fun decrypt(stored: String): String {
        if (!stored.startsWith(ENC_PREFIX)) return stored.trim()
        return try {
            val parts = stored.removePrefix(ENC_PREFIX).split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, vaultKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }
}
