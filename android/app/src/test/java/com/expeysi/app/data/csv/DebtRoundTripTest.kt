package com.expeysi.app.data.csv

import com.expeysi.app.data.csv.CsvFormat.EXTENDED_HEADER
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.data.importer.AccountKey
import com.expeysi.app.data.importer.BudgetCsvParser
import com.expeysi.app.data.importer.BudgetImportError
import com.expeysi.app.data.importer.BudgetImportException
import com.expeysi.app.data.importer.BudgetTransaction
import com.expeysi.app.data.importer.accountNets
import com.expeysi.app.data.importer.debtAdjustmentsOf
import com.expeysi.app.data.importer.debtTransactionsOf
import com.expeysi.app.data.importer.normalizeCounterpartyName
import com.expeysi.app.data.importer.resolveAccounts
import com.expeysi.app.data.importer.resolveBalances
import com.expeysi.app.data.importer.resolveCounterparties
import com.expeysi.app.data.importer.splitOpeningRows
import com.expeysi.app.domain.CounterpartyType
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val UTC: ZoneId = ZoneId.of("UTC")

private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilli()

/** Настенная дата: зоны экспорта и теста могут различаться, даты сверяем по стене. */
private fun wallDate(millis: Long): String = DateTimeFormatter.ISO_LOCAL_DATE.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/**
 * Полный цикл долговых данных файла: экспорт строит CSV, парсер и резолверы
 * импорта читают его; реконструкция возвращает настоящие долговые операции,
 * корректировки и контрагентов — round-trip не теряет тип, сумму, срок,
 * заметку, атрибуты контрагента и отчётность списаний. Колонка «Цель
 * погашения» справочная: файл с заполненной целью импорт читает, но
 * привязку не восстанавливает — записи всегда создаются со свежими id.
 */
class DebtRoundTripTest {

    private val parser = BudgetCsvParser()

    @Test
    fun `долговые операции проходят round trip с видом контрагентом и сроком`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна", type = "company", note = "партнёр")),
            transactions = listOf(
                debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z", dueDate = "2026-03-01", note = "выдан долг"),
                debtTx("t2", TxType.DEBT_BORROW, 30_000, "2026-01-03T03:04:00Z"),
                debtTx("t3", TxType.DEBT_REPAY_IN, 10_000, "2026-01-04T03:04:00Z", note = "частичное"),
                debtTx("t4", TxType.DEBT_REPAY_OUT, 20_000, "2026-01-05T03:04:00Z"),
            ),
        )

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        // Строки долговых операций опознаются категорией «Долг» и «Видом долга»;
        // корректирующих маркеров в файле нет.
        assertTrue(opening.isEmpty())
        assertEquals(0, debtMarkers.size)
        assertEquals(4, operations.size)
        assertEquals(4, operations.count { it.categoryName == CsvFormat.DEBT_ROW_CATEGORY })
        assertEquals(
            setOf(TxType.DEBT_LEND, TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN, TxType.DEBT_REPAY_OUT),
            operations.mapNotNull { it.debtKind }.toSet(),
        )
        assertEquals(4, operations.count { it.countInStats == null })
        val lend = operations.first { it.debtKind == TxType.DEBT_LEND }
        assertEquals(50_000L, lend.amountMinor)
        assertEquals("Алёна", lend.counterpartyName)
        assertEquals("company", lend.counterpartyType)
        assertEquals("2026-03-01", wallDate(lend.dueDate!!))
        assertEquals("выдан долг", lend.note)

        // Реконструкция: настоящие долговые операции со свежими id; суммы без
        // знака (направление денег уже в виде долга), счёт и контрагент взяты
        // из той же загрузки.
        val counterparties = resolveCounterparties(parsed, nowMillis = 2)
        val counterpartyIdByName = counterparties.mapValues { it.value.id }
        val accountsResolved = accountsOf(parsed, opening)
        val debtEntities = debtTransactionsOf(operations, accountsResolved, counterpartyIdByName, nowMillis = 3)

        assertEquals(4, debtEntities.size)
        assertEquals(
            listOf("debt_borrow", "debt_lend", "debt_repay_in", "debt_repay_out"),
            debtEntities.map { it.type }.sorted(),
        )
        val lent = debtEntities.first { TxType.fromWire(it.type) == TxType.DEBT_LEND }
        assertEquals(50_000L, lent.amountMinor)
        assertEquals("Карта", accountsResolved.entries.first { it.value.id == lent.accountId }.key.name)
        assertEquals(counterpartyIdByName.getValue(normalizeCounterpartyName("Алёна")), lent.counterpartyId)
        // У долговых операций категории нет.
        assertEquals("", lent.categoryId)
        assertEquals("2026-03-01", wallDate(lent.dueDate!!))
        assertEquals("выдан долг", lent.note)
        assertEquals(3L, lent.updatedAt)

        // Контрагент файла — компания с заметкой, не физлицо по умолчанию.
        assertEquals(
            CounterpartyType.COMPANY,
            CounterpartyType.fromWire(counterparties.getValue(normalizeCounterpartyName("Алёна")).type),
        )
    }

    @Test
    fun `корректировки проходят round trip со знаком валютой и отчетностью`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна", note = "старые долги")),
            adjustments = listOf(
                adjustment("ad1", "cp1", DebtAdjustmentKind.OPENING_BALANCE, 15_000, "2026-01-10", note = "начало учета"),
                adjustment("ad2", "cp1", DebtAdjustmentKind.WRITE_OFF, -20_000, "2026-01-15", countInStats = false),
                adjustment("ad3", "cp1", DebtAdjustmentKind.WRITE_OFF, -30_000, "2026-01-20", note = "простили", countInStats = true, currency = "VND"),
            ),
            transactions = listOf(
                // Обычный расход нужен для нетто: маркеры корректировок в него
                // не должны попадать.
                plainTx("t9", TxType.EXPENSE, 5_000, "2026-01-06T03:04:00Z"),
            ),
        )

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        // Маркеры не попадают в операции и в нетто счетов: имя их «счета» —
        // контрагент, который счётом не является.
        assertTrue(opening.isEmpty())
        assertEquals(3, debtMarkers.size)
        assertEquals(1, operations.size)
        val nets = accountNets(parsed)
        assertEquals(mapOf(AccountKey("Карта", "RUB", "Основной") to -5_000L), nets)

        // Суммы маркеров знаковые, как их хранит база: остаток плюс, списания минус.
        assertEquals(15_000L, debtMarkers.first { CsvFormat.debtAdjustmentKind(it.categoryName) == DebtAdjustmentKind.OPENING_BALANCE }.amountMinor)
        assertTrue(debtMarkers.all { it.accountName == "Алёна" })

        val counterparties = resolveCounterparties(parsed, nowMillis = 2)
        val counterpartyIdByName = counterparties.mapValues { it.value.id }
        val adjustments = debtAdjustmentsOf(debtMarkers, counterpartyIdByName, nowMillis = 3)

        assertEquals(3, adjustments.size)
        val openingAdjustment = adjustments.first { it.kind == DebtAdjustmentKind.OPENING_BALANCE.wire }
        assertEquals(15_000L, openingAdjustment.amountMinor)
        assertEquals("RUB", openingAdjustment.currencyCode)
        assertEquals("начало учета", openingAdjustment.note)
        // У начального остатка отчётность всегда выключена.
        assertEquals(false, openingAdjustment.countInStats)
        val forgiven = adjustments.first { it.amountMinor == -30_000L }
        assertEquals("write_off", forgiven.kind)
        assertEquals("VND", forgiven.currencyCode)
        assertEquals("простили", forgiven.note)
        assertEquals(true, forgiven.countInStats)
        // Явно выключенное списание («0») не подменяется умолчанием.
        assertEquals(false, adjustments.first { it.amountMinor == -20_000L }.countInStats)
        assertEquals(
            counterpartyIdByName.getValue(normalizeCounterpartyName("Алёна")),
            openingAdjustment.counterpartyId,
        )
        assertEquals(3L, adjustments.first { it.amountMinor == 15_000L }.updatedAt)
    }

    @Test
    fun `атрибуты контрагента переживают файл со свежим идентификатором`() {
        val name = "Иванов и Ко"
        val file = debtFile(
            counterparties = listOf(cp("cp1", name, type = "company", note = "инн известен", archived = true)),
            transactions = listOf(debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z")),
        )

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))

        // Колонки контрагента у строк: операция несёт все его атрибуты.
        val lend = parsed.single { it.debtKind == TxType.DEBT_LEND }
        assertEquals(name, lend.counterpartyName)
        assertEquals("company", lend.counterpartyType)
        assertEquals("инн известен", lend.counterpartyNote)
        assertEquals(true, lend.counterpartyArchived)

        val counterparty = resolveCounterparties(parsed, nowMillis = 9).getValue(normalizeCounterpartyName(name))
        // Имя как в файле, тип по wire, архив вернулся, id свежий.
        assertEquals(name, counterparty.name)
        assertEquals(CounterpartyType.COMPANY.wire, counterparty.type)
        assertEquals("инн известен", counterparty.note)
        assertEquals(true, counterparty.archived)
        assertEquals(false, counterparty.deleted)
        assertEquals(9L, counterparty.updatedAt)
        assertNotEquals("cp1", counterparty.id)
    }

    @Test
    fun `контрагенты группируются по имени без пробелов и регистра`() {
        val items = listOf(
            // Первая группа задаёт имя и атрибуты сущности; дубликаты той же
            // группы (пробелы, регистр, маркерная строка) не создают новых.
            debtOp(counterpartyName = "Алёна", type = "company", note = "атрибуты первой строки"),
            debtOp(counterpartyName = "  алёна ", type = "person", note = "лишняя строка"),
            markerRow(accountName = "Алёна"),
        )

        val first = resolveCounterparties(items, nowMillis = 7)
        assertEquals(1, first.size)
        val merged = first.values.single()
        assertEquals("Алёна", merged.name)
        assertEquals(CounterpartyType.COMPANY.wire, merged.type)
        assertEquals("атрибуты первой строки", merged.note)
        assertEquals(7L, merged.updatedAt)

        // Повторный импорт того же файла создаёт независимую копию с новым id.
        val second = resolveCounterparties(items, nowMillis = 8)
        assertEquals(1, second.size)
        assertNotEquals(merged.id, second.values.single().id)
    }

    @Test
    fun `неопознанный тип контрагента остается физлицом`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна")),
            transactions = listOf(debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z")),
        ).replace("person", "alien")

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))

        // Невалидный wire не разобрался: контрагент — физлицо по умолчанию.
        val counterparty = resolveCounterparties(parsed, nowMillis = 0).getValue(normalizeCounterpartyName("Алёна"))
        assertEquals(CounterpartyType.PERSON.wire, counterparty.type)
    }

    @Test
    fun `файл без вида долга оставляет долговые строки обычными операциями`() {
        // Файл старой версии: «Контрагент» есть, долговых колонок нет.
        val header = EXTENDED_HEADER.removeSuffix(
            ";${CsvFormat.DEBT_KIND_COLUMN};${CsvFormat.DUE_DATE_COLUMN};" +
                "${CsvFormat.COUNT_IN_STATS_COLUMN};${CsvFormat.DEBT_TARGET_COLUMN}",
        )
        val text = header + "\r\n" +
            "2026-01-02;03:04;Карта;Долг;-500.00;RUB;до зарплаты;;;;payments;blue;Основной;payments;blue;;Алёна;person;коллега;;\r\n"
        val parsed = parser.parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        assertTrue(opening.isEmpty())
        assertEquals(0, debtMarkers.size)
        // Строка остаётся обычной операцией категории «Долг» с контрагентом
        // в колонках; реконструировать её не из чего.
        assertEquals(1, operations.size)
        assertNull(operations.single().debtKind)
        assertEquals(CsvFormat.DEBT_ROW_CATEGORY, operations.single().categoryName)
        assertEquals("Алёна", operations.single().counterpartyName)
        assertEquals(emptyList<TransactionEntity>(), debtTransactionsOf(operations, emptyMap(), emptyMap(), nowMillis = 0))
    }

    @Test
    fun `невалидный вид долга вырождает в обычную операцию`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна")),
            transactions = listOf(debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z")),
        ).replace("debt_lend", "handout")

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        assertTrue(opening.isEmpty())
        assertEquals(0, debtMarkers.size)
        assertEquals(1, operations.size)
        assertNull(operations.single().debtKind)
        assertEquals(CsvFormat.DEBT_ROW_CATEGORY, operations.single().categoryName)
        // Атрибуты контрагента при деградации остаются в колонках строки.
        assertEquals("Алёна", operations.single().counterpartyName)
    }

    @Test
    fun `маркерная строка без имени контрагента отклоняется файлом`() {
        val broken =
            EXTENDED_HEADER + "\r\n" + "2026-01-02;00:00;;Начальный остаток долга;100.00;RUB;\r\n"
        val error = assertThrows(BudgetImportException::class.java) {
            parser.parse(ByteArrayInputStream(broken.toByteArray(Charsets.UTF_8)))
        }

        // Пустое имя в «Названии счета» маркерной строки — та же построчная
        // ошибка, что и у обычных операций; корректировки без контрагента нет.
        assertEquals(BudgetImportError.EMPTY_ACCOUNT, error.reason)
        assertEquals(2, error.line)
    }

    @Test
    fun `старый формат файла восстанавливает корректировки умолчаниями`() {
        // Файл старого формата без долговых колонок: маркеры опознаются
        // по именам категорий, отчётность списаний — по виду корректировки.
        val text = CsvFormat.HEADER + "\n" +
            "2026-01-10;00:00;Алёна;Начальный остаток долга;100.00;RUB;старые долги\n" +
            "2026-01-20;00:00;Алёна;Списание долга;-30.00;RUB;\n"
        val parsed = parser.parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        assertTrue(opening.isEmpty())
        assertEquals(0, operations.size)
        assertEquals(2, debtMarkers.size)

        val counterpartyIdByName = resolveCounterparties(parsed, nowMillis = 1).mapValues { it.value.id }
        val adjustments = debtAdjustmentsOf(debtMarkers, counterpartyIdByName, nowMillis = 2)

        assertEquals(2, adjustments.size)
        val openingAdjustment = adjustments.first { it.kind == DebtAdjustmentKind.OPENING_BALANCE.wire }
        assertEquals(10_000L, openingAdjustment.amountMinor)
        assertEquals("старые долги", openingAdjustment.note)
        assertEquals(false, openingAdjustment.countInStats)
        val writeOff = adjustments.first { it.kind == DebtAdjustmentKind.WRITE_OFF.wire }
        // Сумма восстанавливается по знаку строки: минус файла — минус базы;
        // умолчание отчётности у списания — «в отчётах».
        assertEquals(-3_000L, writeOff.amountMinor)
        assertEquals(true, writeOff.countInStats)
    }

    @Test
    fun `повторный импорт создает независимые копии контрагента корректировки и долга`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна", note = "старые долги")),
            adjustments = listOf(adjustment("ad1", "cp1", DebtAdjustmentKind.OPENING_BALANCE, 15_000, "2026-01-10")),
            transactions = listOf(debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z")),
        )
        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)

        fun idsOf(now: Long): Triple<String, String, String> {
            val counterparties = resolveCounterparties(parsed, nowMillis = now)
            val counterpartyIdByName = counterparties.mapValues { it.value.id }
            val accountsResolved = accountsOf(parsed, opening)
            val adjustments = debtAdjustmentsOf(debtMarkers, counterpartyIdByName, nowMillis = now)
            val debts = debtTransactionsOf(operations, accountsResolved, counterpartyIdByName, nowMillis = now)
            return Triple(counterparties.values.single().id, adjustments.single().id, debts.single().id)
        }

        val first = idsOf(100)
        val second = idsOf(200)

        // И аддитивность, и свежие UUID: одна загрузка не переиспользует
        // сущности другой, повторный импорт файла расширяет историю, а не
        // перезаписывает её.
        assertNotEquals(first.first, second.first)
        assertNotEquals(first.second, second.second)
        assertNotEquals(first.third, second.third)
    }

    @Test
    fun `имя контрагента со спецсимволами и заметка с пробелами переживают файл`() {
        val name = "Ромашка, «Плюс»\nи кавычка \"двойная\""
        val paddedNote = " с краями "
        val file = debtFile(
            counterparties = listOf(cp("cp1", name, note = paddedNote)),
            transactions = listOf(
                debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z", note = paddedNote),
            ),
        )

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (_, debtMarkers, operations) = splitOpeningRows(parsed)

        assertTrue(openingOf(parsed).isEmpty())
        assertEquals(0, debtMarkers.size)
        assertEquals(1, operations.size)
        val lend = operations.single()
        // Кавыченное поле читается дословно: запятые, перенос строки, кавычки,
        // внешние пробелы — и в имени контрагента, и в его заметке сохранились.
        assertEquals(name, lend.counterpartyName)
        assertEquals(paddedNote, lend.counterpartyNote)

        val counterparty = resolveCounterparties(parsed, nowMillis = 0).getValue(normalizeCounterpartyName(name))
        assertEquals(name, counterparty.name)
        assertEquals(paddedNote, counterparty.note)
    }

    @Test
    fun `колонка комиссии у долговых не пишется и не читается`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна")),
            transactions = listOf(
                // Мусорный feeMinor в базе: колонка комиссии у долговых пустая.
                debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z", feeMinor = 1_500),
            ),
        )

        // В сумме долг написан целиком, без вычитания комиссии: в строке
        // «Карта;Долг» нет суммы комиссии.
        val debtLine = file.split("\r\n").single { it.contains("Карта;Долг") }
        assertTrue(!debtLine.contains("15.00"))

        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val lend = parsed.single { it.debtKind == TxType.DEBT_LEND }
        assertEquals(0L, lend.feeMinor)
        assertEquals(50_000L, lend.amountMinor)
    }

    @Test
    fun `цель погашения пишется в файл и не восстанавливается привязкой`() {
        val file = debtFile(
            counterparties = listOf(cp("cp1", "Алёна")),
            transactions = listOf(
                debtTx("t1", TxType.DEBT_LEND, 50_000, "2026-01-02T03:04:00Z"),
                debtTx("t2", TxType.DEBT_REPAY_IN, 10_000, "2026-01-04T03:04:00Z", debtTargetId = "t1"),
            ),
        )

        // Цель — id целевой операции в последней колонке строки погашения;
        // у целевой выдачи колонка пустая.
        val repayLine = file.split("\r\n").single { ";debt_repay_in;" in it }
        assertTrue(repayLine.endsWith(";debt_repay_in;;;t1"))
        val lendLine = file.split("\r\n").single { ";debt_lend;" in it }
        assertTrue(lendLine.endsWith(";debt_lend;;;"))

        // Импорт читает строку с целью, но привязку не восстанавливает:
        // записи создаются со свежими id, цель осталась только в файле.
        val parsed = parser.parse(ByteArrayInputStream(file.toByteArray(Charsets.UTF_8)))
        val (opening, debtMarkers, operations) = splitOpeningRows(parsed)
        assertTrue(opening.isEmpty())
        assertEquals(0, debtMarkers.size)
        assertEquals(2, operations.size)

        val counterparties = resolveCounterparties(parsed, nowMillis = 2)
        val counterpartyIdByName = counterparties.mapValues { it.value.id }
        val accountsResolved = accountsOf(parsed, opening)
        val debtEntities = debtTransactionsOf(operations, accountsResolved, counterpartyIdByName, nowMillis = 3)
        assertEquals(2, debtEntities.size)
        assertTrue(debtEntities.all { it.debtTargetId == null })
    }

    /** Файл с одним счётом «Карта» и балансом «Основной»; служебная строка остатка срезана. */
    private fun debtFile(
        counterparties: List<CounterpartyEntity> = emptyList(),
        adjustments: List<DebtAdjustmentEntity> = emptyList(),
        transactions: List<TransactionEntity> = emptyList(),
    ): String = buildCsv(
        accounts = listOf(account("a1", "Карта", opening = 50_000, balanceId = "b1")),
        balances = listOf(balance("b1", "Основной", "RUB")),
        categories = emptyList(),
        transactions = transactions,
        counterparties = counterparties,
        debtAdjustments = adjustments,
        nowMillis = millis("2026-02-01T00:00:00Z"),
        zone = UTC,
        types = setOf(TxType.INCOME, TxType.EXPENSE, TxType.DEBT_LEND, TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN, TxType.DEBT_REPAY_OUT),
    )
        .text
        .split("\r\n")
        .filterNot { it.contains("Начальный остаток;") }
        .joinToString("\r\n") + "\r\n"

    /** Резолверы импорта требуют строки без маркеров корректировок: как в [BudgetCsvParser] файле. */
    private fun accountsOf(
        parsed: List<BudgetTransaction>,
        opening: Map<AccountKey, Long>,
    ): Map<AccountKey, AccountEntity> {
        val withoutDebtMarkers = parsed.filterNot { CsvFormat.debtAdjustmentKind(it.categoryName) != null }
        val balanceByKey = resolveBalances(withoutDebtMarkers, takenNames = emptySet(), nowMillis = 1)
        return resolveAccounts(withoutDebtMarkers, balanceByKey, openingByKey = opening, nowMillis = 1)
    }

    /** Открытие тестового маркерного файла без служебных строк: пустая карта остатков. */
    private fun openingOf(parsed: List<BudgetTransaction>) = splitOpeningRows(parsed).first

    /** Долговая операция счёта a1 без категории; контрагент задаётся id сущности. */
    private fun debtTx(
        id: String,
        type: TxType,
        amountMinor: Long,
        date: String,
        counterpartyId: String = "cp1",
        note: String = "",
        dueDate: String? = null,
        feeMinor: Long = 0L,
        debtTargetId: String? = null,
    ) = TransactionEntity(
        id = id,
        type = type.wire,
        amountMinor = amountMinor,
        accountId = "a1",
        categoryId = "",
        date = millis(date),
        note = note,
        counterpartyId = counterpartyId,
        dueDate = dueDate?.let { millis("${it}T00:00:00Z") },
        feeMinor = feeMinor,
        debtTargetId = debtTargetId,
        updatedAt = 0,
    )

    /** Обычная операция той же загрузки: контрагента и категории не имеет. */
    private fun plainTx(id: String, type: TxType, amountMinor: Long, date: String) = TransactionEntity(
        id = id,
        type = type.wire,
        amountMinor = amountMinor,
        accountId = "a1",
        categoryId = "",
        date = millis(date),
        updatedAt = 0,
    )

    /** Разобранная долговая операция с атрибутами контрагента; для группировки. */
    private fun debtOp(counterpartyName: String, type: String, note: String) = BudgetTransaction(
        accountName = "Карта",
        categoryName = CsvFormat.DEBT_ROW_CATEGORY,
        type = TxType.DEBT_LEND,
        amountMinor = 100L,
        currencyCode = "RUB",
        date = 0,
        note = "",
        counterpartyName = counterpartyName,
        counterpartyType = type,
        counterpartyNote = note,
    )

    /** Маркерная строка корректировки: контрагент живёт в «Названии счета». */
    private fun markerRow(accountName: String) = BudgetTransaction(
        accountName = accountName,
        categoryName = CsvFormat.DEBT_OPENING_ROW_CATEGORY,
        type = TxType.INCOME,
        amountMinor = 100L,
        currencyCode = "RUB",
        date = 0,
        note = "",
    )

    private fun account(id: String, name: String, opening: Long, balanceId: String) = AccountEntity(
        id = id,
        name = name,
        iconKey = "payments",
        colorKey = "blue",
        openingBalanceMinor = opening,
        currencyCode = "RUB",
        balanceId = balanceId,
        updatedAt = 0,
    )

    private fun balance(id: String, name: String, currency: String) = BalanceEntity(
        id = id,
        name = name,
        currencyCode = currency,
        iconKey = "payments",
        colorKey = "blue",
        updatedAt = 0,
    )

    private fun cp(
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
        deleted = false,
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
        currency: String = "RUB",
    ) = DebtAdjustmentEntity(
        id = id,
        counterpartyId = counterpartyId,
        kind = kind.wire,
        amountMinor = amountMinor,
        currencyCode = currency,
        date = millis("${date}T00:00:00Z"),
        note = note,
        countInStats = countInStats,
        deleted = false,
        updatedAt = 0,
    )
}
