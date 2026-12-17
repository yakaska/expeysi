package com.expeysi.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `парсинг рублей и копеек`() {
        assertEquals(12_345L, Money.parseToMinor("123,45"))
        assertEquals(12_345L, Money.parseToMinor("123.45"))
        assertEquals(12_340L, Money.parseToMinor("123.4"))
        assertEquals(100_000L, Money.parseToMinor("1000"))
        assertEquals(5L, Money.parseToMinor("0,05"))
    }

    @Test
    fun `парсинг мусора даёт null`() {
        assertNull(Money.parseToMinor(""))
        assertNull(Money.parseToMinor("abc"))
        assertNull(Money.parseToMinor("1.2.3"))
        assertNull(Money.parseToMinor("12,345"))
        assertNull(Money.parseToMinor(","))
    }

    @Test
    fun `сверхдлинный ввод отклоняется без исключений`() {
        // Целая часть длиннее 12 цифр — граница MAX_INPUT_MINOR: не сумма,
        // а мусор, который не должен валить форму NumberFormatException.
        assertNull(Money.parseToMinor("99999999999999"))
        assertNull(Money.parseToMinor("99999999999999,00"))
        assertNull(Money.parseToMinor("1000000000000,00"))
        assertNull(Money.parseToMinor("-99999999999999"))
        assertNull(Money.parseToMinor("9300000000000000000"))
        assertNull(Money.parseToMinor("9300000000000000000,50"))
    }

    @Test
    fun `граница ввода принимается целиком`() {
        assertEquals(Money.MAX_INPUT_MINOR, Money.parseToMinor("999999999999,99"))
        assertEquals(Money.MAX_INPUT_MINOR - 99, Money.parseToMinor("999999999999"))
        assertEquals(-Money.MAX_INPUT_MINOR, Money.parseToMinor("-999999999999,99"))
        // Ведущие нули длину целой части не составляют: ограничение — по значению.
        assertEquals(123_456L, Money.parseToMinor("000000000001234,56"))
    }

    @Test
    fun `форматирование с группировкой и копейками`() {
        assertEquals("0,00", Money.format(0))
        assertEquals("1,05", Money.format(105))
        assertEquals("1 234,56", Money.format(123_456))
        assertEquals("-50,00", Money.format(-5_000))
        assertEquals("12 345 678,90", Money.format(1_234_567_890L))
    }

    @Test
    fun `ввод форматируется с группировкой и запятой`() {
        assertEquals("1 234 567,89", Money.formatInput("1234567.89"))
        assertEquals("1 234 567,89", Money.formatInput("1 234 567,89"))
        assertEquals("10 000,", Money.formatInput("10000."))
        assertEquals("-1 234,5", Money.formatInput("-1234,5"))
        assertEquals("", Money.formatInput(""))
    }

    @Test
    fun `введённые нули заменяют префил а не слипаются с ним`() {
        assertEquals("0", Money.formatInput("0"))
        assertEquals("5", Money.formatInput("05"))
        assertEquals("0", Money.formatInput("000"))
        assertEquals("0,5", Money.formatInput("0,5"))
        assertEquals("0,05", Money.formatInput("0,05"))
        assertEquals("-5", Money.formatInput("-05"))
        assertEquals("10 000", Money.formatInput("010000"))
    }

    @Test
    fun `некорректный ввод не перезаписывается форматированием`() {
        assertEquals("1.2.3", Money.formatInput("1.2.3"))
        assertEquals("abc", Money.formatInput("abc"))
    }

    @Test
    fun `компактное форматирование без копеек`() {
        val below = Money.compact(1_234_500L)
        assertEquals(Money.Scale.NONE, below.scale)
        assertEquals("12\u00A0345", below.digits)
    }

    @Test
    fun `компактное форматирование с копейками`() {
        val below = Money.compact(123_456L)
        assertEquals(Money.Scale.NONE, below.scale)
        assertEquals("1 234,56", below.digits)
    }

    @Test
    fun `компактное форматирование миллионов`() {
        val millions = Money.compact(670_000_000L)
        assertEquals(Money.Scale.MILLION, millions.scale)
        assertEquals("6,7", millions.digits)

        val exact = Money.compact(600_000_000L)
        assertEquals(Money.Scale.MILLION, exact.scale)
        assertEquals("6", exact.digits)
    }

    @Test
    fun `компактное форматирование миллиардов`() {
        val billions = Money.compact(120_000_000_000L)
        assertEquals(Money.Scale.BILLION, billions.scale)
        assertEquals("1,2", billions.digits)
    }

    @Test
    fun `компактное форматирование округляет вверх`() {
        // 9 999 999 999,90 → 10 млрд.
        val rounded = Money.compact(999_999_999_990L)
        assertEquals(Money.Scale.BILLION, rounded.scale)
        assertEquals("10", rounded.digits)
    }

    @Test
    fun `компактное форматирование уходит на следующий порядок`() {
        // 999 999 990 → не «1 000 млн», а «1 млрд».
        val bumped = Money.compact(99_999_999_900L)
        assertEquals(Money.Scale.BILLION, bumped.scale)
        assertEquals("1", bumped.digits)
    }

    @Test
    fun `компактное форматирование сохраняет знак`() {
        val negative = Money.compact(-670_000_000L)
        assertEquals(Money.Scale.MILLION, negative.scale)
        assertEquals("-6,7", negative.digits)
    }

    @Test
    fun `ноль отображается как обычное число`() {
        val zero = Money.compact(0)
        assertEquals(Money.Scale.NONE, zero.scale)
        assertEquals("0", zero.digits)
    }

    @Test
    fun `вставленная сумма поддерживает разные пробелы`() {
        assertEquals(123_456L, Money.parseToMinor("1\u00A0234,56"))
        assertEquals(123_456L, Money.parseToMinor("\n1\u202F234,56 "))
        assertEquals("1 234,56", Money.formatInput("1\u00A0234,56"))
        assertEquals("1 234,56", Money.formatInput("1\u202F234,56"))
    }

    @Test
    fun `парсинг и форматирование согласованы`() {
        assertEquals(123_456L, Money.parseToMinor(Money.format(123_456)))
    }

    @Test
    fun `форматирование без дробной части`() {
        assertEquals("0", Money.formatWhole(0))
        assertEquals("9", Money.formatWhole(999))
        assertEquals("9\u00A0999", Money.formatWhole(999_999))
        assertEquals("10\u00A0000", Money.formatWhole(1_000_000))
        assertEquals("-487", Money.formatWhole(-48_750))
        assertEquals("-92\u00A0233\u00A0720\u00A0368\u00A0547\u00A0758", Money.formatWhole(Long.MIN_VALUE))
    }

    @Test
    fun `автоформатирование убирает нулевые копейки`() {
        assertEquals("0", Money.formatAuto(0))
        assertEquals("1", Money.formatAuto(100))
        assertEquals("1,50", Money.formatAuto(150))
        assertEquals("1 234,56", Money.formatAuto(123_456))
        assertEquals("58\u00A0000", Money.formatAuto(58_000_00L))
        assertEquals("-1,50", Money.formatAuto(-150))
        assertEquals("-58\u00A0000", Money.formatAuto(-58_000_00L))
    }

    @Test
    fun `поле редактирования получает сумму через формат ввода`() {
        assertEquals("58 000", Money.formatInput(Money.formatAuto(58_000_00L)))
        assertEquals("1 234,56", Money.formatInput(Money.formatAuto(123_456)))
        assertEquals("-50", Money.formatInput(Money.formatAuto(-5_000)))
        assertEquals(58_000_00L, Money.parseToMinor("58 000"))
        assertEquals(123_456L, Money.parseToMinor(Money.formatInput(Money.formatAuto(123_456))))
    }

    @Test
    fun `компактная строка без крупных порядков`() {
        val million = "млн"
        val billion = "млрд"
        assertEquals("0", Money.formatCompact(0, million, billion))
        assertEquals("9,99", Money.formatCompact(999, million, billion))
        // У дробных значений format() группирует разряды обычным пробелом.
        assertEquals("9 999,99", Money.formatCompact(999_999, million, billion))
        assertEquals("10\u00A0000", Money.formatCompact(1_000_000, million, billion))
        assertEquals("455 841,37", Money.formatCompact(45_584_137, million, billion))
        assertEquals("-455 841,37", Money.formatCompact(-45_584_137, million, billion))
        assertEquals("48 750,25", Money.formatCompact(4_875_025, million, billion))
        assertEquals("-0,99", Money.formatCompact(-99, million, billion))
    }

    @Test
    fun `компактная строка с единицами порядка`() {
        val million = "млн"
        val billion = "млрд"
        assertEquals("6,7\u00A0млн", Money.formatCompact(670_000_000L, million, billion))
        assertEquals("6\u00A0млн", Money.formatCompact(600_000_000L, million, billion))
        assertEquals("-6,7\u00A0млн", Money.formatCompact(-670_000_000L, million, billion))
        assertEquals("1,2\u00A0млрд", Money.formatCompact(120_000_000_000L, million, billion))
    }

    @Test
    fun `округление компактной строки не даёт 1000 млн`() {
        // 999 950 000 основных единиц → не «1000,0 млн», а «1 млрд».
        assertEquals("1\u00A0млрд", Money.formatCompact(99_995_000_000L, "млн", "млрд"))
        assertEquals("10\u00A0млн", Money.formatCompact(999_950_000L, "млн", "млрд"))
    }

    @Test
    fun `экстремальные значения не бросают исключений`() {
        Money.formatWhole(Long.MAX_VALUE)
        Money.formatWhole(Long.MIN_VALUE)
        Money.formatCompact(Long.MAX_VALUE, "млн", "млрд")
        Money.compact(Long.MAX_VALUE)
        Money.compact(Long.MIN_VALUE)
        assertEquals("92 233 720 368 547 758,07", Money.formatCompact(Long.MAX_VALUE, "млн", "млрд"))
    }

    @Test
    fun `дробность берётся из кода валюты`() {
        assertEquals(0, Money.digits("VND"))
        assertEquals(2, Money.digits("USD"))
        assertEquals(2, Money.digits("RUB"))
        assertEquals(2, Money.digits("EUR"))
        // Неизвестный код и пустая строка — две дробные части по умолчанию.
        assertEquals(2, Money.digits("ABC"))
        assertEquals(2, Money.digits(""))
    }

    @Test
    fun `сумма форматируется с дробностью валюты`() {
        // Донг хранится целыми: сотые доли в базе — разряды суммы, не дробные части.
        assertEquals("50\u00A0000", Money.formatAmount(5_000_000, "VND"))
        assertEquals("1,23", Money.formatAmount(123, "USD"))
        assertEquals("1 234,56", Money.formatAmount(123_456, "RUB"))
        assertEquals("1,50", Money.formatAmount(150, "ABC"))
    }

    @Test
    fun `курс форматируется в дробности слабой валюты`() {
        // Слабая валюта целая — курс целым числом с неразрывными пробелами.
        assertEquals("25\u00A0000", Money.formatFactor(25_000.0, "VND"))
        // Слабая валюта с двумя знаками — курс с копейками.
        assertEquals("98,00", Money.formatFactor(98.0, "USD"))
        assertEquals("1,03", Money.formatFactor(1.029, "USD"))
    }

    @Test
    fun `курс пары не зависит от направления перевода`() {
        // 2 500 000 000 донгов ↔ 100 000 центов: база — доллар, курс в донгах.
        val vndToUsd = Money.rateQuote(
            sentMinor = 2_500_000_000,
            sentCode = "VND",
            sentSymbol = "₫",
            receivedMinor = 100_000,
            receivedCode = "USD",
            receivedSymbol = "$",
        )
        val usdToVnd = Money.rateQuote(
            sentMinor = 100_000,
            sentCode = "USD",
            sentSymbol = "$",
            receivedMinor = 2_500_000_000,
            receivedCode = "VND",
            receivedSymbol = "₫",
        )
        assertEquals(RateQuote(baseSymbol = "$", factorText = "25\u00A0000", quotedSymbol = "₫"), vndToUsd)
        assertEquals(vndToUsd, usdToVnd)
    }

    @Test
    fun `курс дешёвой валюты инвертируется к сильной`() {
        // 196 рублей за 2 доллара: база — доллар, курс «1 $ = 98,00 ₽».
        val rubToUsd = Money.rateQuote(
            sentMinor = 19_600,
            sentCode = "RUB",
            sentSymbol = "₽",
            receivedMinor = 200,
            receivedCode = "USD",
            receivedSymbol = "$",
        )
        assertEquals(RateQuote(baseSymbol = "$", factorText = "98,00", quotedSymbol = "₽"), rubToUsd)
    }

    @Test
    fun `крохотный курс разворачивается к сильной валюте`() {
        // 10 000 рублей дают 1 доллар: прямой курс округлился бы до «1 ₽ = 0,00 $».
        val quote = Money.rateQuote(
            sentMinor = 1_000_000,
            sentCode = "RUB",
            sentSymbol = "₽",
            receivedMinor = 100,
            receivedCode = "USD",
            receivedSymbol = "$",
        )
        assertEquals(RateQuote(baseSymbol = "$", factorText = "10 000,00", quotedSymbol = "₽"), quote)
    }

    @Test
    fun `курс не считается без сумм и символов`() {
        assertNull(
            Money.rateQuote(0, "USD", "$", 100, "VND", "₫"),
        )
        assertNull(
            Money.rateQuote(100, "USD", "$", 0, "VND", "₫"),
        )
        assertNull(
            Money.rateQuote(100, "USD", "", 100, "VND", "₫"),
        )
        assertNull(
            Money.rateQuote(100, "USD", "$", 100, "VND", " "),
        )
    }
}
