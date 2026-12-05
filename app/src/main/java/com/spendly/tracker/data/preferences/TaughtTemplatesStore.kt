package com.spendly.tracker.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.spendly.parser.core.AmountFormat
import com.spendly.parser.core.MessageTemplate
import com.spendly.parser.core.TemplateField
import com.spendly.parser.core.TemplatePart
import com.spendly.parser.core.TransactionType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Message shapes the user taught (#279). One JSON list in preferences: there are a
 * handful per person, so no table and no migration to run on old phones.
 */
@Singleton
class TaughtTemplatesStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun all(): List<MessageTemplate> = stored().mapNotNull { it.toTemplate() }

    val allFlow: Flow<List<MessageTemplate>> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(all()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(all())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.distinctUntilChanged()

    fun forSender(sender: String): List<MessageTemplate> {
        val key = normalize(sender)
        return all().filter { it.senderKey == key }
    }

    /** Adds [template], dropping the ones listed in [replacing]: teaching a message again corrects it. */
    fun save(template: MessageTemplate, replacing: Collection<String> = emptyList()) = synchronized(LOCK) {
        write(stored().filter { it.id != template.id && it.id !in replacing } + template.toStored())
    }

    fun delete(id: String) = synchronized(LOCK) { write(stored().filter { it.id != id }) }

    /** The last decode: the list screen reads this for every row, and the JSON rarely changes. */
    @Volatile
    private var decoded: Pair<String, List<StoredTemplate>>? = null

    private fun stored(): List<StoredTemplate> {
        val raw = prefs.getString(KEY_TEMPLATES, null) ?: return emptyList()
        decoded?.takeIf { it.first == raw }?.let { return it.second }
        return try {
            JSON.decodeFromString(SERIALIZER, raw).also { decoded = raw to it }
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Couldn't read taught templates", e)
            emptyList()
        }
    }

    private fun write(templates: List<StoredTemplate>) {
        prefs.edit().putString(KEY_TEMPLATES, JSON.encodeToString(SERIALIZER, templates)).apply()
    }

    @Serializable
    private data class StoredTemplate(
        val id: String,
        val senderKey: String,
        val parts: List<StoredPart>,
        val type: String,
        val currency: String,
        val bankName: String,
        val amountFormat: String? = null,
        val fixedMerchant: String? = null,
        val version: Int = CURRENT_VERSION,
    )

    @Serializable
    private data class StoredPart(val field: String, val text: String = "")

    companion object {
        private const val TAG = "TaughtTemplatesStore"
        private const val PREFS_NAME = "taught_sms_templates"
        private const val KEY_TEMPLATES = "templates"
        private const val CURRENT_VERSION = 1

        /** Each change rewrites the whole list. */
        private val LOCK = Any()
        private val SERIALIZER = ListSerializer(StoredTemplate.serializer())
        private val JSON = Json { ignoreUnknownKeys = true }

        /**
         * "JD-KBLBNK-S" and "VM-KBLBNK" are one sender: drop the operator prefix
         * and the DLT suffix. Mirrors the parser-core template sender key.
         */
        fun normalize(sender: String): String =
            sender.trim().uppercase()
                .replace(Regex("^[A-Z0-9]{2}-"), "")
                .replace(Regex("-[A-Z]$"), "")

        private fun MessageTemplate.toStored() = StoredTemplate(
            id = id,
            senderKey = senderKey,
            parts = parts.map { StoredPart(it.field.name, it.text) },
            type = type.name,
            currency = currency,
            bankName = bankName,
            amountFormat = amountFormat?.name,
            fixedMerchant = fixedMerchant,
        )

        /** Null for a template this version can't fully understand: it reads nothing rather than misreads. */
        private fun StoredTemplate.toTemplate(): MessageTemplate? {
            if (version > CURRENT_VERSION || id.isBlank() || senderKey.isBlank()) return null
            if (currency.length != 3 || !currency.all { it in 'A'..'Z' }) return null
            val fields = parts.map { part ->
                val field = TemplateField.entries.firstOrNull { it.name == part.field } ?: return null
                TemplatePart(field, part.text)
            }
            if (fields.none { it.field == TemplateField.AMOUNT }) return null
            return MessageTemplate(
                id = id,
                senderKey = senderKey,
                parts = fields,
                type = TransactionType.entries.firstOrNull { it.name == type } ?: return null,
                currency = currency,
                bankName = bankName,
                amountFormat = amountFormat?.let { name ->
                    AmountFormat.entries.firstOrNull { it.name == name } ?: return null
                },
                fixedMerchant = fixedMerchant,
            )
        }
    }
}
