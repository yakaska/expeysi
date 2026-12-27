package main

import (
	"bytes"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

const syntheticHeader = "Дата;Время;Название счета;Категория;Сумма;Валюта;Комментарий;Иконка категории;Цвет категории;Иконка счета;Цвет счета;Название баланса;Иконка баланса;Цвет баланса;Связка перевода;Комиссия"

func syntheticCSV() string {
	rows := []string{
		syntheticHeader,
		"2026-01-01;00:00;Наличные;Начальный остаток;20000.00;RUB;;;;payments;red;Основной;wallet;blue;;",
		"2026-01-01;00:00;USD кошелёк;Начальный остаток;100.00;USD;;;;savings;green;Доллары;attach_money;green;;",
		"2026-01-01;00:00;Наличные;Начальный остаток;500.00;RUB;;;;payments;amber;Отпуск;flight;teal;;",
		`2026-01-02;10:30;Наличные;Еда;-150.25;RUB;"Завтрак; ""кафе""
вторая строка";restaurant;orange;payments;red;Основной;wallet;blue;;`,
		"2026-01-03;11:00;Наличные;Зарплата;1000.00;RUB;;work;green;payments;red;Основной;wallet;blue;;",
		"2026-01-03;11:05;Наличные;Подарки;-50.00;RUB;;card_giftcard;pink;payments;red;Основной;wallet;blue;;",
		"2026-01-03;11:06;Наличные;Подарки;25.00;RUB;;card_giftcard;pink;payments;red;Основной;wallet;blue;;",
		"2026-01-04;12:00;Карта;Еда;-100.00;RUB;;restaurant;orange;credit_card;blue;Основной;wallet;blue;;",
		"2026-01-05;09:00;USD кошелёк;Зарплата;10.00;USD;;work;green;savings;green;Доллары;attach_money;green;;",
		"2026-01-06;13:15;Наличные;Перевод;-9000.00;RUB;Перевод в USD;swap_horiz;default;payments;red;Основной;wallet;blue;link-cross;100.00",
		"2026-01-06;13:15;USD кошелёк;Перевод;100.00;USD;Перевод в USD;swap_horiz;default;savings;green;Доллары;attach_money;green;link-cross;",
		"2026-01-07;15:00;Наличные;Перевод;-5000.00;RUB;На карту;swap_horiz;default;payments;red;Основной;wallet;blue;link-same;50.00",
		"2026-01-07;15:00;Карта;Перевод;5000.00;RUB;На карту;swap_horiz;default;credit_card;blue;Основной;wallet;blue;link-same;",
	}
	return strings.Join(rows, "\r\n") + "\r\n"
}

func sequentialIDs() func() string {
	n := 0
	return func() string {
		n++
		return fmt.Sprintf("00000000-0000-4000-8000-%012x", n)
	}
}

func convertSynthetic(t *testing.T) *Converted {
	t.Helper()
	parsed, err := ParseCSV(append([]byte{0xEF, 0xBB, 0xBF}, []byte(syntheticCSV())...))
	if err != nil {
		t.Fatalf("ParseCSV: %v", err)
	}
	converted, err := Convert(parsed.Rows, ConvertOptions{
		Now:   time.UnixMilli(1_800_000_000_000),
		Zone:  time.FixedZone("UTC+7", 7*3600),
		NewID: sequentialIDs(),
	})
	if err != nil {
		t.Fatalf("Convert: %v", err)
	}
	return converted
}

func TestEncodeJSONMatchesKotlinx(t *testing.T) {
	var input strings.Builder
	for r := rune(0); r <= 0x1f; r++ {
		input.WriteRune(r)
	}
	input.WriteString("\u007f\u0080\u2028\u2029<&>/'`")

	var expected strings.Builder
	expected.WriteByte('"')
	for r := rune(0); r <= 0x1f; r++ {
		switch r {
		case '\b':
			expected.WriteString(`\b`)
		case '\t':
			expected.WriteString(`\t`)
		case '\n':
			expected.WriteString(`\n`)
		case '\f':
			expected.WriteString(`\f`)
		case '\r':
			expected.WriteString(`\r`)
		default:
			fmt.Fprintf(&expected, `\u%04x`, r)
		}
	}
	expected.WriteString("\u007f\u0080\u2028\u2029<&>/'`")
	expected.WriteByte('"')

	got, err := encodeJSON(input.String())
	if err != nil {
		t.Fatal(err)
	}
	if string(got) != expected.String() {
		t.Fatalf("JSON не совпадает с kotlinx.serialization\ngot:  %q\nwant: %q", got, expected.String())
	}
}

func TestParseScaled(t *testing.T) {
	for _, tc := range []struct {
		text string
		want int64
		ok   bool
	}{
		{"179821.00", 1_798_210_000, true},
		{"-8000000.00", -80_000_000_000, true},
		{"0,0001", 1, true},
		{"10.50", 105_000, true},
		{"90.1234", 901_234, true},
		{"0.00001", 0, false},
		{"abc", 0, false},
		{"1e3", 0, false},
		{"1.23000", 12_300, true},
		{"-0.00", 0, true},
	} {
		got, err := parseScaled(tc.text)
		if (err == nil) != tc.ok {
			t.Errorf("parseScaled(%q) error=%v, want ok=%v", tc.text, err, tc.ok)
			continue
		}
		if err == nil && got != tc.want {
			t.Errorf("parseScaled(%q)=%d, want %d", tc.text, got, tc.want)
		}
	}
}

func TestParseCSVQuotedBOMAndComma(t *testing.T) {
	data := append([]byte{0xEF, 0xBB, 0xBF}, []byte(syntheticCSV())...)
	parsed, err := ParseCSV(data)
	if err != nil {
		t.Fatal(err)
	}
	if parsed.Delimiter != ';' {
		t.Fatalf("delimiter=%q", parsed.Delimiter)
	}
	if len(parsed.Rows) != 13 {
		t.Fatalf("rows=%d, want 13", len(parsed.Rows))
	}
	if got := parsed.Rows[3].Note; got != "Завтрак; \"кафе\"\nвторая строка" {
		t.Fatalf("note=%q", got)
	}

	comma := "Дата,Время,Название счета,Категория,Сумма,Валюта,Комментарий\r\n" +
		"2026-01-01,00:00,Наличные,Начальный остаток,1.00,RUB,\r\n"
	parsedComma, err := ParseCSV([]byte(comma))
	if err != nil {
		t.Fatal(err)
	}
	if parsedComma.Delimiter != ',' || len(parsedComma.Rows) != 1 {
		t.Fatalf("comma parse: delimiter=%q rows=%d", parsedComma.Delimiter, len(parsedComma.Rows))
	}
}

func TestConvertFinancialShapesAndStyles(t *testing.T) {
	converted := convertSynthetic(t)
	s := converted.Summary
	if s.Accounts != 4 || s.Balances != 3 || s.RenamedAccounts != 2 {
		t.Fatalf("accounts summary: %+v", s)
	}
	if s.UserCategories != 4 || s.Categories != 7 {
		t.Fatalf("categories summary: %+v", s)
	}
	if s.Events != 11 || s.Openings != 3 || s.Incomes != 3 || s.Expenses != 3 || s.Transfers != 2 {
		t.Fatalf("events summary: %+v", s)
	}
	if converted.Book.Name != "Семейные финансы" || converted.Book.IconKey != "wallet" || converted.Book.ColorKey != "orange" {
		t.Fatalf("book=%+v", converted.Book)
	}
	accounts := map[string]Account{}
	for _, a := range converted.Accounts {
		accounts[a.Name] = a
	}
	for name, want := range map[string][2]string{
		"Наличные (Основной)": {"payments", "red"},
		"Карта":               {"credit_card", "blue"},
		"USD кошелёк":         {"savings", "green"},
		"Наличные (Отпуск)":   {"payments", "amber"},
	} {
		a, ok := accounts[name]
		if !ok {
			t.Fatalf("нет счёта %q: %+v", name, accounts)
		}
		if a.IconKey != want[0] || a.ColorKey != want[1] {
			t.Fatalf("оформление %q: %q/%q, want %q/%q", name, a.IconKey, a.ColorKey, want[0], want[1])
		}
	}
	cats := map[string]Category{}
	for _, c := range converted.Categories {
		cats[c.Name+"/"+c.Direction+"/"+c.Role] = c
	}
	if c := cats["Еда/EXPENSE/NONE"]; c.IconKey != "restaurant" || c.ColorKey != "orange" {
		t.Fatalf("Еда style=%+v", c)
	}
	if c := cats["Подарки/EXPENSE/NONE"]; c.IconKey != "card_giftcard" || c.ColorKey != "pink" {
		t.Fatalf("Подарки expense=%+v", c)
	}
	if c := cats["Подарки/INCOME/NONE"]; c.IconKey != "card_giftcard" || c.ColorKey != "pink" {
		t.Fatalf("Подарки income=%+v", c)
	}
	if c := cats["Комиссии/EXPENSE/TRANSFER_FEE"]; c.IconKey != "swap_horiz" || c.Archived {
		t.Fatalf("fee category=%+v", c)
	}
	for role, direction := range map[string]string{
		"TRANSFER_FEE":           "EXPENSE",
		"DEBT_WRITE_OFF_EXPENSE": "EXPENSE",
		"DEBT_WRITE_OFF_INCOME":  "INCOME",
	} {
		found := false
		for _, c := range converted.Categories {
			if c.Role == role && c.Direction == direction && !c.Archived {
				found = true
			}
		}
		if !found {
			t.Fatalf("нет системной категории %s", role)
		}
	}

	accountID := map[string]string{}
	for _, a := range converted.Accounts {
		accountID[a.Name] = a.Revision.ID
	}
	balance := map[string]int64{}
	var transfers, openings, regular int
	for _, ev := range converted.Events {
		switch ev.Type {
		case "OPENING_BALANCE":
			openings++
			if len(ev.Cash) != 1 || len(ev.Allocations) != 0 {
				t.Fatalf("opening shape=%+v", ev)
			}
			balance[ev.Cash[0].TargetID] += ev.Cash[0].Amount
		case "INCOME", "EXPENSE":
			regular++
			if len(ev.Cash) != 1 || len(ev.Allocations) != 1 || len(ev.Claims) != 0 {
				t.Fatalf("regular shape=%+v", ev)
			}
			balance[ev.Cash[0].TargetID] += ev.Cash[0].Amount
		case "TRANSFER":
			transfers++
			if len(ev.Cash) != 2 || len(ev.Claims) != 0 {
				t.Fatalf("transfer shape=%+v", ev)
			}
			for _, cash := range ev.Cash {
				balance[cash.TargetID] += cash.Amount
			}
		default:
			t.Fatalf("unexpected event %+v", ev)
		}
	}
	if openings != 3 || regular != 6 || transfers != 2 {
		t.Fatalf("event kinds: %d/%d/%d", openings, regular, transfers)
	}
	if got := balance[accountID["Наличные (Основной)"]]; got != 66_747_500 {
		t.Fatalf("cash main balance=%d", got)
	}
	if got := balance[accountID["Карта"]]; got != 49_000_000 {
		t.Fatalf("card balance=%d", got)
	}
	if got := balance[accountID["USD кошелёк"]]; got != 2_100_000 {
		t.Fatalf("usd balance=%d", got)
	}
	if got := balance[accountID["Наличные (Отпуск)"]]; got != 5_000_000 {
		t.Fatalf("vacation balance=%d", got)
	}
	var transferFeeID string
	for _, c := range converted.Categories {
		if c.Role == "TRANSFER_FEE" {
			transferFeeID = c.Revision.ID
		}
	}
	var checkedFees int
	for _, ev := range converted.Events {
		if ev.Type != "TRANSFER" {
			continue
		}
		if len(ev.Allocations) == 1 {
			fee := ev.Allocations[0]
			if fee.Role != "SOURCE_FEE" || fee.Direction != "EXPENSE" || fee.CategoryID != transferFeeID {
				t.Fatalf("fee allocation=%+v", fee)
			}
			if ev.Cash[0].Amount >= 0 || ev.Cash[1].Amount <= 0 {
				t.Fatalf("transfer signs=%+v", ev.Cash)
			}
			checkedFees++
		}
	}
	if checkedFees != 2 {
		t.Fatalf("checked fees=%d", checkedFees)
	}
}

func TestWriteAndReadContainer(t *testing.T) {
	converted := convertSynthetic(t)
	var buf bytes.Buffer
	manifest, err := WriteContainer(
		&buf, converted, "11111111-1111-4111-8111-111111111111", 1_800_000_000_000, "0.3.0-cli",
	)
	if err != nil {
		t.Fatal(err)
	}
	read, err := ReadContainer(buf.Bytes())
	if err != nil {
		t.Fatal(err)
	}
	if read.Manifest.BackupID != manifest.BackupID || len(read.Manifest.Ledgers) != 1 {
		t.Fatalf("manifest=%+v", read.Manifest)
	}
	summary := read.Manifest.Ledgers[0]
	if summary.SourceLedgerID != converted.Book.Revision.ID || summary.Archived || summary.SchemaVersion != 1 {
		t.Fatalf("summary=%+v", summary)
	}
	wantCounts := []int{1, len(converted.Accounts), len(converted.Categories), 0, 0, len(converted.Events)}
	wantNames := []string{"ledger", "accounts", "categories", "counterparties", "debts", "events"}
	for i, entry := range summary.Entries {
		if entry.Count != wantCounts[i] {
			t.Errorf("entry %s count=%d want %d", entry.Path, entry.Count, wantCounts[i])
		}
		if !strings.HasSuffix(entry.Path, "/"+wantNames[i]+".json") {
			t.Errorf("entry path=%s", entry.Path)
		}
		if len(entry.SHA256) != 64 || strings.ToLower(entry.SHA256) != entry.SHA256 {
			t.Errorf("sha=%q", entry.SHA256)
		}
	}
	if len(read.Events) != len(converted.Events) || len(read.Accounts) != len(converted.Accounts) {
		t.Fatalf("record counts differ")
	}
	for _, ev := range read.Events {
		if ev.Type == "TRANSFER" && len(ev.Allocations) != 1 {
			t.Fatalf("transfer allocations lost: %+v", ev)
		}
	}
}

func TestConversionRejectsAmbiguousOrBrokenRows(t *testing.T) {
	cases := []struct {
		name  string
		rows  string
		error string
	}{
		{
			name:  "одиночная сторона перевода",
			rows:  "2026-01-01;10:00;Наличные;Перевод;-100.00;RUB;;swap_horiz;default;payments;red;Основной;wallet;blue;link;10.00\r\n",
			error: "двух строк",
		},
		{
			name:  "перевод без связки",
			rows:  "2026-01-01;10:00;Наличные;Перевод;-100.00;RUB;;swap_horiz;default;payments;red;Основной;wallet;blue;;\r\n",
			error: "без связки",
		},
		{
			name:  "связка у обычной категории",
			rows:  "2026-01-01;10:00;Наличные;Еда;-100.00;RUB;;restaurant;orange;payments;red;Основной;wallet;blue;link;\r\n",
			error: "связка перевода",
		},
		{
			name:  "комиссия у обычного расхода",
			rows:  "2026-01-01;10:00;Наличные;Еда;-100.00;RUB;;restaurant;orange;payments;red;Основной;wallet;blue;;10.00\r\n",
			error: "комиссия",
		},
		{
			name:  "нулевая сумма",
			rows:  "2026-01-01;10:00;Наличные;Еда;0.00;RUB;;restaurant;orange;payments;red;Основной;wallet;blue;;\r\n",
			error: "нулевая",
		},
		{
			name:  "слишком много знаков",
			rows:  "2026-01-01;10:00;Наличные;Еда;-100.00001;RUB;;restaurant;orange;payments;red;Основной;wallet;blue;;\r\n",
			error: "знаков после запятой",
		},
		{
			name:  "длинный комментарий",
			rows:  "2026-01-01;10:00;Наличные;Еда;-100.00;RUB;" + strings.Repeat("я", 501) + ";restaurant;orange;payments;red;Основной;wallet;blue;;\r\n",
			error: "500",
		},
		{
			name: "дубликат начального остатка",
			rows: "2026-01-01;00:00;Наличные;Начальный остаток;100.00;RUB;;;;payments;red;Основной;wallet;blue;;\r\n" +
				"2026-01-02;00:00;Наличные;Начальный остаток;200.00;RUB;;;;payments;red;Основной;wallet;blue;;\r\n",
			error: "повтор начального остатка",
		},
		{
			name: "конфликт иконки категории",
			rows: "2026-01-01;10:00;Наличные;Еда;-100.00;RUB;;restaurant;orange;payments;red;Основной;wallet;blue;;\r\n" +
				"2026-01-02;10:00;Наличные;Еда;-200.00;RUB;;fastfood;orange;payments;red;Основной;wallet;blue;;\r\n",
			error: "неоднозначное оформление",
		},
		{
			name: "несовпадение в одной валюте",
			rows: "2026-01-01;10:00;Наличные;Перевод;-100.00;RUB;т;swap_horiz;default;payments;red;Основной;wallet;blue;link;\r\n" +
				"2026-01-01;10:00;Карта;Перевод;99.00;RUB;т;swap_horiz;default;credit_card;blue;Основной;wallet;blue;link;\r\n",
			error: "чистые суммы не совпадают",
		},
		{
			name: "комиссия у входящей стороны",
			rows: "2026-01-01;10:00;Наличные;Перевод;-100.00;RUB;т;swap_horiz;default;payments;red;Основной;wallet;blue;link;\r\n" +
				"2026-01-01;10:00;Карта;Перевод;100.00;RUB;т;swap_horiz;default;credit_card;blue;Основной;wallet;blue;link;1.00\r\n",
			error: "входящей стороны",
		},
		{
			name: "комментарии переводов различаются",
			rows: "2026-01-01;10:00;Наличные;Перевод;-100.00;RUB;а;swap_horiz;default;payments;red;Основной;wallet;blue;link;\r\n" +
				"2026-01-01;10:00;Карта;Перевод;100.00;RUB;б;swap_horiz;default;credit_card;blue;Основной;wallet;blue;link;\r\n",
			error: "комментарии",
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			csvText := syntheticHeader + "\r\n" + tc.rows
			parsed, err := ParseCSV([]byte(csvText))
			if err != nil {
				t.Fatalf("ParseCSV: %v", err)
			}
			_, err = Convert(parsed.Rows, ConvertOptions{Now: time.Unix(1, 0), Zone: time.UTC, NewID: sequentialIDs()})
			if err == nil || !strings.Contains(err.Error(), tc.error) {
				t.Fatalf("error=%v, want contains %q", err, tc.error)
			}
		})
	}
}

func TestCLIRunConfirmationAndForce(t *testing.T) {
	dir := t.TempDir()
	input := filepath.Join(dir, "export.csv")
	output := filepath.Join(dir, "family.expeisy")
	if err := os.WriteFile(input, []byte(syntheticCSV()), 0o600); err != nil {
		t.Fatal(err)
	}
	var out, errOut bytes.Buffer
	code := run([]string{"-input", input, "-output", output, "-tz", "UTC"}, strings.NewReader("n\n"), &out, &errOut)
	if code != 0 {
		t.Fatalf("cancel code=%d stderr=%s", code, errOut.String())
	}
	if _, err := os.Stat(output); !os.IsNotExist(err) {
		t.Fatalf("after cancel output exists: %v", err)
	}
	out.Reset()
	errOut.Reset()
	code = run([]string{"-input", input, "-output", output, "-tz", "UTC", "-yes"}, strings.NewReader(""), &out, &errOut)
	if code != 0 {
		t.Fatalf("run code=%d stderr=%s", code, errOut.String())
	}
	data, err := os.ReadFile(output)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := ReadContainer(data); err != nil {
		t.Fatalf("output invalid: %v", err)
	}
	// Без -force существующий файл не перезаписывается.
	out.Reset()
	errOut.Reset()
	if code := run([]string{"-input", input, "-output", output, "-tz", "UTC", "-yes"}, strings.NewReader(""), &out, &errOut); code == 0 {
		t.Fatalf("overwrite without force unexpectedly succeeded")
	}
	// С -force файл заменяется успешно.
	out.Reset()
	errOut.Reset()
	if code := run([]string{"-input", input, "-output", output, "-tz", "UTC", "-yes", "-force"}, strings.NewReader(""), &out, &errOut); code != 0 {
		t.Fatalf("force code=%d stderr=%s", code, errOut.String())
	}
	// Без зоны CLI отказывается угадывать.
	if code := run([]string{"-input", input, "-output", filepath.Join(dir, "x.expeisy"), "-yes"}, strings.NewReader(""), &out, &errOut); code != 2 {
		t.Fatalf("missing tz code=%d", code)
	}
}
