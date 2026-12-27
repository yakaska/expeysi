package main

import (
	"fmt"
	"math/big"
	"strings"
)

const moneyScale = 10000

// parseScaled читает точное десятичное число и один раз переводит его
// в масштаб книги 10 000. Старый CSV уже хранит сумму в единицах валюты.
func parseScaled(text string) (int64, error) {
	s := strings.TrimSpace(text)
	if s == "" {
		return 0, fmt.Errorf("пустая сумма")
	}
	negative := false
	switch s[0] {
	case '-':
		negative = true
		s = s[1:]
	case '+':
		s = s[1:]
	}
	if s == "" {
		return 0, fmt.Errorf("некорректное число %q", text)
	}
	if strings.Contains(s, ",") {
		if strings.Contains(s, ".") || strings.Count(s, ",") != 1 {
			return 0, fmt.Errorf("некорректное число %q", text)
		}
		s = strings.Replace(s, ",", ".", 1)
	}
	if strings.Count(s, ".") > 1 {
		return 0, fmt.Errorf("некорректное число %q", text)
	}
	intPart := s
	fracPart := ""
	if dot := strings.IndexByte(s, '.'); dot >= 0 {
		intPart = s[:dot]
		fracPart = s[dot+1:]
	}
	if intPart == "" {
		intPart = "0"
	}
	if !allDigits(intPart) || !allDigits(fracPart) {
		return 0, fmt.Errorf("некорректное число %q", text)
	}
	if len(fracPart) > 4 {
		if strings.Trim(fracPart[4:], "0") != "" {
			return 0, fmt.Errorf("слишком много знаков после запятой в %q", text)
		}
		fracPart = fracPart[:4]
	}
	for len(fracPart) < 4 {
		fracPart += "0"
	}
	whole, ok := new(big.Int).SetString(intPart, 10)
	if !ok {
		return 0, fmt.Errorf("некорректное число %q", text)
	}
	frac, ok := new(big.Int).SetString(fracPart, 10)
	if !ok {
		return 0, fmt.Errorf("некорректное число %q", text)
	}
	value := new(big.Int).Mul(whole, big.NewInt(moneyScale))
	value.Add(value, frac)
	if negative {
		value.Neg(value)
	}
	if !value.IsInt64() {
		return 0, fmt.Errorf("сумма %q не помещается в Long", text)
	}
	return value.Int64(), nil
}

func allDigits(s string) bool {
	for i := 0; i < len(s); i++ {
		if s[i] < '0' || s[i] > '9' {
			return false
		}
	}
	return true
}

func validCurrency(code string) bool {
	if len(code) != 3 {
		return false
	}
	for i := 0; i < len(code); i++ {
		if code[i] < 'A' || code[i] > 'Z' {
			return false
		}
	}
	return true
}
