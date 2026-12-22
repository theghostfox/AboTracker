package de.local.abotracker.model

import java.time.LocalDate

data class SubTemplate(
    val name: String,
    val price: Double,
    val cycle: BillingCycle,
    val noticeDays: Int,
    val categoryId: String,
    val cancelUrl: String = ""
)

object SubTemplates {
    val PRESETS = listOf(
        SubTemplate("Spotify", 10.99, BillingCycle.MONTHLY, 1, "streaming", "https://www.spotify.com/account"),
        SubTemplate("Netflix", 13.99, BillingCycle.MONTHLY, 1, "streaming", "https://www.netflix.com/cancelplan"),
        SubTemplate("Amazon Prime", 89.90, BillingCycle.YEARLY, 1, "streaming", "https://www.amazon.de/mc"),
        SubTemplate("YouTube Premium", 12.99, BillingCycle.MONTHLY, 1, "streaming", "https://www.youtube.com/paid_memberships"),
        SubTemplate("ChatGPT Plus", 20.00, BillingCycle.MONTHLY, 1, "software", "https://chatgpt.com"),
        SubTemplate("Claude Pro", 20.00, BillingCycle.MONTHLY, 1, "software", "https://claude.ai/settings/billing"),
        SubTemplate("Gemini Advanced", 21.99, BillingCycle.MONTHLY, 1, "software", "https://one.google.com"),
        SubTemplate("X Premium", 9.52, BillingCycle.MONTHLY, 1, "software", "https://x.com/settings"),
        SubTemplate("Fitnessstudio", 34.90, BillingCycle.MONTHLY, 30, "fitness"),
        SubTemplate("Mobilfunkvertrag", 19.99, BillingCycle.MONTHLY, 30, "telecom"),
        SubTemplate("Prepaid-Tarif", 9.99, BillingCycle.FOUR_WEEKLY, 1, "telecom"),
        SubTemplate("Internet / DSL", 39.99, BillingCycle.MONTHLY, 30, "telecom"),
        SubTemplate("PlayStation Plus", 71.99, BillingCycle.YEARLY, 1, "gaming"),
        SubTemplate("Haftpflichtversicherung", 54.00, BillingCycle.YEARLY, 90, "finance")
    )

    fun createDemoSubscriptions(): List<Subscription> {
        val today = LocalDate.now()
        return listOf(
            Subscription(
                name = "Spotify Duo",
                price = 14.99,
                cycle = BillingCycle.MONTHLY,
                renewalDate = today.plusDays(12),
                noticePeriodDays = 1,
                reminderDaysBefore = 3,
                categoryId = "streaming",
                paymentMethod = "PayPal",
                cancelUrl = "https://www.spotify.com/account",
                sharedCount = 2,
                tags = listOf("Musik", "Geteilt"),
                notes = "Duo-Tarif 50/50 geteilt",
                status = SubStatus.ACTIVE,
                contractStartDate = today.minusMonths(14)
            ),
            Subscription(
                name = "Fitnessstudio",
                price = 34.90,
                cycle = BillingCycle.MONTHLY,
                renewalDate = today.plusDays(38),
                noticePeriodDays = 30,
                reminderDaysBefore = 10,
                categoryId = "fitness",
                paymentMethod = "SEPA-Lastschrift",
                notes = "Mitgliedsnummer: 48291",
                status = SubStatus.ACTIVE,
                contractStartDate = today.minusMonths(10),
                priceHistory = listOf(PriceHistoryEntry(today.minusMonths(3), 29.90, 34.90))
            ),
            Subscription(
                name = "Amazon Prime",
                price = 89.90,
                cycle = BillingCycle.YEARLY,
                renewalDate = today.plusMonths(4),
                noticePeriodDays = 1,
                reminderDaysBefore = 14,
                categoryId = "streaming",
                paymentMethod = "SEPA-Lastschrift",
                cancelUrl = "https://www.amazon.de/mc",
                status = SubStatus.ACTIVE,
                contractStartDate = today.minusYears(2).plusMonths(4)
            ),
            Subscription(
                name = "Audible Aktions-Abo",
                price = 9.95,
                cycle = BillingCycle.MONTHLY,
                renewalDate = today.plusMonths(2),
                trialStartDate = today.minusMonths(1),
                trialEndDate = today.plusMonths(2),
                trialPrice = 2.95,
                trialBillingMode = TrialBillingMode.PER_MONTH,
                noticePeriodDays = 1,
                reminderDaysBefore = 5,
                categoryId = "news",
                paymentMethod = "SEPA-Lastschrift",
                notes = "3 Monate vergünstigt für je 2,95 €, danach 9,95 €",
                status = SubStatus.TRIAL,
                contractStartDate = today.minusMonths(1)
            ),
            Subscription(
                name = "Cloud-Backup Pro",
                price = 9.99,
                cycle = BillingCycle.MONTHLY,
                renewalDate = today.plusDays(5),
                trialStartDate = today.minusDays(9),
                trialEndDate = today.plusDays(5),
                trialPrice = 0.0,
                trialBillingMode = TrialBillingMode.ONCE,
                noticePeriodDays = 1,
                reminderDaysBefore = 3,
                categoryId = "software",
                paymentMethod = "Kreditkarte",
                notes = "14-Tage-Testphase – rechtzeitig prüfen!",
                status = SubStatus.TRIAL,
                contractStartDate = today.minusDays(9)
            ),
            Subscription(
                name = "Streaming-Dienst Alt",
                price = 12.99,
                cycle = BillingCycle.MONTHLY,
                renewalDate = today.minusMonths(2),
                noticePeriodDays = 1,
                categoryId = "streaming",
                paymentMethod = "PayPal",
                notes = "Bereits gekündigt, spart 155 €/Jahr",
                status = SubStatus.CANCELLED,
                contractStartDate = today.minusMonths(9),
                cancelledDate = today.minusMonths(2)
            )
        )
    }
}
