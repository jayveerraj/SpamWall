package com.jayveerraj.spamwall.rules

/** A caller's number reduced to digits, the form every [NumberPattern] is matched against. */
data class NormalizedNumber(
    val digits: String,
    /** True when [digits] start with the country code, i.e. the number is in E.164 form without `+`. */
    val international: Boolean,
) {
    val display: String get() = if (international) "+$digits" else digits

    companion object {
        /**
         * Reduces [raw] (as delivered by the network: `+919876543210`, `09876543210`, `98765 43210`...)
         * to one canonical form, or null when there is no number at all (hidden / private caller).
         *
         * Only one form is produced on purpose: matching several variants would let a national
         * number like `98...` collide with a country-code rule like `+98*`.
         *
         * [toE164] converts a national number using the phone's country (Android's
         * PhoneNumberUtils on device); it returns null when the number can't be converted.
         */
        fun from(raw: String?, toE164: (String) -> String?): NormalizedNumber? {
            if (raw == null) return null
            val cleaned = raw.filter { it.isDigit() || it == '+' }
            val digits = cleaned.filter { it.isDigit() }
            if (digits.isEmpty()) return null

            if (cleaned.startsWith('+')) return NormalizedNumber(digits, international = true)

            toE164(cleaned)?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }?.let {
                return NormalizedNumber(it, international = true)
            }
            if (digits.startsWith("00") && digits.length > 4) {
                return NormalizedNumber(digits.drop(2), international = true)
            }
            return NormalizedNumber(digits, international = false)
        }
    }
}
