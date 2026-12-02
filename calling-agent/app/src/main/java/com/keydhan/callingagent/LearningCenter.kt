package com.keydhan.callingagent

data class SalesKnowledge(val title: String, val content: String, val approved: Boolean)

class LearningCenter {
    private val entries = mutableListOf<SalesKnowledge>()
    fun addDraft(title: String, content: String) { entries += SalesKnowledge(title, content, false) }
    fun approve(title: String) {
        val index = entries.indexOfFirst { it.title == title }
        if (index >= 0) entries[index] = entries[index].copy(approved = true)
    }
    fun approvedContext(question: String): String {
        val terms = question.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        return entries.filter { it.approved }
            .sortedByDescending { entry -> terms.count { entry.title.lowercase().contains(it) || entry.content.lowercase().contains(it) } }
            .take(4).joinToString("\\n\\n") { "${it.title}: ${it.content}" }
    }
}
