package com.example.privacy

data class ScrubResult(
    val cleanedText: String,
    val removedTags: List<String>
)

object LocalPiiScrubber {

    private val emailRegex = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val phoneRegex = Regex("""(?:\+?\d{1,3}[\s.-]?)?(?:\(?\d{3}\)?[\s.-]?)\d{3}[\s.-]?\d{4}""")
    private val urlRegex = Regex("""https?://\S+|www\.\S+""", RegexOption.IGNORE_CASE)
    private val streetAddressRegex = Regex(
        """\b\d{1,5}\s+[A-Z][a-zA-Z0-9.\s]{1,30}\s+(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Court|Ct|Way|Place|Pl)\b\.?""",
        RegexOption.IGNORE_CASE
    )
    private val licensePlateRegex = Regex("""\b[A-Z]{2,3}[-\s]?\d{3,4}[A-Z]{0,2}\b|\b\d[A-Z]{3}\d{3}\b""")
    private val selfNameRegex = Regex(
        """\b(?:my name is|named|called|this is)\s+([A-Z][a-z]{2,20})\b"""
    )

    fun scrub(input: String): ScrubResult {
        if (input.isBlank()) return ScrubResult("", emptyList())
        var text = input
        val tags = mutableListOf<String>()

        if (emailRegex.containsMatchIn(text)) {
            text = emailRegex.replace(text, "[redacted email]")
            tags.add("email")
        }
        if (phoneRegex.containsMatchIn(text)) {
            text = phoneRegex.replace(text, "[redacted phone]")
            tags.add("phone number")
        }
        if (urlRegex.containsMatchIn(text)) {
            text = urlRegex.replace(text, "[redacted link]")
            tags.add("web link")
        }
        if (streetAddressRegex.containsMatchIn(text)) {
            text = streetAddressRegex.replace(text, "a nearby street")
            tags.add("street address")
        }
        if (licensePlateRegex.containsMatchIn(text)) {
            text = licensePlateRegex.replace(text, "[plate hidden]")
            tags.add("license plate")
        }
        if (selfNameRegex.containsMatchIn(text)) {
            text = selfNameRegex.replace(text) { match ->
                val prefix = match.value.substringBefore(match.groupValues[1])
                "${prefix}a young friend"
            }
            tags.add("proper name")
        }

        return ScrubResult(
            cleanedText = text.replace(Regex("""\s{2,}"""), " ").trim(),
            removedTags = tags.distinct()
        )
    }

    fun scrubGenericWho(who: String): ScrubResult {
        val base = scrub(who)
        val trimmed = base.cleanedText.trim()
        if (trimmed.isBlank()) return ScrubResult("a young child", base.removedTags)
        return base
    }
}
