package com.example.agreewise.ml

object KeywordDatabase {

    val keywordWeights = mapOf(
        // === HIGH RISK (CRITICAL: 25 - 40 Points) ===
        // These are significant legal red flags
        "acceleration of debt" to 40,
        "collateral forfeiture" to 40,
        "power of attorney" to 40,
        "irrevocable" to 35,
        "waives the right" to 35,
        "transfer of ownership" to 30,
        "class action waiver" to 30,
        "non-compete" to 30,
        "binding arbitration" to 25,
        "limitation of liability" to 25,

        // === MEDIUM RISK (SIGNIFICANT: 10 - 20 Points) ===
        // Items that require attention but are standard in many contracts
        "early termination fee" to 20,
        "automatic renewal" to 15,
        "non-refundable" to 15,
        "indemnity" to 15,
        "indemnify" to 15,
        "hold harmless" to 15,
        "recurring charge" to 15,
        "liability" to 10,
        "termination" to 10,
        "breach" to 10,
        "damages" to 10,
        "penalty" to 10,

        // === LOW RISK / INFORMATIONAL (0 - 5 Points) ===
        // Standard clauses that are usually not risky by themselves
        "subscription" to 5,
        "payment" to 5,
        "automatic" to 2,
        "fee" to 2,
        "subject to change" to 2,
        "warranty disclaimer" to 5,
        "data collection" to 2,
        "cookies" to 0,
        "privacy policy" to 0,
        "eula" to 0,
        "force majeure" to 0
    )

    fun getCategory(keyword: String): String {
        val k = keyword.lowercase()
        return when {
            k in listOf("acceleration of debt", "collateral forfeiture", "power of attorney") -> "Banking & Loans"
            k in listOf("non-compete", "indemnify", "hold harmless") -> "Professional & Employment"
            k in listOf("transfer of ownership", "data collection", "cookies", "eula", "privacy policy") -> "IT & Software"
            k in listOf("automatic renewal", "recurring charge", "subscription", "early termination fee") -> "Subscription Services"
            else -> "General Legal"
        }
    }
}