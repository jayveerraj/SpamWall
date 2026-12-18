package com.jayveerraj.spamwall.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberPatternTest {
    @Test
    fun `formatting characters are ignored`() {
        assertEquals(NumberPattern.Exact("919876543210"), NumberPattern.parse(" +91 (98765) 43-210 "))
    }

    @Test
    fun `trailing star is a prefix and a lone star matches everything`() {
        assertEquals(NumberPattern.Prefix("91140"), NumberPattern.parse("+91 140*"))
        assertTrue(NumberPattern.parse("*").matches("919876543210"))
    }

    @Test
    fun `wildcards in the middle match whole number only`() {
        val series = NumberPattern.parse("+91 98765 432??")
        assertTrue(series.matches("919876543210"))
        assertFalse(series.matches("9198765432100"))
        assertFalse(series.matches("919876543"))
        assertTrue(NumberPattern.parse("92*555").matches("923001234555"))
    }

    @Test
    fun `slashes make a searched regex`() {
        val regex = NumberPattern.parse("""/^92\d{10}$/""")
        assertTrue(regex.matches("923001234567"))
        assertFalse(regex.matches("919230012345"))
        assertTrue(NumberPattern.parse("/0000/").matches("91980000123"))
    }

    @Test
    fun `invalid patterns are rejected with a message`() {
        for (bad in listOf("", "  ", "+", "12a4", "/[/", "91#")) {
            assertFalse("'$bad' should be invalid", NumberPattern.isValid(bad))
        }
    }
}

class RuleSetTest {
    private fun rule(id: Long, pattern: String, action: RuleAction) = RuleSpec(id, pattern, action)

    @Test
    fun `allow beats block beats silence regardless of rule type`() {
        val rules = RuleSet.compile(listOf(
            rule(1, "+91 140*", RuleAction.SILENCE),
            rule(2, "/^91140123/", RuleAction.BLOCK),
            rule(3, "+91 1401234567", RuleAction.ALLOW),
        ))
        assertEquals(3L, rules.match("911401234567")?.id)
        assertEquals(2L, rules.match("911401230000")?.id)
        assertEquals(1L, rules.match("911409999999")?.id)
        assertNull(rules.match("919876543210"))
    }

    @Test
    fun `invalid rules are skipped and counted`() {
        val rules = RuleSet.compile(listOf(rule(1, "/[/", RuleAction.BLOCK), rule(2, "92*", RuleAction.BLOCK)))
        assertEquals(1, rules.size)
        assertEquals(1, rules.invalidCount)
        assertEquals(2L, rules.match("923001234567")?.id)
    }

    @Test
    fun `duplicate exact numbers keep the strongest action`() {
        val rules = RuleSet.compile(listOf(
            rule(1, "+91 98765 43210", RuleAction.ALLOW),
            rule(2, "919876543210", RuleAction.BLOCK),
        ))
        assertEquals(RuleAction.ALLOW, rules.match("919876543210")?.action)
    }
}

class NormalizedNumberTest {
    private val india: (String) -> String? = { n -> if (n.startsWith("0")) "+91" + n.drop(1) else null }

    @Test
    fun `international numbers keep their digits`() {
        assertEquals(NormalizedNumber("919876543210", true), NormalizedNumber.from("+91 98765-43210", india))
    }

    @Test
    fun `national numbers are converted with the phone's country`() {
        assertEquals(NormalizedNumber("919876543210", true), NormalizedNumber.from("09876543210", india))
    }

    @Test
    fun `00 prefix is international when conversion fails`() {
        assertEquals(NormalizedNumber("923001234567", true), NormalizedNumber.from("00923001234567") { null })
    }

    @Test
    fun `unconvertible numbers stay as received`() {
        assertEquals(NormalizedNumber("12345", false), NormalizedNumber.from("12345") { null })
    }

    @Test
    fun `hidden numbers have no digits`() {
        assertNull(NormalizedNumber.from(null, india))
        assertNull(NormalizedNumber.from("", india))
        assertNull(NormalizedNumber.from("Private", india))
    }
}

class ScreeningPolicyTest {
    private val rules = RuleSet.compile(listOf(
        RuleSpec(1, "92*", RuleAction.BLOCK),
        RuleSpec(2, "+92 300 1234567", RuleAction.ALLOW),
    ))
    private val scammer = NormalizedNumber("923007654321", true)
    private val friend = NormalizedNumber("923001234567", true)

    private fun decide(call: IncomingCall, settings: ScreeningSettings = ScreeningSettings()) =
        ScreeningPolicy.decide(call, settings, rules)

    @Test
    fun `rules decide matching calls`() {
        assertEquals(Verdict(RuleAction.BLOCK, VerdictReason.RULE, rules.match(scammer.digits)), decide(IncomingCall(scammer)))
        assertEquals(RuleAction.ALLOW, decide(IncomingCall(friend)).action)
    }

    @Test
    fun `disabled protection lets everything ring`() {
        assertEquals(VerdictReason.DISABLED, decide(IncomingCall(scammer), ScreeningSettings(enabled = false)).reason)
    }

    @Test
    fun `hidden numbers are blocked only when asked`() {
        assertEquals(RuleAction.ALLOW, decide(IncomingCall(null)).action)
        assertEquals(VerdictReason.HIDDEN, decide(IncomingCall(null), ScreeningSettings(blockHidden = true)).reason)
    }

    @Test
    fun `failed verification blocks only when asked and never overrides an allow rule`() {
        val unknown = NormalizedNumber("14155550100", true)
        assertEquals(RuleAction.ALLOW, decide(IncomingCall(unknown, verificationFailed = true)).action)
        val strict = ScreeningSettings(blockUnverified = true)
        assertEquals(VerdictReason.UNVERIFIED, decide(IncomingCall(unknown, verificationFailed = true), strict).reason)
        assertEquals(RuleAction.ALLOW, decide(IncomingCall(friend, verificationFailed = true), strict).action)
    }

    @Test
    fun `repeated callers get through only when enabled`() {
        val again = IncomingCall(scammer, calledRecently = true)
        assertEquals(RuleAction.BLOCK, decide(again).action)
        assertEquals(VerdictReason.REPEATED, decide(again, ScreeningSettings(allowRepeated = true)).reason)
    }
}

class RuleListParserTest {
    @Test
    fun `parses header, quotes, defaults and comments`() {
        val result = RuleListParser.parse("""
            # SpamWall list
            pattern,action,label
            +91 140*,silence,TRAI telemarketing
            "/^92\d{2,5}$/",block,"Pakistan, short"
            +91 98765 43210

            12a4,block,bad pattern
            +1 555*,explode,bad action
        """.trimIndent().lineSequence())

        assertEquals(listOf(
            ParsedRule("+91 140*", RuleAction.SILENCE, "TRAI telemarketing"),
            ParsedRule("""/^92\d{2,5}$/""", RuleAction.BLOCK, "Pakistan, short"),
            ParsedRule("+91 98765 43210", RuleAction.BLOCK, ""),
        ), result.rules)
        assertEquals(2, result.skipped)
        assertFalse(result.truncated)
    }

    @Test
    fun `header columns may be in any order and use description`() {
        val result = RuleListParser.parse(sequenceOf("description,pattern", "Scam series,92300*"))
        assertEquals(listOf(ParsedRule("92300*", RuleAction.BLOCK, "Scam series")), result.rules)
    }

    @Test
    fun `stops at the rule limit`() {
        val result = RuleListParser.parse(sequenceOf("1", "2", "3"), maxRules = 2)
        assertEquals(2, result.rules.size)
        assertTrue(result.truncated)
    }

    @Test
    fun `doubled quotes inside quoted fields`() {
        assertEquals(listOf("a\"b", "c"), RuleListParser.splitCsvLine("\"a\"\"b\",c"))
    }
}

class RuleDraftTest {
    private val india = Countries.byIso("IN")

    private fun pattern(kind: RuleKind, input: String, country: Country? = india) = RuleDraft(kind, country, input).toPattern()

    @Test
    fun `simple kinds build patterns that match as described`() {
        assertEquals("+91 9876543210", pattern(RuleKind.NUMBER, "098765 43210"))
        assertEquals("+91 140*", pattern(RuleKind.STARTS_WITH, "140"))
        assertEquals("*000", pattern(RuleKind.ENDS_WITH, "000"))
        assertEquals("*5555*", pattern(RuleKind.CONTAINS, "55-55"))
        assertEquals("+92*", pattern(RuleKind.COUNTRY, "", Countries.byIso("PK")))

        assertTrue(NumberPattern.parse(pattern(RuleKind.STARTS_WITH, "140")!!).matches("911401234567"))
        assertTrue(NumberPattern.parse(pattern(RuleKind.ENDS_WITH, "000")!!).matches("919876540000"))
        assertTrue(NumberPattern.parse(pattern(RuleKind.CONTAINS, "5555")!!).matches("919855551234"))
        assertFalse(NumberPattern.parse(pattern(RuleKind.CONTAINS, "5555")!!).matches("919876543210"))
    }

    @Test
    fun `typed international numbers ignore the chosen country`() {
        assertEquals("+44 2079460000", pattern(RuleKind.NUMBER, "+44 20 7946 0000"))
        assertEquals("+92 300*", pattern(RuleKind.STARTS_WITH, "0092 300"))
    }

    @Test
    fun `trunk prefixes are dropped only where they are not part of the number`() {
        assertEquals("+39 0612345678", pattern(RuleKind.NUMBER, "06 1234 5678", Countries.byIso("IT")))
        assertEquals("+1 4155550100", pattern(RuleKind.NUMBER, "1 415 555 0100", Countries.byIso("US")))
    }

    @Test
    fun `incomplete drafts report what is missing`() {
        assertEquals(DraftProblem.NOT_DIGITS, RuleDraft(RuleKind.NUMBER, india, "98765x").problem)
        assertEquals(DraftProblem.NO_DIGITS, RuleDraft(RuleKind.STARTS_WITH, india, "0").problem)
        assertEquals(DraftProblem.NO_COUNTRY, RuleDraft(RuleKind.COUNTRY, null).problem)
        assertEquals(DraftProblem.INVALID_PATTERN, RuleDraft(RuleKind.ADVANCED, input = "/[/").problem)
        assertNull(RuleDraft(RuleKind.ADVANCED, input = "/[/").toPattern())
    }

    @Test
    fun `saved patterns open in the simplest form that keeps them`() {
        assertEquals(RuleDraft(RuleKind.STARTS_WITH, india, "140"), RuleDraft.fromPattern("+91 140*"))
        assertEquals(RuleDraft(RuleKind.NUMBER, india, "9876543210"), RuleDraft.fromPattern("+91 98765 43210"))
        assertEquals(RuleDraft(RuleKind.COUNTRY, Countries.byIso("PK")), RuleDraft.fromPattern("92*"))
        assertEquals(RuleDraft(RuleKind.ENDS_WITH, india, "000"), RuleDraft.fromPattern("*000", "IN"))
        assertEquals(RuleDraft(RuleKind.CONTAINS, null, "5555"), RuleDraft.fromPattern("*5555*"))
        for (advanced in listOf("/^92/", "*", "+91 98765 432??", "+91 98*000", "+91 0123", "+91*0")) {
            assertEquals(advanced, RuleKind.ADVANCED, RuleDraft.fromPattern(advanced).kind)
        }
    }

    @Test
    fun `shared calling codes prefer the home country and name the others`() {
        assertEquals("CA", RuleDraft.fromPattern("+1*", "CA").country?.iso)
        assertEquals("US", RuleDraft.fromPattern("+1*", "IN").country?.iso)
        assertEquals(listOf("KZ"), Countries.sharingCode(Countries.byIso("RU")!!).map { it.iso })
    }
}
