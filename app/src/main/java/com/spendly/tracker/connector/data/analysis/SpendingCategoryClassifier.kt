package com.spendly.tracker.connector.data.analysis

import com.spendly.tracker.connector.domain.Beneficiary
import com.spendly.tracker.connector.domain.ExpenseBehaviour
import com.spendly.tracker.connector.domain.Recurrence
import com.spendly.tracker.connector.domain.SpendingFlexibility
import com.spendly.tracker.connector.domain.SpendingNature

/**
 * Everything the brief knows about how a spend fits the user's life.
 *
 * The four dimensions are independent on purpose:
 * - [nature] is where the money belongs (essential, lifestyle, obligation).
 * - [flexibility] is how easily it could be reduced.
 * - [beneficiary] is who it was for.
 * - [recurrence] says whether it repeats, so an irregular essential bill does
 *   not have to be forced into the lifestyle bucket.
 */
data class SpendingClassification(
    val nature: SpendingNature,
    val flexibility: SpendingFlexibility,
    val beneficiary: Beneficiary,
    val recurrence: Recurrence,
    val behaviour: ExpenseBehaviour,
    val subcategory: String?
)

/**
 * Classifies a spend from its category and, when it adds signal, its merchant.
 *
 * The category carries the default answer. A merchant rule only overrides it
 * when the merchant makes the answer clearer. Marketplaces such as Amazon and
 * Flipkart deliberately resolve to `unknown` nature because the product, not
 * the platform, decides whether the purchase was essential or lifestyle.
 *
 * Nothing here reads a description, SMS body or account number. Only the
 * category and the privacy-safe merchant name are used.
 */
object SpendingCategoryClassifier {

    /** Classify a category and merchant, with the merchant winning when it is specific. */
    fun classify(
        category: String?,
        merchant: String? = null,
        occurrences: Int = 1
    ): SpendingClassification {
        val categoryKey = key(category)
        val merchantKey = key(merchant)
        val rule = MERCHANT_RULES.firstOrNull { it.matches(merchantKey) }
        return SpendingClassification(
            nature = rule?.nature ?: natureOfCategory(categoryKey),
            flexibility = rule?.flexibility ?: flexibilityOfCategory(categoryKey),
            beneficiary = rule?.beneficiary ?: beneficiaryOfCategory(categoryKey),
            recurrence = recurrenceOf(categoryKey, rule?.recurrence, occurrences),
            behaviour = behaviour(categoryKey, occurrences),
            subcategory = rule?.subcategory ?: SUBCATEGORY_BY_CATEGORY[categoryKey]
        )
    }

    /** How essential a category is, when no merchant is available. */
    fun natureOf(category: String?): SpendingNature = natureOfCategory(key(category))

    /** How easily a category could be reduced, when no merchant is available. */
    fun flexibilityOf(category: String?): SpendingFlexibility =
        flexibilityOfCategory(key(category))

    /**
     * How a category's amount usually behaves.
     *
     * @param occurrences how often the same merchant shows up in the period. A
     *   merchant that repeats is a standing amount even when its category is
     *   normally variable.
     */
    fun behaviour(category: String?, occurrences: Int = 1): ExpenseBehaviour {
        val key = key(category)
        if (occurrences >= RECURRING_OCCURRENCES) return ExpenseBehaviour.FIXED
        return when {
            key.isEmpty() -> ExpenseBehaviour.UNKNOWN
            key in FIXED -> ExpenseBehaviour.FIXED
            key in VARIABLE -> ExpenseBehaviour.VARIABLE
            key in OCCASIONAL -> ExpenseBehaviour.OCCASIONAL
            else -> ExpenseBehaviour.UNKNOWN
        }
    }

    // ---- Category defaults --------------------------------------------------

    private fun natureOfCategory(category: String): SpendingNature = when {
        category.isEmpty() -> SpendingNature.UNKNOWN
        category in INVESTMENT -> SpendingNature.INVESTMENT
        category in OBLIGATION -> SpendingNature.OBLIGATION
        category in ESSENTIAL -> SpendingNature.ESSENTIAL
        category in LIFESTYLE -> SpendingNature.LIFESTYLE
        else -> SpendingNature.UNKNOWN
    }

    private fun flexibilityOfCategory(category: String): SpendingFlexibility = when {
        category.isEmpty() -> SpendingFlexibility.UNKNOWN
        category in NON_DISCRETIONARY -> SpendingFlexibility.NON_DISCRETIONARY
        category in SEMI_DISCRETIONARY -> SpendingFlexibility.SEMI_DISCRETIONARY
        category in DISCRETIONARY -> SpendingFlexibility.DISCRETIONARY
        else -> SpendingFlexibility.UNKNOWN
    }

    private fun beneficiaryOfCategory(category: String): Beneficiary = when {
        category in CHILD_CATEGORIES -> Beneficiary.CHILD
        category in PARENTS_CATEGORIES -> Beneficiary.PARENTS
        category in HOUSEHOLD_CATEGORIES -> Beneficiary.HOUSEHOLD
        category in SOCIAL_CATEGORIES -> Beneficiary.SOCIAL
        category in SELF_CATEGORIES -> Beneficiary.SELF
        else -> Beneficiary.UNKNOWN
    }

    private fun recurrenceOf(
        category: String,
        merchantRecurrence: Recurrence?,
        occurrences: Int
    ): Recurrence = when {
        merchantRecurrence != null -> merchantRecurrence
        occurrences >= RECURRING_OCCURRENCES -> Recurrence.RECURRING
        category in ONE_OFF -> Recurrence.ONE_OFF
        category in RECURRING -> Recurrence.RECURRING
        else -> Recurrence.UNKNOWN
    }

    // ---- Merchant rules -----------------------------------------------------

    private data class MerchantRule(
        val name: String,
        val markers: List<String>,
        val nature: SpendingNature? = null,
        val flexibility: SpendingFlexibility? = null,
        val beneficiary: Beneficiary? = null,
        val recurrence: Recurrence? = null,
        val subcategory: String? = null
    ) {
        fun matches(merchant: String): Boolean =
            merchant.isNotEmpty() && markers.any { marker -> containsMarker(merchant, marker) }

        /** Short markers use word boundaries so `rent` does not match `current`. */
        private fun containsMarker(text: String, marker: String): Boolean =
            if (marker.length <= 5) {
                Regex("\\b${Regex.escape(marker)}\\b").containsMatchIn(text)
            } else {
                text.contains(marker)
            }
    }

    /**
     * Most specific rules first. A rule only supplies the dimensions it knows;
     * the rest fall back to the category.
     */
    private val MERCHANT_RULES = listOf(
        MerchantRule(
            name = "baby",
            markers = listOf("firstcry", "first cry", "mothercare", "babyhug", "mumzworld", "toys r us", "hamleys"),
            nature = SpendingNature.UNKNOWN,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            beneficiary = Beneficiary.CHILD,
            subcategory = "baby_products"
        ),
        MerchantRule(
            name = "pharmacy",
            markers = listOf(
                "netmeds", "pharmeasy", "1mg", "apollo pharmacy", "medplus",
                "wellness forever", "chemist", "pharmacy", "medical store", "drug store"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            subcategory = "pharmacy"
        ),
        MerchantRule(
            name = "hospital",
            markers = listOf(
                "hospital", "clinic", "diagnostic", "pathology", "dental", "optical",
                "physiotherapy", "nursing home", "medical centre", "medical center"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "healthcare"
        ),
        MerchantRule(
            name = "groceries",
            markers = listOf(
                "bigbasket", "big basket", "dmart", "d mart", "zepto", "blinkit",
                "jiomart", "jio mart", "instamart", "reliance fresh", "more supermarket",
                "spencers", "nature's basket", "grocery", "grocer", "supermarket",
                "kirana", "vegetable", "milk"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            beneficiary = Beneficiary.HOUSEHOLD,
            subcategory = "groceries"
        ),
        MerchantRule(
            name = "food_delivery",
            markers = listOf(
                "swiggy", "zomato", "eatsure", "dominos", "domino's", "pizza hut",
                "kfc", "mcdonald", "burger king", "subway", "dunzo"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            subcategory = "food_delivery"
        ),
        MerchantRule(
            name = "dining",
            markers = listOf(
                "restaurant", "cafe", "coffee", "starbucks", "blue tokai", "third wave",
                "pub", "bakery", "bistro", "diner", "food court", "haldiram", "barbeque"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            subcategory = "dining"
        ),
        MerchantRule(
            name = "streaming",
            markers = listOf(
                "netflix", "prime video", "amazon prime", "hotstar", "disney", "spotify",
                "youtube premium", "sonyliv", "zee5", "apple music", "jiocinema",
                "audible", "kindle unlimited"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            recurrence = Recurrence.RECURRING,
            subcategory = "streaming"
        ),
        MerchantRule(
            name = "entertainment",
            markers = listOf(
                "bookmyshow", "book my show", "pvr", "inox", "cinema", "multiplex",
                "gaming", "playstation", "nintendo", "steam games"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            subcategory = "entertainment"
        ),
        MerchantRule(
            name = "travel",
            markers = listOf(
                "makemytrip", "make my trip", "goibibo", "cleartrip", "ixigo", "irctc",
                "indigo", "air india", "spicejet", "vistara", "akasa", "emirates",
                "hotel", "resort", "oyo", "booking.com", "airbnb", "railway", "flight",
                "travel"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "travel"
        ),
        MerchantRule(
            name = "fuel",
            markers = listOf(
                "indian oil", "iocl", "hp petrol", "hpcl", "bpcl", "bharat petroleum",
                "shell", "nayara", "petrol", "diesel", "fuel", "cng"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            subcategory = "fuel"
        ),
        MerchantRule(
            name = "ride_hailing",
            markers = listOf("uber", "ola cabs", "olacabs", "rapido", "blusmart", "meru"),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            subcategory = "ride_hailing"
        ),
        MerchantRule(
            name = "utilities",
            markers = listOf(
                "electricity", "power bill", "tata power", "adani power", "water bill",
                "gas bill", "broadband", "internet", "fibernet", "airtel", "jio",
                "vodafone", "bsnl", "act fiber", "bescom", "mseb", "recharge",
                "mobile bill", "postpaid", "prepaid"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiary = Beneficiary.HOUSEHOLD,
            recurrence = Recurrence.RECURRING,
            subcategory = "utilities"
        ),
        MerchantRule(
            name = "rent",
            markers = listOf("rent", "landlord", "housing society", "maintenance charges"),
            nature = SpendingNature.OBLIGATION,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiary = Beneficiary.HOUSEHOLD,
            recurrence = Recurrence.RECURRING,
            subcategory = "rent"
        ),
        MerchantRule(
            name = "loan",
            markers = listOf(
                "emi", "loan", "repayment", "instalment", "installment",
                "bajaj finance", "hdfc loan"
            ),
            nature = SpendingNature.OBLIGATION,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            recurrence = Recurrence.RECURRING,
            subcategory = "loan_payment"
        ),
        MerchantRule(
            name = "insurance",
            markers = listOf(
                "insurance", "policy premium", "insurance premium", "lic premium"
            ),
            nature = SpendingNature.OBLIGATION,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            recurrence = Recurrence.RECURRING,
            subcategory = "insurance"
        ),
        MerchantRule(
            name = "school",
            markers = listOf(
                "school", "kindergarten", "preschool", "daycare", "day care", "tuition",
                "creche", "nursery", "child care", "childcare"
            ),
            nature = SpendingNature.OBLIGATION,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiary = Beneficiary.CHILD,
            recurrence = Recurrence.RECURRING,
            subcategory = "school_fees"
        ),
        MerchantRule(
            name = "investment",
            markers = listOf(
                "mutual fund", "sip", "zerodha", "groww", "upstox", "kuvera", "coin",
                "indmoney", "nps", "ppf", "fixed deposit", "recurring deposit", "gold bond"
            ),
            nature = SpendingNature.INVESTMENT,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiary = Beneficiary.SELF,
            recurrence = Recurrence.RECURRING,
            subcategory = "investments"
        ),
        MerchantRule(
            name = "marketplace",
            markers = listOf(
                "amazon", "flipkart", "meesho", "snapdeal", "tatacliq", "tata cliq", "ajio"
            ),
            // The product decides essential vs lifestyle, so the platform must
            // not guess. Unknown is the honest answer.
            nature = SpendingNature.UNKNOWN,
            flexibility = SpendingFlexibility.UNKNOWN,
            beneficiary = Beneficiary.UNKNOWN,
            subcategory = "marketplace"
        ),
        MerchantRule(
            name = "fashion",
            markers = listOf(
                "myntra", "nykaa", "zara", "h&m", "uniqlo", "levis", "adidas", "nike",
                "puma", "decathlon", "shoppers stop", "pantaloons", "westside",
                "max fashion", "forever 21", "sephora", "bath & body"
            ),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            beneficiary = Beneficiary.SELF,
            subcategory = "fashion"
        ),
        MerchantRule(
            name = "electronics",
            markers = listOf(
                "croma", "reliance digital", "vijay sales", "apple store", "samsung",
                "oneplus", "mi store", "boat", "noise"
            ),
            nature = SpendingNature.UNKNOWN,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "electronics"
        ),
        MerchantRule(
            name = "gifts",
            markers = listOf("gift", "flower", "archies", "ferns", "hallmark"),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            beneficiary = Beneficiary.SOCIAL,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "gifts"
        ),
        MerchantRule(
            name = "repairs",
            markers = listOf(
                "repair", "service center", "service centre", "mechanic", "plumber",
                "electrician", "carpenter", "urban company", "urbanclap"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            beneficiary = Beneficiary.HOUSEHOLD,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "repairs"
        ),
        MerchantRule(
            name = "household_services",
            markers = listOf(
                "maid", "cook", "housekeeping", "cleaning", "laundry", "dhobi",
                "security guard", "society maintenance"
            ),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            beneficiary = Beneficiary.HOUSEHOLD,
            recurrence = Recurrence.RECURRING,
            subcategory = "household_services"
        ),
        MerchantRule(
            name = "family_support",
            markers = listOf("family support", "parents", "remittance"),
            nature = SpendingNature.OBLIGATION,
            flexibility = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiary = Beneficiary.PARENTS,
            recurrence = Recurrence.RECURRING,
            subcategory = "family_support"
        ),
        MerchantRule(
            name = "fitness",
            markers = listOf("gym", "cultfit", "cult.fit", "fitness", "yoga", "healthifyme"),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            beneficiary = Beneficiary.SELF,
            subcategory = "fitness"
        ),
        MerchantRule(
            name = "personal_care",
            markers = listOf("salon", "spa", "barber", "haircut", "beauty", "parlour", "parlor"),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            beneficiary = Beneficiary.SELF,
            subcategory = "personal_care"
        ),
        MerchantRule(
            name = "education",
            markers = listOf("udemy", "coursera", "unacademy", "byju", "vedantu"),
            nature = SpendingNature.ESSENTIAL,
            flexibility = SpendingFlexibility.SEMI_DISCRETIONARY,
            beneficiary = Beneficiary.SELF,
            subcategory = "education"
        ),
        MerchantRule(
            name = "donations",
            markers = listOf("donation", "charity", "ngo", "temple", "church", "mosque"),
            nature = SpendingNature.LIFESTYLE,
            flexibility = SpendingFlexibility.DISCRETIONARY,
            beneficiary = Beneficiary.SOCIAL,
            recurrence = Recurrence.ONE_OFF,
            subcategory = "donations"
        )
    )

    // ---- Category sets ------------------------------------------------------

    private val ESSENTIAL = setOf(
        "groceries", "bills & utilities", "bills and utilities", "utilities", "healthcare",
        "health", "medical", "transportation", "transport", "commute", "mobile", "phone",
        "personal care", "education", "fuel", "petrol", "gas", "childcare", "child care",
        "groceries & essentials", "household", "pharmacy"
    )

    private val LIFESTYLE = setOf(
        "food & dining", "food and dining", "shopping", "entertainment", "travel",
        "fitness", "gifts", "hobbies", "events", "nightlife", "vacation", "holiday",
        "subscriptions", "subscription", "personal shopping", "leisure", "social"
    )

    private val OBLIGATION = setOf(
        "credit card payment", "credit card bill payment", "loan repayment", "emi",
        "rent", "insurance", "tax", "taxes", "bank charges", "maintenance",
        "school fees", "childcare", "child care", "family support"
    )

    private val INVESTMENT = setOf(
        "investments", "investment", "mutual funds", "mutual fund", "sip", "stocks",
        "equity", "fd", "recurring deposit", "ppf", "provident fund", "epf", "nps",
        "gold bond", "savings"
    )

    private val NON_DISCRETIONARY = setOf(
        "bills & utilities", "bills and utilities", "utilities", "mobile", "phone",
        "healthcare", "health", "medical", "insurance", "credit card payment",
        "credit card bill payment", "rent", "loan repayment", "emi", "tax", "taxes",
        "bank charges", "school fees", "childcare", "child care", "family support",
        "pharmacy"
    )

    private val SEMI_DISCRETIONARY = setOf(
        "groceries", "groceries & essentials", "household", "transportation",
        "transport", "commute", "fuel", "petrol", "gas", "personal care", "education",
        "baby", "baby products"
    )

    private val DISCRETIONARY = setOf(
        "food & dining", "food and dining", "shopping", "entertainment", "travel",
        "fitness", "gifts", "hobbies", "events", "nightlife", "vacation", "holiday",
        "subscriptions", "subscription", "leisure", "social"
    )

    private val CHILD_CATEGORIES = setOf("childcare", "child care", "school fees", "baby", "baby products")

    private val HOUSEHOLD_CATEGORIES = setOf(
        "groceries", "groceries & essentials", "household", "bills & utilities",
        "bills and utilities", "utilities", "rent", "maintenance"
    )

    private val PARENTS_CATEGORIES = setOf("family support")

    private val SOCIAL_CATEGORIES = setOf("gifts", "donations", "charity", "events", "social")

    private val SELF_CATEGORIES = setOf(
        "personal care", "fitness", "education", "investments", "investment"
    )

    private val RECURRING = setOf(
        "bills & utilities", "bills and utilities", "utilities", "mobile", "phone",
        "insurance", "credit card payment", "credit card bill payment", "rent",
        "loan repayment", "emi", "subscription", "subscriptions", "maintenance",
        "school fees", "childcare", "child care", "family support"
    )

    private val ONE_OFF = setOf(
        "healthcare", "health", "medical", "others", "other", "miscellaneous", "repair",
        "repairs", "gifts", "travel", "electronics", "major purchases"
    )

    /** Categories that keep the household running. */
    private val FIXED = setOf(
        "bills & utilities", "bills and utilities", "utilities", "mobile", "phone",
        "insurance", "credit card payment", "credit card bill payment", "rent",
        "loan repayment", "emi", "subscription", "maintenance"
    )

    /** Categories whose default amount moves with usage. */
    private val VARIABLE = setOf(
        "groceries", "food & dining", "food and dining", "shopping", "transportation",
        "transport", "commute", "personal care", "fitness", "travel", "entertainment",
        "education", "fuel", "petrol", "gas", "childcare", "child care"
    )

    /** Categories that only show up now and then. */
    private val OCCASIONAL = setOf(
        "healthcare", "health", "medical", "others", "other", "miscellaneous", "repair",
        "repairs", "maintenance", "gifts"
    )

    private val SUBCATEGORY_BY_CATEGORY = mapOf(
        "groceries" to "groceries",
        "groceries & essentials" to "groceries",
        "food & dining" to "dining",
        "food and dining" to "dining",
        "shopping" to "shopping",
        "healthcare" to "healthcare",
        "health" to "healthcare",
        "medical" to "healthcare",
        "transportation" to "transportation",
        "transport" to "transportation",
        "commute" to "transportation",
        "travel" to "travel",
        "entertainment" to "entertainment",
        "bills & utilities" to "utilities",
        "bills and utilities" to "utilities",
        "utilities" to "utilities",
        "fuel" to "fuel",
        "petrol" to "fuel",
        "gas" to "fuel",
        "rent" to "rent",
        "insurance" to "insurance",
        "loan repayment" to "loan_payment",
        "emi" to "loan_payment",
        "investments" to "investments",
        "investment" to "investments",
        "education" to "education",
        "personal care" to "personal_care",
        "childcare" to "childcare",
        "child care" to "childcare",
        "school fees" to "school_fees",
        "gifts" to "gifts",
        "subscriptions" to "subscriptions",
        "subscription" to "subscriptions",
        "bank charges" to "bank_charges",
        "social" to "social"
    )

    private fun key(value: String?): String =
        value?.trim()?.lowercase()?.replace(Regex("\\s+"), " ") ?: ""

    private const val RECURRING_OCCURRENCES = 3
}
