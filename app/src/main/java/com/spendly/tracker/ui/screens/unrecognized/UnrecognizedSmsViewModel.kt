package com.spendly.tracker.ui.screens.unrecognized

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.parser.core.AmountFormat
import com.spendly.parser.core.GenericTransactionExtractor
import com.spendly.parser.core.MessageTemplate
import com.spendly.parser.core.MessageTemplates
import com.spendly.parser.core.TransactionType
import com.spendly.parser.core.bank.BankParserFactory
import com.spendly.tracker.core.Constants
import com.spendly.tracker.core.Constants.Links
import com.spendly.tracker.data.database.entity.UnrecognizedSmsEntity
import com.spendly.tracker.data.manager.TaughtMessageBooker
import com.spendly.tracker.data.preferences.TaughtSenderAutoAddStore
import com.spendly.tracker.data.preferences.TaughtTemplatesStore
import com.spendly.tracker.data.repository.UnrecognizedSmsRepository
import com.spendly.tracker.domain.model.SmsSuggestion
import com.spendly.tracker.utils.UnrecognizedSmsPrefillParser
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class UnrecognizedSmsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val unrecognizedSmsRepository: UnrecognizedSmsRepository,
    private val taughtTemplatesStore: TaughtTemplatesStore,
    private val taughtMessageBooker: TaughtMessageBooker,
    private val autoAddStore: TaughtSenderAutoAddStore,
) : ViewModel() {

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _showReported = MutableStateFlow(true)
    val showReported: StateFlow<Boolean> = _showReported.asStateFlow()

    private val allMessages = unrecognizedSmsRepository.getAllVisible()

    val unrecognizedMessages: StateFlow<List<UnrecognizedSmsEntity>> =
        combine(allMessages, _showReported) { messages, showReported ->
            if (showReported) {
                messages
            } else {
                messages.filter { !it.reported }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    /**
     * What each message looks like it says (#994), by message id; only the ones
     * worth suggesting. A taught template is the user's own word and always wins
     * over the generic guess.
     */
    val suggestions: StateFlow<Map<Long, SmsSuggestion>> = combine(
        allMessages,
        taughtTemplatesStore.allFlow,
    ) { messages, _ ->
        messages.mapNotNull { sms ->
            val timestamp = sms.timestampMillis()
            taughtMessageBooker.read(sms.sender, sms.smsBody, timestamp)?.let { taught ->
                return@mapNotNull sms.id to SmsSuggestion(taught, confidence = null, taught = true)
            }
            GenericTransactionExtractor.extract(sms.sender, sms.smsBody, timestamp)
                ?.takeIf { it.confidence >= GenericTransactionExtractor.SUGGEST_AT }
                ?.let { sms.id to SmsSuggestion(it.transaction, it.confidence) }
        }.toMap()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val taughtTemplates: StateFlow<List<MessageTemplate>> = taughtTemplatesStore.allFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** A taught sender with its name and whether automatic adding is on. */
    data class TaughtSender(val key: String, val name: String, val autoAdd: Boolean)

    /** Taught senders, one row each, for the switch beside their templates. */
    val taughtSenders: StateFlow<List<TaughtSender>> =
        combine(taughtTemplatesStore.allFlow, autoAddStore.allFlow, ::sendersOf)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000),
                sendersOf(taughtTemplatesStore.all(), autoAddStore.all()),
            )

    /** Senders whose third confirmed message earned the one-time offer to add theirs automatically. */
    val autoAddOffers: StateFlow<List<TaughtSender>> =
        combine(taughtSenders, autoAddStore.allFlow) { senders, auto ->
            senders.filter { auto[it.key]?.offerPending == true }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun sendersOf(
        templates: List<MessageTemplate>,
        auto: Map<String, TaughtSenderAutoAddStore.State>,
    ) = templates.groupBy { it.senderKey }.map { (key, group) ->
        TaughtSender(key, group.first().bankName, auto[key]?.isOn == true)
    }

    fun setAutoAdd(sender: TaughtSender, on: Boolean) =
        if (on) autoAddStore.turnOn(sender.key) else autoAddStore.turnOff(sender.key)

    fun dismissAutoAddOffer(sender: TaughtSender) = autoAddStore.dismissOffer(sender.key)

    private val _teach = MutableStateFlow<TeachState?>(null)
    val teach: StateFlow<TeachState?> = _teach.asStateFlow()

    private val _notices = Channel<String>(Channel.BUFFERED)
    /** One-off results to show in a snackbar. */
    val notices = _notices.receiveAsFlow()

    fun toggleShowReported() {
        _showReported.value = !_showReported.value
    }

    // ---- Teach a message (#279) ----

    fun teachMessage(message: UnrecognizedSmsEntity) {
        _teach.value = TeachState.forMessage(
            sender = message.sender,
            body = message.smsBody,
            timestamp = message.timestampMillis(),
            smsId = message.id,
        )
    }

    fun dismissTeach() {
        _teach.value = null
    }

    fun onTeachTap(offset: Int) = _teach.update { it?.tap(offset) }

    fun onTeachField(field: TeachField) = _teach.update { it?.copy(active = field) }

    fun onTeachType(type: TransactionType) = _teach.update { it?.copy(type = type) }

    fun onTeachCurrency(currency: String) = _teach.update {
        it?.copy(currency = currency, amountFormat = null, cannotLearn = false)
    }

    fun onTeachFormat(format: AmountFormat) = _teach.update { it?.copy(amountFormat = format) }

    fun onTeachMerchantTyped(name: String) = _teach.update {
        it?.copy(merchant = null, merchantTyped = name, cannotLearn = false)
    }

    /**
     * Learns the shape and books this message through it, so the first booking
     * proves the template reads what's on screen. Teaching a message again
     * replaces the template that misread it.
     */
    fun saveTeach() {
        val state = _teach.value ?: return
        val selection = state.selection ?: return
        val currency = state.currency ?: return
        val type = state.type ?: return
        if (state.missing != null) return

        val bankName = BankParserFactory.getParsers(state.sender).firstOrNull()?.getBankName()
            ?: UnrecognizedSmsPrefillParser.inferBankFromSender(state.sender)
            ?: state.sender
        val template = MessageTemplates.build(
            id = UUID.randomUUID().toString(),
            senderKey = TaughtTemplatesStore.normalize(state.sender),
            body = state.body,
            selection = selection,
            type = type,
            currency = currency,
            bankName = bankName,
            amountFormat = state.amountFormat
                ?: MessageTemplates.inferFormat(state.amountText.orEmpty(), currency),
            fixedMerchant = state.merchantTyped.trim().takeIf { state.merchant == null && it.isNotEmpty() },
        )
        if (template == null) {
            _teach.update { it?.copy(cannotLearn = true) }
            return
        }

        val misread = taughtTemplatesStore.forSender(state.sender)
            .filter { MessageTemplates.match(it, state.body, state.sender, state.timestamp) != null }
            .map { it.id }
        taughtTemplatesStore.save(template, replacing = misread)
        val smsId = state.smsId
        _teach.value = null
        viewModelScope.launch {
            val outcome = taughtMessageBooker.bookMessage(state.sender, state.body, state.timestamp, smsId)
            _notices.send(outcome.notice())
        }
    }

    /** Add on a message a taught template read: the user's confirmation. */
    fun addTaught(message: UnrecognizedSmsEntity) {
        viewModelScope.launch {
            _notices.send(taughtMessageBooker.bookWaiting(message.id).notice())
        }
    }

    /** The last shape of a sender going also switches its automatic adding off; its count and answered offer stay. */
    fun deleteTemplate(template: MessageTemplate) {
        taughtTemplatesStore.delete(template.id)
        if (taughtTemplatesStore.all().none { it.senderKey == template.senderKey }) {
            autoAddStore.turnOff(template.senderKey)
        }
    }

    private fun TaughtMessageBooker.Outcome.notice(): String = when (this) {
        TaughtMessageBooker.Outcome.SAVED -> "Added from your learned format."
        TaughtMessageBooker.Outcome.SETTLED -> "That message was already handled."
        TaughtMessageBooker.Outcome.FAILED -> "Couldn't add that message. It's still in the list."
    }

    private fun UnrecognizedSmsEntity.timestampMillis(): Long =
        receivedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    // ---- Report / delete ----

    fun reportMessage(message: UnrecognizedSmsEntity) {
        viewModelScope.launch {
            try {
                // URL encode the parameters
                val encodedMessage = URLEncoder.encode(message.smsBody, "UTF-8")
                val encodedSender = URLEncoder.encode(message.sender, "UTF-8")

                // Encrypt device data for verification
                val encryptedDeviceData = com.spendly.tracker.utils.DeviceEncryption.encryptDeviceData(context)
                Log.d("UnrecognizedSmsViewModel", "Encrypted device data: ${encryptedDeviceData?.take(50)}... (length: ${encryptedDeviceData?.length})")

                val encodedDeviceData = if (encryptedDeviceData != null) {
                    URLEncoder.encode(encryptedDeviceData, "UTF-8")
                } else {
                    ""
                }
                Log.d("UnrecognizedSmsViewModel", "Encoded device data: ${encodedDeviceData.take(50)}... (length: ${encodedDeviceData.length})")

                // Create the report URL using hash fragment for privacy
                val url = "${Constants.Links.WEB_PARSER_URL}/#message=$encodedMessage&sender=$encodedSender&device=$encodedDeviceData&autoparse=true"
                Log.d("UnrecognizedSmsViewModel", "Full URL length: ${url.length}")

                // Open in browser
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)

                // Mark as reported
                unrecognizedSmsRepository.markAsReported(listOf(message.id))

                Log.d("UnrecognizedSmsViewModel", "Opened report for message from: ${message.sender}")
            } catch (e: Exception) {
                Log.e("UnrecognizedSmsViewModel", "Error opening report", e)
            }
        }
    }

    fun deleteMessage(message: UnrecognizedSmsEntity) {
        viewModelScope.launch {
            try {
                // Delete the specific message
                unrecognizedSmsRepository.deleteMessage(message.id)
                Log.d("UnrecognizedSmsViewModel", "Deleted message from: ${message.sender}")
            } catch (e: Exception) {
                Log.e("UnrecognizedSmsViewModel", "Error deleting message", e)
            }
        }
    }

    fun deleteAllMessages() {
        viewModelScope.launch {
            try {
                unrecognizedSmsRepository.deleteAll()
                Log.d("UnrecognizedSmsViewModel", "Deleted all unrecognized messages")
            } catch (e: Exception) {
                Log.e("UnrecognizedSmsViewModel", "Error deleting all messages", e)
            }
        }
    }
}
