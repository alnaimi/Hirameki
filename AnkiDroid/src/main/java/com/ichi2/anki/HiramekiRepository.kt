// SPDX-License-Identifier: GPL-3.0-or-later
package com.ichi2.anki

import android.content.Context
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import anki.import_export.ImportAnkiPackageOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.ichi2.anki.CollectionManager.withCol
import com.ichi2.anki.observability.undoableOp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import timber.log.Timber

/** Student endpoint of the local repository pilot, forwarded to the phone via adb reverse. */
internal object HiramekiRepository {
    private const val pilotEndpoint = "https://hirameki-library-pilot.onrender.com/api/decks"
    private val imports = Mutex()
    private data class Entry(val id: String, val title: String, val subject: String, val count: Int, val version: Int) {
        val name get() = "Hirameki::" + subject + "::" + title
    }

    private fun subscriptions(context: Context) = context.getSharedPreferences(
        "repository_" + CollectionManager.getCollectionDirectory().absolutePath.hashCode(), Context.MODE_PRIVATE,
    )

    private data class Source(val id: String, val name: String, val url: String) {
        fun subscription(deck: String) = if (id == "pilot") deck else "$id/$deck"
    }

    private fun sources(context: Context): List<Source> {
        val raw = subscriptions(context).getString("sources", null)
            ?: return listOf(Source("pilot", "مكتبة Hirameki", pilotEndpoint))
        val rows = JSONArray(raw)
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            Source(row.getString("id"), row.getString("name"), row.getString("url"))
        }
    }

    private fun saveSources(context: Context, list: List<Source>) {
        val rows = JSONArray()
        list.forEach { rows.put(JSONObject().put("id", it.id).put("name", it.name).put("url", it.url)) }
        check(subscriptions(context).edit().putString("sources", rows.toString()).commit())
    }

    private fun editSource(owner: DeckPicker, old: Source?, done: () -> Unit) {
        val form = LinearLayout(owner).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 12, 48, 8) }
        val name = EditText(owner).apply { hint = "اسم المستودع"; setSingleLine(); setText(old?.name.orEmpty()) }
        val address = EditText(owner).apply {
            hint = "https://school.example/api/decks"; setSingleLine(); setText(old?.url.orEmpty())
            textDirection = android.view.View.TEXT_DIRECTION_LTR
        }
        form.addView(name); form.addView(address)
        val dialog = MaterialAlertDialogBuilder(owner).setTitle(if (old == null) "إضافة مستودع" else "تعديل عنوان المستودع")
            .setView(form).setPositiveButton("حفظ", null).setNegativeButton("إلغاء", null)
            .apply {
                if (old != null) setNeutralButton("إزالة المصدر") { _, _ ->
                    MaterialAlertDialogBuilder(owner).setMessage("ستتوقف تحديثات هذا المصدر وتبقى البطاقات على الجهاز. هل تريد إزالته؟")
                        .setNegativeButton("إلغاء", null).setPositiveButton("إزالة") { _, _ ->
                            val prefs = subscriptions(owner)
                            val remaining = sources(owner).filterNot { it.id == old.id }
                            val edit = prefs.edit()
                            for (key in prefs.all.keys) {
                                val sub = key.removePrefix("pause/")
                                if (sub == old.subscription(sub.substringAfterLast('/')) && sub.substringAfterLast('/').matches(Regex("[a-f0-9]{32}"))) edit.remove(key)
                            }
                            edit.apply()
                            saveSources(owner, remaining)
                            done()
                        }.show()
                }
            }.show()
        dialog.getButton(-1).setOnClickListener {
            val label = name.text.toString().trim()
            if (label.isEmpty()) { name.error = "اكتب اسم المستودع"; return@setOnClickListener }
            val url = address.text.toString().trim().trimEnd('/').toHttpUrlOrNull()
            if (url == null || url.username.isNotEmpty() || url.password.isNotEmpty() ||
                url.query != null || url.fragment != null ||
                (url.scheme != "https" && url.host !in setOf("127.0.0.1", "localhost", "::1"))) {
                address.error = "أدخل رابط HTTPS أو رابط التجربة المحلية"; return@setOnClickListener
            }
            val endpoint = if (url.encodedPath == "/") url.newBuilder().addPathSegments("api/decks").build().toString()
                else url.toString().trimEnd('/')
            val all = sources(owner).toMutableList()
            if (all.any { it.id != old?.id && it.url == endpoint }) {
                address.error = "هذا المستودع مضاف بالفعل"; return@setOnClickListener
            }
            val source = Source(old?.id ?: UUID.randomUUID().toString(), label, endpoint)
            if (old == null) all.add(source) else all[all.indexOfFirst { it.id == old.id }] = source
            saveSources(owner, all)
            dialog.dismiss()
            done()
        }
    }

    private fun <T> download(source: Source, path: String, read: (java.io.InputStream) -> T): T {
        val connection = URL(source.url + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = false
            check(connection.responseCode == 200) { "تعذّر تحميل الحزمة من المستودع." }
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun catalog(source: Source): List<Entry> = withContext(Dispatchers.IO) {
        val rows = download(source, "") { JSONArray(it.bufferedReader().readText()) }
        (0 until rows.length()).map { index ->
            val d = rows.getJSONObject(index)
            Entry(d.getString("id"), d.getString("title"), d.getString("subject"), d.getInt("count"), d.getInt("version"))
                .also { require(it.id.matches(Regex("[a-f0-9]{32}")) && it.version > 0) }
        }
    }

    private suspend fun install(context: Context, source: Source, entry: Entry): Boolean = imports.withLock {
        val prefs = subscriptions(context)
        val key = source.subscription(entry.id)
        check(sources(context).none { it.id != source.id && prefs.contains(it.subscription(entry.id)) }) {
            "هذه الحزمة مشتركة بالفعل من مستودع آخر."
        }
        if (prefs.getInt(key, 0) >= entry.version) return@withLock false
        val file = File.createTempFile("repository-", ".apkg", context.cacheDir)
        try {
            withContext(Dispatchers.IO) {
                download(source, "/" + entry.id + "/package") { input -> file.outputStream().use { input.copyTo(it) } }
            }
            if (source !in sources(context) || prefs.getBoolean("pause/$key", false)) return@withLock false
            val response = withCol { importAnkiPackage(file.absolutePath, ImportAnkiPackageOptions.getDefaultInstance()) }
            undoableOp { response.changes }
            check(response.log.conflictingCount == 0 && response.log.missingNotetypeCount == 0 &&
                response.log.missingDeckCount == 0 && response.log.emptyFirstFieldCount == 0) {
                "تعارضت بعض البطاقات مع المجموعة. بقي الإصدار قيد التحديث."
            }
            check(prefs.edit().putInt(key, entry.version).commit())
            true
        } finally {
            file.delete()
        }
    }

    suspend fun refresh(context: Context): Boolean {
        val prefs = subscriptions(context)
        if (prefs.all.isEmpty()) return false
        var changed = false
        val keys = prefs.all.keys
        for (source in sources(context)) {
            val subscribed = keys.any { key ->
                val deck = key.substringAfterLast('/')
                deck.matches(Regex("[a-f0-9]{32}")) && key == source.subscription(deck) && !prefs.getBoolean("pause/$key", false)
            }
            if (!subscribed) continue
            try {
                for (entry in catalog(source)) {
                    val key = source.subscription(entry.id)
                    if (prefs.contains(key) && !prefs.getBoolean("pause/$key", false) && install(context, source, entry)) changed = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Repository update deferred for %s", source.name)
            }
        }
        return changed
    }

    fun browse(owner: DeckPicker, study: (String) -> Unit) {
        fun run(action: suspend () -> Unit) {
            owner.lifecycleScope.launch {
                try {
                    action()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(owner, "تعذّر الوصول إلى مكتبة الحزم: " + e.localizedMessage, Toast.LENGTH_LONG).show()
                }
            }
        }
        fun show(source: Source) = run {
            val entries = catalog(source)
            val prefs = subscriptions(owner)
            val labels = entries.map {
                it.subject + " · " + it.title + (if (prefs.contains(source.subscription(it.id))) "  ✓" else "")
            }.toTypedArray()
            MaterialAlertDialogBuilder(owner).setTitle(source.name)
                .setItems(labels) { _, pos ->
                    val entry = entries[pos]
                    val key = source.subscription(entry.id)
                    val version = prefs.getInt(key, 0)
                    val dialog = MaterialAlertDialogBuilder(owner).setTitle(entry.title)
                        .setMessage(entry.subject + " · عدد البطاقات " + entry.count + " · الإصدار " + entry.version +
                            (if (version > 0) "\nالإصدار المثبّت " + version else ""))
                        .setNegativeButton("إغلاق", null)
                    if (version > 0) {
                        val paused = prefs.getBoolean("pause/$key", false)
                        dialog.setNeutralButton(if (paused) "استئناف تحديث الحزمة" else "إيقاف تحديث الحزمة") { _, _ ->
                            prefs.edit().putBoolean("pause/$key", !paused).apply()
                        }
                        dialog.setPositiveButton("دراسة الحزمة") { _, _ -> study(entry.name) }
                    } else {
                        dialog.setPositiveButton("اشترك ونزّل") { _, _ ->
                            run {
                                install(owner, source, entry)
                                owner.updateDeckList()
                                MaterialAlertDialogBuilder(owner).setTitle(entry.title).setMessage("اكتمل الاشتراك والتنزيل.")
                                    .setPositiveButton("دراسة الحزمة") { _, _ -> study(entry.name) }
                                    .setNegativeButton("إغلاق", null).show()
                            }
                        }
                    }
                    dialog.show()
                }.setNegativeButton("إغلاق", null).show()
        }
        val list = sources(owner)
        MaterialAlertDialogBuilder(owner).setTitle("مستودعات الحزم")
            .setItems(list.map { it.name }.toTypedArray()) { _, index -> show(list[index]) }
            .setPositiveButton("إضافة مستودع") { _, _ -> editSource(owner, null) { browse(owner, study) } }
            .setNeutralButton("تعديل مستودع") { _, _ ->
                MaterialAlertDialogBuilder(owner).setTitle("اختر المستودع")
                    .setItems(list.map { it.name }.toTypedArray()) { _, i -> editSource(owner, list[i]) { browse(owner, study) } }.show()
            }.setNegativeButton("إغلاق", null).show()
    }
}
