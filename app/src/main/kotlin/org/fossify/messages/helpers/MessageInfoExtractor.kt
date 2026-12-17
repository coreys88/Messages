package org.fossify.messages.helpers

import android.util.Patterns

/**
 * Finds useful bits in a message: one-time verification codes, links, email addresses, phone numbers,
 * street addresses and other strings of numbers.
 */
object MessageInfoExtractor {

    // ---- Verification codes ----

    private val CODE_KEYWORDS = Regex(
        "(?i)\\b(code|otp|passcode|password|pin|verif\\w*|one[- ]?time|log ?in|sign[- ]?in|2fa|" +
            "two[- ]factor|authenticat\\w*|security|confirm\\w*|token|kod|código|codice|密码|验证码)"
    )

    // G-123456, 123456, 123-456, 123 456
    private val CODE_CANDIDATE = Regex("(?<![\\d.,/:])(?:[A-Z]{1,3}-)?(\\d{3,4}[- ]\\d{3,4}|\\d{4,8})(?![\\d.,/:]\\d)")

    /** Returns the verification code in [body], or null if it doesn't look like a code message. */
    fun findVerificationCode(body: String): String? {
        val keyword = CODE_KEYWORDS.find(body) ?: return null
        val candidates = CODE_CANDIDATE.findAll(body)
            .map { match -> match to match.groupValues[1].filter { it.isDigit() } }
            .filter { (_, digits) -> digits.length in 4..8 }
            .filterNot { (match, digits) -> looksLikeYear(digits) || isInsidePhoneNumber(body, match.range) }
            .toList()
        if (candidates.isEmpty()) return null

        // prefer the candidate closest to the keyword, and longer codes over 4-digit ones
        return candidates.minByOrNull { (match, digits) ->
            val distance = kotlin.math.abs(match.range.first - keyword.range.first)
            distance + if (digits.length == 4) 40 else 0
        }?.second
    }

    private fun looksLikeYear(digits: String) = digits.length == 4 && digits.all { it.isDigit() } && digits.toInt() in 1950..2099

    private fun isInsidePhoneNumber(body: String, range: IntRange): Boolean {
        return findPhoneNumbers(body).any { (_, r) -> r.first <= range.first && r.last >= range.last && (r.last - r.first) > (range.last - range.first) }
    }

    // ---- Info for the saved-info log ----

    enum class Kind { LINK, EMAIL, PHONE, ADDRESS, NUMBER }

    data class Item(val kind: Kind, val value: String)

    private const val STREET_TYPES =
        "Street|St|Avenue|Ave|Av|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Way|Court|Ct|Place|Pl|" +
            "Terrace|Ter|Circle|Cir|Highway|Hwy|Parkway|Pkwy|Square|Sq|Trail|Trl|Loop|Crescent|Cres|" +
            "Close|Route|Rte|Pike|Alley|Aly|Row|Grove|Gardens|Gdns|Mews|Walk|Plaza|Plz"

    private const val CITY = "[A-Z][A-Za-z.'-]*(?:\\s+[A-Z][A-Za-z.'-]*){0,3}"

    private val ADDRESS = Regex(
        "\\b\\d{1,6}[A-Za-z]?\\s+(?:[NSEW]\\.?\\s+)?(?:[A-Za-z0-9'.-]+\\s+){0,4}?(?i:$STREET_TYPES)\\.?" +
            "(?:\\s+(?:[NS][EW]?|[EW])\\b\\.?)?" +
            "(?:\\s*,?\\s*(?i:Apt|Apartment|Suite|Ste|Unit|Fl|Floor|#)\\.?\\s*[A-Za-z0-9-]+)?" +
            "(?:\\s*,\\s*$CITY){0,2}" +
            "(?:\\s*,?\\s+[A-Z]{2})?(?:\\s+\\d{5}(?:-\\d{4})?)?(?=$|[\\s,.;!?)])"
    )
    private val PO_BOX = Regex(
        "(?i:\\bP\\.?\\s?O\\.?\\s?Box)\\s+\\d+(?:\\s*,\\s*$CITY)?(?:\\s*,?\\s+[A-Z]{2})?(?:\\s+\\d{5}(?:-\\d{4})?)?(?=$|[\\s,.;!?)])"
    )

    // dates such as 2026-12-12, 12/10/2026, 10.12.26
    private val DATE_LIKE = Regex("^(?:\\d{4}[-/.]\\d{1,2}[-/.]\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4})$")

    // card or account style groups, e.g. 1234 5678 9012
    private val GROUPS_OF_FOUR = Regex("^\\d{4}(?:[ -]\\d{4}){2,}$")

    private val STRONG_OTP_WORDS = Regex(
        "(?i)\\b(otp|passcode|verif\\w*|one[- ]?time|log ?in|sign[- ]?in|2fa|two[- ]factor|authenticat\\w*|" +
            "security code|access code|do not share|don'?t share|never share|expires? in|valid for)"
    )

    /**
     * True for messages that are clearly a login/verification code (as opposed to e.g. "the gate code is 7731"),
     * so they can be left out of the saved-info documents.
     */
    fun isVerificationMessage(body: String, senderAddress: String): Boolean {
        if (findVerificationCode(body) == null) return false
        val fromShortCode = senderAddress.any { it.isLetter() } || senderAddress.count { it.isDigit() } in 1..6
        return fromShortCode || STRONG_OTP_WORDS.containsMatchIn(body)
    }

    // 4+ digits, allowing single spaces, dashes or dots between groups
    private val NUMBER_STRING = Regex("(?<![\\w])[#$]?\\d(?:[\\d]|[ .-](?=\\d)){3,}(?![\\w])")

    private val COMMON_TLDS = setOf(
        "com", "org", "net", "edu", "gov", "mil", "int", "io", "co", "us", "uk", "ca", "au", "de", "fr", "es",
        "it", "nl", "eu", "info", "biz", "app", "dev", "me", "tv", "ly", "gl", "gg", "ai", "xyz", "site",
        "online", "store", "shop", "link", "page", "blog", "news", "to", "in"
    )

    /** Web links such as https://example.com/page, www.example.com or example.com/page. Email addresses are skipped. */
    fun findLinks(body: String): List<Pair<String, IntRange>> {
        val matcher = Patterns.WEB_URL.matcher(body)
        val result = ArrayList<Pair<String, IntRange>>()
        while (matcher.find()) {
            val start = matcher.start()
            if (start > 0 && body[start - 1] == '@') continue
            var value = matcher.group()
            // part of an email address like name@example.com
            val end = start + value.length
            if (end < body.length && body[end] == '@') continue
            if (value.contains('@') && !value.contains("://")) continue
            value = value.trimEnd('.', ',', ';', ':', '!', '?', ')', '\'', '"')
            val explicit = value.contains("://") || value.startsWith("www.", true) || value.contains('/')
            // a bare "word.word" only counts when it ends in a common domain, so "ok.so" isn't a link
            val tld = value.substringAfterLast('.').lowercase()
            val looksLikeLink = explicit || (tld in COMMON_TLDS && value.substringBeforeLast('.').length >= 2)
            if (looksLikeLink && value.length >= 4) {
                result.add(value to (start until start + value.length))
            }
        }
        return result
    }

    // name@example.com, first.last+tag@mail.example.co.uk
    private val EMAIL = Regex("(?<![\\w.+-])[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}(?![\\w-])")

    /** Email addresses such as name@example.com. */
    fun findEmails(body: String): List<Pair<String, IntRange>> =
        EMAIL.findAll(body).map { m ->
            val value = m.value.trimEnd('.')
            value to (m.range.first until m.range.first + value.length)
        }.filter { (value, _) -> !value.startsWith('.') && !value.substringBefore('@').endsWith('.') }.toList()

    fun findPhoneNumbers(body: String): List<Pair<String, IntRange>> {
        val matcher = Patterns.PHONE.matcher(body)
        val result = ArrayList<Pair<String, IntRange>>()
        while (matcher.find()) {
            val value = matcher.group().trim()
            val digits = value.count { it.isDigit() }
            val hasSeparator = value.any { !it.isDigit() }
            // 10+ digits, or a 7-digit local number written with a separator like 555-1234
            val plausible = digits in 10..15 || (digits == 7 && hasSeparator)
            if (plausible && !DATE_LIKE.matches(value) && !GROUPS_OF_FOUR.matches(value)) {
                result.add(value to (matcher.start() until matcher.start() + value.length))
            }
        }
        return result
    }

    /**
     * Phone numbers, addresses and remaining number strings in [body].
     * A piece of text is only reported once: addresses win over phone numbers, phone numbers over plain numbers.
     */
    fun extract(
        body: String,
        phones: Boolean,
        addresses: Boolean,
        numbers: Boolean,
        skipCode: String?,
        links: Boolean = true,
        emails: Boolean = true,
    ): List<Item> {
        val taken = ArrayList<IntRange>()
        val items = ArrayList<Item>()
        fun free(r: IntRange) = taken.none { it.first <= r.last && r.first <= it.last }

        // email addresses first so their domains aren't reported again as links, nor their digits as numbers
        findEmails(body).forEach { (value, range) ->
            if (free(range)) {
                taken.add(range)
                if (emails) items.add(Item(Kind.EMAIL, value))
            }
        }

        // links next so the digits inside them aren't reported again as numbers
        findLinks(body).forEach { (value, range) ->
            if (free(range)) {
                taken.add(range)
                if (links) items.add(Item(Kind.LINK, value))
            }
        }

        (ADDRESS.findAll(body) + PO_BOX.findAll(body)).sortedBy { it.range.first }.forEach { m ->
            if (free(m.range)) {
                taken.add(m.range)
                if (addresses) items.add(Item(Kind.ADDRESS, m.value.trim().trimEnd(',', '.')))
            }
        }

        findPhoneNumbers(body).forEach { (value, range) ->
            if (free(range)) {
                taken.add(range)
                if (phones) items.add(Item(Kind.PHONE, value))
            }
        }

        NUMBER_STRING.findAll(body).forEach { m ->
            if (free(m.range)) {
                taken.add(m.range)
                val digits = m.value.filter { it.isDigit() }
                val isTheCode = skipCode != null && digits == skipCode
                val isDateOrYear = DATE_LIKE.matches(m.value.trim()) || looksLikeYear(m.value.trim())
                if (numbers && !isTheCode && !isDateOrYear && digits.length >= 4) {
                    items.add(Item(Kind.NUMBER, m.value.trim()))
                }
            }
        }

        return items.distinct()
    }
}
