package com.example.privacy

data class SafetyCheckResult(
    val isSafe: Boolean,
    val reason: String? = null
)

object KidSafetyFilter {

    private val blockedTerms = listOf(
        "blood", "bleeding", "murder", "kill", "killed", "killing", "weapon",
        "gun", "knife", "sword", "suicide", "drugs", "alcohol", "beer", "wine",
        "nightmare", "demon", "hell", "corpse", "dead body", "torture", "abuse",
        "horror", "terror", "violent", "violence"
    )

    private val piiLeakPatterns = listOf(
        Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""),
        Regex("""\b(?:\+?\d{1,3}[\s.-]?)?\(?\d{3}\)?[\s.-]?\d{3}[\s.-]?\d{4}\b""")
    )

    fun verify(title: String, body: String, summary: String): SafetyCheckResult {
        val combined = "$title\n$summary\n$body".lowercase()
        for (term in blockedTerms) {
            val regex = Regex("""\b${Regex.escape(term)}\b""")
            if (regex.containsMatchIn(combined)) {
                return SafetyCheckResult(
                    isSafe = false,
                    reason = "Story included content unsuitable for young children ($term)."
                )
            }
        }
        for (pattern in piiLeakPatterns) {
            if (pattern.containsMatchIn(combined)) {
                return SafetyCheckResult(
                    isSafe = false,
                    reason = "Story appeared to contain personal contact info."
                )
            }
        }
        if (body.trim().length < 40) {
            return SafetyCheckResult(
                isSafe = false,
                reason = "Generated story text was too short to narrate."
            )
        }
        return SafetyCheckResult(isSafe = true)
    }
}
