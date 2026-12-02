package com.keydhan.callingagent

import android.speech.tts.TextToSpeech
import java.util.Locale

class CallAssistant(private val tts: TextToSpeech? = null) {
    fun buildOpening(customerName: String, product: String, language: String = "hi"): String {
        val name = customerName.ifBlank { if (language == "en") "Sir/Madam" else "जी" }
        return if (language == "en") {
            "Hello $name, I am calling from KeyDhan regarding your $product enquiry. Is this a convenient time to speak?"
        } else {
            "नमस्ते $name जी, मैं KeyDhan से $product के संबंध में बात कर रहा हूँ। क्या अभी बात करना सुविधाजनक है?"
        }
    }

    fun speak(text: String, language: String = "hi") {
        val locale = if (language == "en") Locale.US else Locale("hi", "IN")
        tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "keydhan-call-script")
    }

    fun objectionReply(objection: String, language: String = "hi"): String {
        val english = language == "en"
        val key = objection.lowercase()
        return when {
            listOf("interest", "rate", "ब्याज", "रेट").any { key.contains(it) } ->
                if (english) "I understand your concern. The applicable rate depends on your profile, eligibility and lender policy. I can help you check the available offer." else "जी, आपकी चिंता समझ सकता हूँ। ब्याज दर आपकी प्रोफाइल, पात्रता और बैंक की पॉलिसी पर निर्भर करती है। मैं उपलब्ध ऑफर चेक करने में मदद कर सकता हूँ।"
            listOf("later", "busy", "बाद", "व्यस्त").any { key.contains(it) } ->
                if (english) "Certainly. What time would be convenient for a callback?" else "बिल्कुल जी। आपको किस समय दोबारा कॉल करना सुविधाजनक रहेगा?"
            listOf("not interested", "नहीं चाहिए", "जरूरत नहीं").any { key.contains(it) } ->
                if (english) "No problem. I will note your preference. Thank you for your time." else "कोई बात नहीं जी। मैं आपकी इच्छा नोट कर लेता हूँ। अपना समय देने के लिए धन्यवाद।"
            else -> if (english) "I understand. Let me clarify the details and answer your question." else "जी, मैं समझ गया। मैं आपको जानकारी स्पष्ट करके आपके सवाल का जवाब देता हूँ।"
        }
    }
}
