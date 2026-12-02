package com.keydhan.callingagent

data class RemarksAssessment(
    val category: String,
    val confidence: String,
    val needsReview: Boolean
)

/**
 * Offline keyword-based triage only. This is not an LLM prediction.
 * Ambiguous or empty notes are always sent for manual review.
 */
object RemarksClassifier {
    fun classify(text: String): RemarksAssessment {
        val value = text.trim().lowercase()
        if (value.isBlank() || value == "dialer opened") {
            return RemarksAssessment("Needs manual review", "Low", true)
        }
        val rules = listOf(
            listOf("callback", "call back", "tomorrow", "later call", "revert") to "Callback",
            listOf("not picked", "no answer", "did not answer", "ringing", "unanswered") to "No Answer",
            listOf("busy", "engaged") to "Busy",
            listOf("switched off", "not reachable", "unreachable", "out of coverage") to "Unreachable",
            listOf("not interested", "not required", "declined", "refused") to "Not Interested",
            listOf("interested", "documents", "send details", "share details", "eligible") to "Connected / Interested",
            listOf("converted", "disbursed", "sanctioned", "loan taken") to "Converted"
        )
        val matches = rules.filter { (words, _) -> words.any { value.contains(it) } }
        if (matches.size == 1) return RemarksAssessment(matches.first().second, "Medium", false)
        if (matches.size > 1) return RemarksAssessment("Conflicting remarks", "Low", true)
        return RemarksAssessment("Needs manual review", "Low", true)
    }
}
