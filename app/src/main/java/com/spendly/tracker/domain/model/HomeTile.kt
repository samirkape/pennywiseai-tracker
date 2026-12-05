package com.spendly.tracker.domain.model

enum class HomeTile(val preferenceKey: String) {
    SPENDING_SUMMARY("spending_summary"),
    THIS_WEEK("this_week"),
    LAST_SEVEN_DAYS("last_seven_days"),
    SMART_INSIGHTS("smart_insights"),
    SUBSCRIPTIONS("subscriptions"),
    GOALS("goals"),
    PREPAID_EXPENSES("prepaid_expenses"),
    LOANS("loans"),
    TRANSACTION_GROUPS("transaction_groups"),
    PLANNED_PURCHASES("planned_purchases"),
}
