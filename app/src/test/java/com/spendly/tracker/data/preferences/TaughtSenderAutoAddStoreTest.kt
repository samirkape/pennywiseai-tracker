package com.spendly.tracker.data.preferences

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaughtSenderAutoAddStoreTest {
    private val store = TaughtSenderAutoAddStore(InMemoryPreferences())

    private val sender = "ZQTBNK"

    @Test
    fun `the third confirmation earns the offer, and not before`() {
        repeat(2) { store.recordConfirmation(sender) }
        assertFalse(store.state(sender).offerPending)
        store.recordConfirmation(sender)
        assertTrue(store.state(sender).offerPending)
    }

    @Test
    fun `Not now ends the offer for good`() {
        repeat(3) { store.recordConfirmation(sender) }
        store.dismissOffer(sender)
        assertFalse(store.state(sender).offerPending)
        store.recordConfirmation(sender)
        assertFalse(store.state(sender).offerPending)
        assertNull("still off", store.onSince(sender))
    }

    @Test
    fun `turning on answers the offer, and turning off does not bring it back`() {
        repeat(3) { store.recordConfirmation(sender) }
        store.turnOn(sender, now = 5_000L)
        assertEquals(5_000L, store.onSince(sender))
        assertFalse(store.state(sender).offerPending)
        store.turnOff(sender)
        assertNull(store.onSince(sender))
        assertFalse(store.state(sender).offerPending)
    }

    @Test
    fun `a key is used as given, and each key has its own count`() {
        store.recordConfirmation("ABCDEF")
        store.recordConfirmation("ABCDEF")
        assertEquals(2, store.state("ABCDEF").confirmed)
        assertEquals(0, store.state("OTHER").confirmed)
        assertEquals(TaughtTemplatesStore.normalize("XX-ABCDEF"), "ABCDEF")
    }

    @Test
    fun `a sender nobody switched on is off`() {
        assertNull(store.onSince("NEVERSEEN"))
    }

    private class InMemoryPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(values)

        override fun getString(key: String?, defValue: String?): String? =
            values[key] as? String ?: defValue

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            @Suppress("UNCHECKED_CAST")
            (values[key] as? MutableSet<String>) ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            values[key] as? Boolean ?: defValue

        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = Editor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) = Unit

        private inner class Editor : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clear = false

            override fun putString(key: String?, value: String?) = apply { pending[key!!] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) =
                apply { pending[key!!] = values }

            override fun putInt(key: String?, value: Int) = apply { pending[key!!] = value }
            override fun putLong(key: String?, value: Long) = apply { pending[key!!] = value }
            override fun putFloat(key: String?, value: Float) = apply { pending[key!!] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { pending[key!!] = value }
            override fun remove(key: String?) = apply { removals += key!! }
            override fun clear() = apply { clear = true }

            override fun commit(): Boolean {
                if (clear) values.clear()
                removals.forEach(values::remove)
                values.putAll(pending)
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}
