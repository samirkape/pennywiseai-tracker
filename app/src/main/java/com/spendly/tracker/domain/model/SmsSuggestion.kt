package com.spendly.tracker.domain.model

import com.spendly.parser.core.ParsedTransaction

/**
 * A likely transaction read from an SMS that no bank parser claimed (#994).
 * Nothing here is saved until the user confirms it; a taught suggestion comes
 * from a message shape the user taught (#279) and has no confidence score.
 */
data class SmsSuggestion(
    val transaction: ParsedTransaction,
    val confidence: Int?,
    val taught: Boolean = false,
)
