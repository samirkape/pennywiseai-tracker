package com.spendly.tracker.domain.model

/**
 * The classification vocabulary shared by the database, the transaction editor
 * and the AI brief.
 *
 * The dimensions are independent. A hospital bill can be [SpendingNature.ESSENTIAL]
 * and [Recurrence.ONE_OFF] at the same time; a marketplace order can be
 * [SpendingNature.UNKNOWN] until the user says what was bought.
 */

/** Where a spend belongs, independent of its category. */
enum class SpendingNature(val label: String) {
    /** Needed to keep the household running: groceries, medicine, utilities. */
    ESSENTIAL("essential"),

    /** Improves comfort or enjoyment but can be reduced or postponed. */
    LIFESTYLE("lifestyle"),

    /** A commitment the user has already made: rent, EMI, insurance, school fees. */
    OBLIGATION("obligation"),

    /** Money allocated to an investment vehicle rather than consumed. */
    INVESTMENT("investment"),

    /** The data does not say. For example, a marketplace order without item details. */
    UNKNOWN("unknown")
}

/** How much control the user has over the spend. */
enum class SpendingFlexibility(val label: String) {
    /** Difficult to avoid: essential medicine, rent, a loan EMI. */
    NON_DISCRETIONARY("non_discretionary"),

    /** Can be optimised: groceries, fuel, utilities. */
    SEMI_DISCRETIONARY("semi_discretionary"),

    /** Can be reduced or skipped: dining out, entertainment, non-essential shopping. */
    DISCRETIONARY("discretionary"),

    /** The data does not say. */
    UNKNOWN("unknown")
}

/**
 * Who the spend was for.
 *
 * The app only assigns a beneficiary when the category, merchant or the user
 * says so. Personal names never enter this field; a tag such as a family
 * nickname stays a tag, not an inferred relationship.
 */
enum class Beneficiary(val label: String) {
    SELF("self"),
    SPOUSE("spouse"),
    CHILD("child"),
    PARENTS("parents"),

    /** Shared household costs: rent, groceries, utilities. */
    HOUSEHOLD("household"),

    /** Gifts, celebrations and spending on friends. */
    SOCIAL("social"),

    /** The data does not say. */
    UNKNOWN("unknown")
}

/**
 * Whether the spend repeats.
 *
 * This is where irregular spending lives, so it does not have to be forced into
 * [SpendingNature]. A hospital bill is `essential` and `one_off`; a holiday is
 * `lifestyle` and `one_off`.
 */
enum class Recurrence(val label: String) {
    /** The same kind of spend shows up every period. */
    RECURRING("recurring"),

    /** An infrequent or one-time spend. */
    ONE_OFF("one_off"),

    /** Not enough context to say. */
    UNKNOWN("unknown")
}
