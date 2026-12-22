package com.expeysi.app.data.csv

import com.expeysi.app.data.csv.CsvFormat.EXTENDED_HEADER
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CategoryEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

private val UTC: ZoneId = ZoneId.of("UTC")

private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilli()

private fun row(vararg fields: String): String = fields.joinToString(";")

/** Хвост строки без долговых данных: после «цвета баланса» десять пустых полей (связка, комиссия, восемь долговых). */
private const val TAIL = ";;;;;;;;;;"

/** Хвост ноги перевода: связка занята, затем комиссия и восемь долговых колонок. */
private const val TAIL_AFTER_LINK = ";;;;;;;;;"

/** Хвост ноги перевода с комиссией: восемь пустых долговых колонок после «Комиссии». */
private const val TAIL_AFTER_FEE = ";;;;;;;;"

class CsvExportServiceTest {

    private val balances = listOf(
        balance("b1", "Основной", "RUB", iconKey = "payments", colorKey = "blue"),
        balance("b2", "Вьетнам", "USD", iconKey = "home", colorKey = "red"),
    )

    @Test
    fun `собирается файл со служебными строками и операциями по датам`() {
        val now = millis("2026-02-01T00:00:00Z")
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1", iconKey = "credit_card"),
                account("a2", "Наличные", opening = -10_000, balanceId = "b1", colorKey = "green"),
                account("a3", "Пусто", opening = 0, balanceId = "b1"),
                // Валюта счёта в БД всегда резервный «RUB»: в файл идёт валюта баланса.
                account("a4", "Доллары", opening = 250_000, balanceId = "b2", iconKey = "savings", colorKey = "amber"),
                account("a5", "Удалено", opening = 99_00, balanceId = "b2", deleted = true),
            ),
            balances = balances,
            categories = listOf(
                category("c1", "Еда", TxType.EXPENSE, iconKey = "restaurant", colorKey = "orange"),
                category("c2", "Зарплата", TxType.INCOME, iconKey = "work", colorKey = "green"),
                category("c3", "Старое", TxType.EXPENSE, iconKey = "home", colorKey = "red", deleted = true),
            ),
            transactions = listOf(
                tx("t1", TxType.INCOME, 150_000, "a1", "c2", millis("2026-01-02T03:04:00Z")),
                tx("t2", TxType.EXPENSE, 25_050, "a1", "c1", millis("2026-01-05T22:30:00Z"), note = "Магазин; «ужин»"),
                tx("t3", TxType.EXPENSE, 5_000, "a2", "c1", millis("2025-12-31T10:00:00Z")),
                tx("t4", TxType.EXPENSE, 7_000, "a2", "c3", millis("2026-01-07T12:00:00Z")),
                tx("t5", TxType.EXPENSE, 1_000, "a1", "c1", millis("2026-01-08T00:00:00Z"), deleted = true),
                tx("t6", TxType.EXPENSE, 2_000, "a5", "c1", millis("2026-01-09T00:00:00Z")),
            ),
            nowMillis = now,
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE),
        )

        // Служебные строки: по имени счёта; дата — ранняя выгруженная операция счёта,
        // у счёта без операций (Доллары) — время экспорта. Нулевой остаток строки не
        // создаёт, удалённые счёт и операция пропущены. Валюта — из баланса счёта.
        // Долговые колонки у строк без контрагентов пустые.
        val expected = listOf(
            EXTENDED_HEADER,
            "2026-02-01;00:00;Доллары;Начальный остаток;2500.00;USD;;;;savings;amber;Вьетнам;home;red$TAIL",
            "2026-01-02;00:00;Карта;Начальный остаток;500.00;RUB;;;;credit_card;blue;Основной;payments;blue$TAIL",
            "2025-12-31;00:00;Наличные;Начальный остаток;-100.00;RUB;;;;payments;green;Основной;payments;blue$TAIL",
            "2025-12-31;10:00;Наличные;Еда;-50.00;RUB;;restaurant;orange;payments;green;Основной;payments;blue$TAIL",
            "2026-01-02;03:04;Карта;Зарплата;1500.00;RUB;;work;green;credit_card;blue;Основной;payments;blue$TAIL",
            "2026-01-05;22:30;Карта;Еда;-250.50;RUB;\"Магазин; «ужин»\";restaurant;orange;credit_card;blue;Основной;payments;blue$TAIL",
            "2026-01-07;12:00;Наличные;Старое;-70.00;RUB;;home;red;payments;green;Основной;payments;blue$TAIL",
            "",
        ).joinToString("\r\n")
        assertEquals(expected, file.text)
        assertEquals(4, file.transactionCount)
    }

    @Test
    fun `фильтр типов оставляет выбранные операции и служебные строки`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1", iconKey = "credit_card"),
                account("a2", "Наличные", opening = -10_000, balanceId = "b1"),
            ),
            balances = balances,
            categories = listOf(category("c2", "Зарплата", TxType.INCOME, iconKey = "work", colorKey = "green")),
            transactions = listOf(
                tx("t1", TxType.INCOME, 150_000, "a1", "c2", millis("2026-01-02T03:04:00Z")),
                tx("t2", TxType.EXPENSE, 25_050, "a1", "c1", millis("2026-01-05T22:30:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME),
        )

        // Расходы не выгружаются; у счёта Наличные нет выгруженных операций, поэтому
        // дата его служебной строки падает на время экспорта. Остатки и оформление
        // выгружаются всегда.
        val expected = listOf(
            EXTENDED_HEADER,
            "2026-01-02;00:00;Карта;Начальный остаток;500.00;RUB;;;;credit_card;blue;Основной;payments;blue$TAIL",
            "2026-02-01;00:00;Наличные;Начальный остаток;-100.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
            "2026-01-02;03:04;Карта;Зарплата;1500.00;RUB;;work;green;credit_card;blue;Основной;payments;blue$TAIL",
            "",
        ).joinToString("\r\n")
        assertEquals(expected, file.text)
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `без выбранных типов остаются только служебные строки`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
                account("a2", "Наличные", opening = -10_000, balanceId = "b1"),
            ),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                tx("t1", TxType.INCOME, 150_000, "a1", "c1", millis("2026-01-02T03:04:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = emptySet(),
        )

        assertEquals(
            listOf(
                EXTENDED_HEADER,
                "2026-02-01;00:00;Карта;Начальный остаток;500.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
                "2026-02-01;00:00;Наличные;Начальный остаток;-100.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(0, file.transactionCount)
    }

    @Test
    fun `ноги перевода выгружаются расходом и доходом в категории Перевод`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
                account("a2", "Кошелёк", opening = 0, balanceId = "b1"),
            ),
            balances = balances,
            categories = listOf(category("c2", "Зарплата", TxType.INCOME, iconKey = "work", colorKey = "green")),
            transactions = listOf(
                tx("t1", TxType.TRANSFER_OUT, 30_000, "a1", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a2"),
                tx("t2", TxType.TRANSFER_IN, 30_000, "a2", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a1"),
                tx("t3", TxType.INCOME, 150_000, "a1", "c2", millis("2026-01-02T06:04:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE, TxType.TRANSFER_OUT, TxType.TRANSFER_IN),
        )

        // Списание — минус, зачисление — плюс: остатки после реимпорта совпадают.
        // Ноги несут общую связку и иконку перевода; служебная строка Кошелька
        // не пишется (нулевой остаток), дата служебной строки Карты — ранняя
        // его операция. У остальных строк связка пустая.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "03:04", "Карта", "Перевод", "-300.00", "RUB",
                    "", "swap_horiz", "default", "payments", "blue", "Основной", "payments", "blue",
                    "L1", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "03:04", "Кошелёк", "Перевод", "300.00", "RUB",
                    "", "swap_horiz", "default", "payments", "blue", "Основной", "payments", "blue",
                    "L1", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "06:04", "Карта", "Зарплата", "1500.00", "RUB",
                    "", "work", "green", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(3, file.transactionCount)
    }

    @Test
    fun `комиссия выписывается отдельной колонкой и не попадает в сумму списания`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
                account("a2", "Кошелёк", opening = 0, balanceId = "b1"),
            ),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                // amountMinor — «всего списано» (30 000 отправлено + 1 500 комиссия).
                tx("t1", TxType.TRANSFER_OUT, 31_500, "a1", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a2", feeMinor = 1_500),
                tx("t2", TxType.TRANSFER_IN, 30_000, "a2", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a1"),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.TRANSFER_OUT, TxType.TRANSFER_IN),
        )

        // В «Сумме» ноги списания — чистое отправление (−300.00), комиссия —
        // «15.00» в своей колонке; зачисление и служебные строки пишут пустоту.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "03:04", "Карта", "Перевод", "-300.00", "RUB",
                    "", "swap_horiz", "default", "payments", "blue", "Основной", "payments", "blue",
                    "L1", "15.00", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "03:04", "Кошелёк", "Перевод", "300.00", "RUB",
                    "", "swap_horiz", "default", "payments", "blue", "Основной", "payments", "blue",
                    "L1", "", "", "", "", "", "", "", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(2, file.transactionCount)
    }

    @Test
    fun `переводы не выгружаются без выбранного типа`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
            ),
            balances = balances,
            categories = listOf(category("c2", "Зарплата", TxType.INCOME, iconKey = "work", colorKey = "green")),
            transactions = listOf(
                tx("t1", TxType.TRANSFER_OUT, 30_000, "a1", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a2"),
                tx("t2", TxType.TRANSFER_IN, 30_000, "a2", "", millis("2026-01-02T03:04:00Z"), linkedId = "L1", counterpartyAccountId = "a1"),
                tx("t3", TxType.INCOME, 150_000, "a1", "c2", millis("2026-01-02T06:04:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME),
        )

        assertEquals(
            listOf(
                EXTENDED_HEADER,
                "2026-01-02;00:00;Карта;Начальный остаток;500.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
                "2026-01-02;06:04;Карта;Зарплата;1500.00;RUB;;work;green;payments;blue;Основной;payments;blue$TAIL",
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `долговые операции и корректировки идут после остатков с колонками контрагента`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                tx(
                    "t1",
                    TxType.DEBT_LEND,
                    50_000,
                    "a1",
                    "",
                    millis("2026-01-02T03:04:00Z"),
                    note = "занял до зарплаты",
                    counterpartyId = "cp1",
                    dueDate = millis("2026-03-01T00:00:00Z"),
                ),
            ),
            counterparties = listOf(
                counterparty("cp1", "Алёна", type = "person", note = "коллега"),
                counterparty("cp2", "Мастерская", type = "company", archived = true),
            ),
            debtAdjustments = listOf(
                adjustment("ad1", "cp2", DebtAdjustmentKind.WRITE_OFF, -30_000, "2026-01-05", note = "частичное списание", countInStats = true),
                adjustment("ad2", "cp1", DebtAdjustmentKind.OPENING_BALANCE, 10_000, "2026-01-03"),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.DEBT_LEND),
        )

        // Порядок секций: остатки, корректировки (по имени контрагента, затем дата),
        // операции. Сумма долга — минус со всей величины; атрибуты контрагента —
        // из его сущности на каждой его строке, «В отчётов» маркера — «1»/«0».
        // Поля строки: дата, время, счет, категория, сумма, валюта, комментарий,
        // иконка/цвет категории, иконка/цвет счета, название/иконка/цвет баланса,
        // связка, комиссия, контрагент, тип, заметка, архив, вид долга, срок, в отчётах.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                // Корректировки: «Название счета» — контрагент, а не счет.
                row(
                    "2026-01-03", "00:00", "Алёна", "Начальный остаток долга", "100.00", "RUB",
                    "", "", "", "", "", "", "", "",
                    "", "",
                    "Алёна", "person", "коллега", "", "", "", "0", "",
                ),
                row(
                    "2026-01-05", "00:00", "Мастерская", "Списание долга", "-300.00", "RUB",
                    "частичное списание", "", "", "", "", "", "", "",
                    "", "",
                    "Мастерская", "company", "", "1", "", "", "1", "",
                ),
                // Долговая операция: вся сумма минусом, комиссия пустая, атрибуты контрагента.
                row(
                    "2026-01-02", "03:04", "Карта", "Долг", "-500.00", "RUB",
                    "занял до зарплаты", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "",
                    "Алёна", "person", "коллега", "", "debt_lend", "2026-03-01", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `корректировки не выгружаются без выбранных долговых типов`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                tx("t1", TxType.INCOME, 150_000, "a1", "", millis("2026-01-02T03:04:00Z")),
            ),
            counterparties = listOf(counterparty("cp1", "Алёна")),
            debtAdjustments = listOf(
                adjustment("ad1", "cp1", DebtAdjustmentKind.WRITE_OFF, -30_000, "2026-01-05", countInStats = true),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME),
        )

        // Секция корректировок есть только когда выбран любой из долговых типов.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2026-01-02", "03:04", "Карта", "Без категории", "1500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `удалённые корректировки и корректировки без контрагента не выгружаются`() {
        val file = buildCsv(
            accounts = emptyList(),
            balances = balances,
            categories = emptyList(),
            transactions = emptyList(),
            counterparties = listOf(counterparty("cp1", "Алёна")),
            debtAdjustments = listOf(
                adjustment("ad1", "cp1", DebtAdjustmentKind.OPENING_BALANCE, 10_000, "2026-01-03"),
                adjustment("ad2", "cp1", DebtAdjustmentKind.WRITE_OFF, -30_000, "2026-01-05", deleted = true),
                adjustment("ad3", "cp9", DebtAdjustmentKind.WRITE_OFF, -30_000, "2026-01-06"),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.DEBT_LEND),
        )

        // Из трёх корректировок выжила одна: удалённая и сосланная на
        // отсутствующего контрагента строк файла не образуют.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-03", "00:00", "Алёна", "Начальный остаток долга", "100.00", "RUB",
                    "", "", "", "", "", "", "", "",
                    "", "",
                    "Алёна", "person", "", "", "", "", "0", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(0, file.transactionCount)
    }

    @Test
    fun `в сумму долговых не запекается комиссия`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 0, balanceId = "b1")),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                // Мусорный feeMinor у долговой: колонка комиссии для долгов не пишется.
                tx("t1", TxType.DEBT_BORROW, 20_000, "a1", "", millis("2026-01-02T03:04:00Z"), counterpartyId = "cp1", feeMinor = 1_500),
                tx("t2", TxType.DEBT_REPAY_OUT, 5_000, "a1", "", millis("2026-01-03T03:04:00Z"), counterpartyId = "cp1"),
                tx("t3", TxType.DEBT_REPAY_IN, 10_000, "a1", "", millis("2026-01-04T03:04:00Z"), counterpartyId = "cp1"),
            ),
            counterparties = listOf(counterparty("cp1", "Алёна")),
            debtAdjustments = emptyList(),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.DEBT_BORROW, TxType.DEBT_REPAY_OUT, TxType.DEBT_REPAY_IN),
        )

        // Взятый долг и полученное погашение — плюс, отправленное — минус; все
        // суммы полные: комиссия у долговых всегда нулевая и в сумму не запекается.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "03:04", "Карта", "Долг", "200.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "",
                    "Алёна", "person", "", "", "debt_borrow", "", "", "",
                ),
                row(
                    "2026-01-03", "03:04", "Карта", "Долг", "-50.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "",
                    "Алёна", "person", "", "", "debt_repay_out", "", "", "",
                ),
                row(
                    "2026-01-04", "03:04", "Карта", "Долг", "100.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "",
                    "Алёна", "person", "", "", "debt_repay_in", "", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(3, file.transactionCount)
    }

    @Test
    fun `без данных файл состоит из заголовка`() {
        val file = buildCsv(
            accounts = emptyList(),
            balances = emptyList(),
            categories = emptyList(),
            transactions = emptyList(),
            nowMillis = 0,
            zone = UTC,
            types = setOf(TxType.INCOME),
        )
        assertEquals("$EXTENDED_HEADER\r\n", file.text)
        assertEquals(0, file.transactionCount)
    }

    @Test
    fun `границы дат оставляют операции в диапазоне`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
            balances = balances,
            categories = listOf(category("c1", "Еда", TxType.EXPENSE)),
            transactions = listOf(
                tx("t0", TxType.EXPENSE, 1_000, "a1", "c1", millis("2025-12-31T23:59:00Z")),
                tx("t1", TxType.EXPENSE, 2_000, "a1", "c1", millis("2026-01-01T00:00:00Z")),
                tx("t2", TxType.EXPENSE, 4_000, "a1", "c1", millis("2026-01-31T23:00:00Z")),
                tx("t3", TxType.EXPENSE, 8_000, "a1", "c1", millis("2026-02-01T00:00:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE),
            fromMillis = millis("2026-01-01T00:00:00Z"),
            toMillisExclusive = millis("2026-02-01T00:00:00Z"),
        )

        // Начало входит, конец не входит; служебная строка датируется
        // ранней включённой операцией.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                "2026-01-01;00:00;Карта;Начальный остаток;500.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
                "2026-01-01;00:00;Карта;Еда;-20.00;RUB;;restaurant;orange;payments;blue;Основной;payments;blue$TAIL",
                "2026-01-31;23:00;Карта;Еда;-40.00;RUB;;restaurant;orange;payments;blue;Основной;payments;blue$TAIL",
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(2, file.transactionCount)
    }

    @Test
    fun `корректировки не подчиняются фильтрам дат и счетов`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
                account("a2", "Наличные", opening = 0, balanceId = "b1"),
            ),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                tx("t1", TxType.DEBT_LEND, 50_000, "a1", "", millis("2026-01-02T03:04:00Z"), counterpartyId = "cp1"),
                tx("t2", TxType.DEBT_LEND, 70_000, "a2", "", millis("2026-01-02T04:04:00Z"), counterpartyId = "cp2"),
            ),
            counterparties = listOf(
                counterparty("cp1", "Алёна"),
                counterparty("cp2", "Мастерская"),
            ),
            debtAdjustments = listOf(
                adjustment("ad1", "cp2", DebtAdjustmentKind.WRITE_OFF, -30_000, "2020-01-05", countInStats = true),
                adjustment("ad2", "cp1", DebtAdjustmentKind.OPENING_BALANCE, 10_000, "2030-01-03"),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.DEBT_LEND),
            fromMillis = millis("2026-01-01T00:00:00Z"),
            toMillisExclusive = millis("2026-01-31T00:00:00Z"),
            accountIds = setOf("a1"),
        )

        // Вне диапазона дат и вне выбранного счёта, но секция корректировок
        // выгружается целиком: это состояние контрагентов, а не поток.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                row(
                    "2026-01-02", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ),
                row(
                    "2030-01-03", "00:00", "Алёна", "Начальный остаток долга", "100.00", "RUB",
                    "", "", "", "", "", "", "", "",
                    "", "",
                    "Алёна", "person", "", "", "", "", "0", "",
                ),
                row(
                    "2020-01-05", "00:00", "Мастерская", "Списание долга", "-300.00", "RUB",
                    "", "", "", "", "", "", "", "",
                    "", "",
                    "Мастерская", "person", "", "", "", "", "1", "",
                ),
                row(
                    "2026-01-02", "03:04", "Карта", "Долг", "-500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "",
                    "Алёна", "person", "", "", "debt_lend", "", "", "",
                ),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `выбор счетов оставляет их операции и служебные строки`() {
        val file = buildCsv(
            accounts = listOf(
                account("a1", "Карта", opening = 50_000, balanceId = "b1"),
                account("a2", "Наличные", opening = -10_000, balanceId = "b1"),
            ),
            balances = balances,
            categories = listOf(category("c1", "Еда", TxType.EXPENSE)),
            transactions = listOf(
                tx("t1", TxType.EXPENSE, 25_050, "a1", "c1", millis("2026-01-05T22:30:00Z")),
                tx("t2", TxType.EXPENSE, 5_000, "a2", "c1", millis("2026-01-06T10:00:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE),
            accountIds = setOf("a1"),
        )

        // Наличные не выгружаются ни операциями, ни служебной строкой.
        assertEquals(
            listOf(
                EXTENDED_HEADER,
                "2026-01-05;00:00;Карта;Начальный остаток;500.00;RUB;;;;payments;blue;Основной;payments;blue$TAIL",
                "2026-01-05;22:30;Карта;Еда;-250.50;RUB;;restaurant;orange;payments;blue;Основной;payments;blue$TAIL",
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `пустой выбор счетов выгружает только заголовок`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
            balances = balances,
            categories = emptyList(),
            transactions = listOf(
                tx("t1", TxType.EXPENSE, 1_000, "a1", "c1", millis("2026-01-05T22:30:00Z")),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE),
            accountIds = emptySet(),
        )

        assertEquals("$EXTENDED_HEADER\r\n", file.text)
        assertEquals(0, file.transactionCount)
    }

    @Test
    fun `запятая как разделитель проходит в заголовок и экранируется в полях`() {
        val file = buildCsv(
            accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
            balances = balances,
            categories = listOf(category("c1", "Еда", TxType.EXPENSE)),
            transactions = listOf(
                tx("t1", TxType.EXPENSE, 25_050, "a1", "c1", millis("2026-01-05T22:30:00Z"), note = "Магазин, «ужин»"),
            ),
            nowMillis = millis("2026-02-01T00:00:00Z"),
            zone = UTC,
            types = setOf(TxType.INCOME, TxType.EXPENSE),
            delimiter = ',',
        )

        // Поле с запятой взято в кавычки, точка с запятой в нем безопасна.
        assertEquals(
            listOf(
                EXTENDED_HEADER.replace(';', ','),
                row(
                    "2026-01-05", "00:00", "Карта", "Начальный остаток", "500.00", "RUB",
                    "", "", "", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ).replace(';', ','),
                row(
                    "2026-01-05", "22:30", "Карта", "Еда", "-250.50", "RUB",
                    "\"Магазин, «ужин»\"", "restaurant", "orange", "payments", "blue", "Основной", "payments", "blue",
                    "", "", "", "", "", "", "", "", "", "",
                ).replace(';', ','),
                "",
            ).joinToString("\r\n"),
            file.text,
        )
        assertEquals(1, file.transactionCount)
    }

    @Test
    fun `экранирование учитывает текущий разделитель`() {
        assertEquals("\"a,b\"", escape("a,b", ','))
        assertEquals("a;b", escape("a;b", ','))
        assertEquals("\"a;b\"", escape("a;b"))
        assertEquals("a,b", escape("a,b"))
    }

    @Test
    fun `сумма пишется с точкой и двумя знаками`() {
        assertEquals("0.00", formatAmount(0))
        assertEquals("0.05", formatAmount(5))
        assertEquals("1.00", formatAmount(100))
        assertEquals("1234.56", formatAmount(123_456))
        assertEquals("-100.10", formatAmount(-10_010))
    }

    @Test
    fun `экранируются разделитель кавычки и переводы строк`() {
        assertEquals("просто", escape("просто"))
        assertEquals("\"a;b\"", escape("a;b"))
        assertEquals("\"say \"\"hi\"\"\"", escape("say \"hi\""))
        assertEquals("\"строка\nс переносом\"", escape("строка\nс переносом"))
        assertEquals("\"a;\r\nb\"", escape("a;\r\nb"))
    }

    @Test
    fun `поля с внешними пробелами берутся в кавычки`() {
        // Парсер читает кавыченное поле дословно: пробелы по краям не потерять.
        assertEquals("\" пробелы \"", escape(" пробелы "))
        assertEquals("без пробелов", escape("без пробелов"))
        // Пустое поле без спецсимволов и без краёв — без кавычек.
        assertEquals("", escape(""))
    }

    private fun account(
        id: String,
        name: String,
        opening: Long,
        balanceId: String,
        iconKey: String = "payments",
        colorKey: String = "blue",
        deleted: Boolean = false,
    ) = AccountEntity(
        id = id,
        name = name,
        iconKey = iconKey,
        colorKey = colorKey,
        openingBalanceMinor = opening,
        currencyCode = "RUB",
        balanceId = balanceId,
        deleted = deleted,
        updatedAt = 0,
    )

    private fun balance(
        id: String,
        name: String,
        currency: String,
        iconKey: String = "payments",
        colorKey: String = "blue",
    ) = BalanceEntity(
        id = id,
        name = name,
        currencyCode = currency,
        iconKey = iconKey,
        colorKey = colorKey,
        updatedAt = 0,
    )

    private fun category(
        id: String,
        name: String,
        type: TxType,
        iconKey: String = "restaurant",
        colorKey: String = "orange",
        deleted: Boolean = false,
    ) = CategoryEntity(
        id = id,
        name = name,
        iconKey = iconKey,
        colorKey = colorKey,
        type = type.wire,
        deleted = deleted,
        updatedAt = 0,
    )

    private fun counterparty(
        id: String,
        name: String,
        type: String = "person",
        note: String = "",
        archived: Boolean = false,
    ) = CounterpartyEntity(
        id = id,
        name = name,
        type = type,
        note = note,
        archived = archived,
        updatedAt = 0,
    )

    private fun adjustment(
        id: String,
        counterpartyId: String,
        kind: DebtAdjustmentKind,
        amountMinor: Long,
        date: String,
        note: String = "",
        countInStats: Boolean = false,
        deleted: Boolean = false,
    ) = DebtAdjustmentEntity(
        id = id,
        counterpartyId = counterpartyId,
        kind = kind.wire,
        amountMinor = amountMinor,
        currencyCode = "RUB",
        date = millis("${date}T00:00:00Z"),
        note = note,
        countInStats = countInStats,
        deleted = deleted,
        updatedAt = 0,
    )

    private fun tx(
        id: String,
        type: TxType,
        amountMinor: Long,
        accountId: String,
        categoryId: String,
        date: Long,
        note: String = "",
        deleted: Boolean = false,
        linkedId: String = "",
        counterpartyAccountId: String = "",
        counterpartyId: String = "",
        feeMinor: Long = 0L,
        dueDate: Long? = null,
    ) = TransactionEntity(
        id = id,
        type = type.wire,
        amountMinor = amountMinor,
        accountId = accountId,
        categoryId = categoryId,
        date = date,
        note = note,
        linkedId = linkedId,
        counterpartyAccountId = counterpartyAccountId,
        counterpartyId = counterpartyId,
        feeMinor = feeMinor,
        dueDate = dueDate,
        deleted = deleted,
        updatedAt = 0,
    )
}
