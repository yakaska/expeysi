package main

import (
	"bytes"
	"encoding/csv"
	"fmt"
	"io"
	"strings"
	"unicode/utf8"
)

const (
	colDate          = "Дата"
	colTime          = "Время"
	colAccount       = "Название счета"
	colCategory      = "Категория"
	colAmount        = "Сумма"
	colCurrency      = "Валюта"
	colNote          = "Комментарий"
	colCategoryIcon  = "Иконка категории"
	colCategoryColor = "Цвет категории"
	colAccountIcon   = "Иконка счета"
	colAccountColor  = "Цвет счета"
	colBalanceName   = "Название баланса"
	colBalanceIcon   = "Иконка баланса"
	colBalanceColor  = "Цвет баланса"
	colTransferLink  = "Связка перевода"
	colFee           = "Комиссия"
)

var requiredColumns = []string{
	colDate, colTime, colAccount, colCategory, colAmount, colCurrency, colNote,
}

type SourceRow struct {
	Line int

	Date     string
	Time     string
	Account  string
	Category string
	Amount   string
	Currency string
	Note     string

	CategoryIcon  string
	CategoryColor string
	AccountIcon   string
	AccountColor  string
	BalanceName   string
	BalanceIcon   string
	BalanceColor  string
	TransferLink  string
	Fee           string
}

type ParsedCSV struct {
	Rows      []SourceRow
	Delimiter rune
}

func ParseCSV(data []byte) (*ParsedCSV, error) {
	data = bytes.TrimPrefix(data, []byte{0xEF, 0xBB, 0xBF})
	if len(data) == 0 {
		return nil, fmt.Errorf("пустой CSV")
	}
	if !utf8.Valid(data) {
		return nil, fmt.Errorf("CSV не является корректным UTF-8")
	}
	delimiter, err := detectDelimiter(data)
	if err != nil {
		return nil, err
	}
	reader := csv.NewReader(bytes.NewReader(data))
	reader.Comma = delimiter
	reader.FieldsPerRecord = -1
	reader.LazyQuotes = false
	header, err := reader.Read()
	if err != nil {
		return nil, fmt.Errorf("не удалось прочитать заголовок CSV: %w", err)
	}
	index := make(map[string]int, len(header))
	for i, raw := range header {
		name := strings.TrimSpace(strings.TrimPrefix(raw, "\uFEFF"))
		if name == "" {
			return nil, fmt.Errorf("пустое имя колонки %d в заголовке", i+1)
		}
		if _, exists := index[name]; exists {
			return nil, fmt.Errorf("колонка %q встречается в заголовке повторно", name)
		}
		index[name] = i
	}
	for _, required := range requiredColumns {
		if _, ok := index[required]; !ok {
			return nil, fmt.Errorf("в заголовке нет обязательной колонки %q", required)
		}
	}
	result := &ParsedCSV{Delimiter: delimiter}
	for {
		record, readErr := reader.Read()
		if readErr == io.EOF {
			break
		}
		if readErr != nil {
			if parseErr, ok := readErr.(*csv.ParseError); ok {
				return nil, fmt.Errorf("строка %d: ошибка CSV: %v", parseErr.Line, parseErr.Err)
			}
			return nil, fmt.Errorf("ошибка CSV: %w", readErr)
		}
		line, _ := reader.FieldPos(0)
		if len(record) != len(header) {
			return nil, fmt.Errorf(
				"строка %d: ожидалось колонок %d, получено %d", line, len(header), len(record),
			)
		}
		get := func(name string) string {
			if i, ok := index[name]; ok && i < len(record) {
				return record[i]
			}
			return ""
		}
		result.Rows = append(result.Rows, SourceRow{
			Line:          line,
			Date:          get(colDate),
			Time:          get(colTime),
			Account:       get(colAccount),
			Category:      get(colCategory),
			Amount:        get(colAmount),
			Currency:      get(colCurrency),
			Note:          get(colNote),
			CategoryIcon:  get(colCategoryIcon),
			CategoryColor: get(colCategoryColor),
			AccountIcon:   get(colAccountIcon),
			AccountColor:  get(colAccountColor),
			BalanceName:   get(colBalanceName),
			BalanceIcon:   get(colBalanceIcon),
			BalanceColor:  get(colBalanceColor),
			TransferLink:  get(colTransferLink),
			Fee:           get(colFee),
		})
	}
	return result, nil
}

func detectDelimiter(data []byte) (rune, error) {
	end := bytes.IndexByte(data, '\n')
	if end < 0 {
		end = len(data)
	}
	headerLine := string(bytes.TrimSuffix(data[:end], []byte{'\r'}))
	for _, candidate := range []rune{';', ',', '\t', '|'} {
		reader := csv.NewReader(strings.NewReader(headerLine))
		reader.Comma = candidate
		reader.FieldsPerRecord = -1
		fields, err := reader.Read()
		if err != nil || len(fields) < 2 {
			continue
		}
		if strings.TrimSpace(strings.TrimPrefix(fields[0], "\uFEFF")) != colDate {
			continue
		}
		found := make(map[string]bool, len(fields))
		for _, field := range fields {
			found[strings.TrimSpace(field)] = true
		}
		if found[colTime] && found[colAccount] && found[colAmount] {
			return candidate, nil
		}
	}
	return 0, fmt.Errorf("не удалось определить разделитель CSV по заголовку с колонками «Дата» и «Время»")
}
