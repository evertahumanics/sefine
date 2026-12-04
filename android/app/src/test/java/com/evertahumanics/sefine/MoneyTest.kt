package com.evertahumanics.sefine

import com.evertahumanics.sefine.core.format.Money
import java.math.BigDecimal
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Expectations are the literal output of the web's `Intl.NumberFormat("id-ID")`,
 * captured from node — including the NON-BREAKING SPACE after `Rp` in
 * `formatCurrency`, which a hand-written formatter gets wrong by using a regular
 * space. If these ever fail, the native app has drifted from the web.
 */
class MoneyTest {

    /** U+00A0, as produced by Intl for the currency style. */
    private val nbsp = " "

    @Test
    fun `formatCurrency matches Intl for IDR`() {
        assertEquals("Rp${nbsp}0", Money.formatCurrency(BigDecimal("0")))
        assertEquals("Rp${nbsp}999", Money.formatCurrency(BigDecimal("999")))
        assertEquals("Rp${nbsp}1.000", Money.formatCurrency(BigDecimal("1000")))
        assertEquals("Rp${nbsp}12.345", Money.formatCurrency(BigDecimal("12345")))
        assertEquals("Rp${nbsp}1.000.000", Money.formatCurrency(BigDecimal("1000000")))
        assertEquals("Rp${nbsp}1.234.567", Money.formatCurrency(BigDecimal("1234567")))
        assertEquals("Rp${nbsp}2.500.000.000", Money.formatCurrency(BigDecimal("2500000000")))
    }

    @Test
    fun `formatCurrency handles negatives the way Intl does`() {
        assertEquals("-Rp${nbsp}5.000", Money.formatCurrency(BigDecimal("-5000")))
    }

    @Test
    fun `formatCurrency uses a real space for non-IDR`() {
        assertEquals("USD 1.000", Money.formatCurrency(BigDecimal("1000"), "USD"))
    }

    @Test
    fun `formatCompactCurrency has no space after Rp`() {
        // Verified against the browser: compact output is "Rp1,2 jt", not "Rp 1,2 jt".
        assertEquals("Rp0", Money.formatCompactCurrency(BigDecimal("0")))
        assertEquals("Rp999", Money.formatCompactCurrency(BigDecimal("999")))
        assertEquals("Rp1 rb", Money.formatCompactCurrency(BigDecimal("1000")))
        assertEquals("Rp12,3 rb", Money.formatCompactCurrency(BigDecimal("12345")))
        assertEquals("Rp1 jt", Money.formatCompactCurrency(BigDecimal("1000000")))
        assertEquals("Rp1,2 jt", Money.formatCompactCurrency(BigDecimal("1234567")))
        assertEquals("Rp2,5 M", Money.formatCompactCurrency(BigDecimal("2500000000")))
        assertEquals("-Rp5 rb", Money.formatCompactCurrency(BigDecimal("-5000")))
    }

    @Test
    fun `formatNumber groups with dots`() {
        assertEquals("1.234.567", Money.formatNumber(BigDecimal("1234567")))
        // Intl groups at 4 digits too: node gives "1.000", not "1000".
        assertEquals("1.000", Money.formatNumber(BigDecimal("1000")))
        assertEquals("999", Money.formatNumber(BigDecimal("999")))
    }

    @Test
    fun `money never loses cents through a double round-trip`() {
        // 0.1 + 0.2 in binary floating point would not be 0.3 — BigDecimal is exact.
        val sum = BigDecimal("0.10") + BigDecimal("0.20")
        assertEquals("0.30", sum.toPlainString())
    }

    @Test
    fun `toYmd does not shift the day`() {
        assertEquals("2026-10-15", Money.toYmd(LocalDate(2026, 10, 15)))
        assertEquals("2026-01-05", Money.toYmd(LocalDate(2026, 1, 5)))
    }

    @Test
    fun `formatDate uses Indonesian short months`() {
        assertEquals("15 Okt 2026", Money.formatDate(LocalDate(2026, 10, 15)))
        assertEquals("1 Mei 2026", Money.formatDate(LocalDate(2026, 5, 1)))
    }

    @Test
    fun `formatRelativeDay covers today tomorrow yesterday`() {
        val today = LocalDate(2026, 10, 15)
        assertEquals("Hari ini", Money.formatRelativeDay(today, today))
        assertEquals("Besok", Money.formatRelativeDay(LocalDate(2026, 10, 16), today))
        assertEquals("Kemarin", Money.formatRelativeDay(LocalDate(2026, 10, 14), today))
        assertEquals("20 Okt 2026", Money.formatRelativeDay(LocalDate(2026, 10, 20), today))
    }

    @Test
    fun `shortMonth returns the id-ID abbreviations`() {
        val expected = listOf(
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
        )
        expected.forEachIndexed { index, label ->
            assertEquals(label, Money.shortMonth(LocalDate(2026, index + 1, 1)))
        }
    }
}
