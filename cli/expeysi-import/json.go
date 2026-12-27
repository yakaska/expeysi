package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"unicode/utf8"
)

// encodeJSON повторяет Json.encodeToString из kotlinx.serialization:
// компактный JSON в порядке полей структур, без HTML-экранирования,
// с не-ASCII символами как есть.
func encodeJSON(v any) ([]byte, error) {
	var buf bytes.Buffer
	enc := json.NewEncoder(&buf)
	enc.SetEscapeHTML(false)
	if err := enc.Encode(v); err != nil {
		return nil, err
	}
	b := bytes.TrimSuffix(buf.Bytes(), []byte{'\n'})
	b, err := normalizeJSONEscapes(b)
	if err != nil {
		return nil, err
	}
	return append([]byte(nil), b...), nil
}

// Go пишет управляющие \b и \f через \u00XX, а U+2028/U+2029 экранирует.
// kotlinx.serialization пишет \b, \f и оставляет эти Unicode-символы как есть.
func normalizeJSONEscapes(src []byte) ([]byte, error) {
	out := make([]byte, 0, len(src))
	inString := false
	for i := 0; i < len(src); i++ {
		c := src[i]
		if !inString {
			out = append(out, c)
			if c == '"' {
				inString = true
			}
			continue
		}
		if c == '"' {
			out = append(out, c)
			inString = false
			continue
		}
		if c != '\\' {
			out = append(out, c)
			continue
		}
		if i+1 >= len(src) {
			return nil, fmt.Errorf("оборванная JSON-строка")
		}
		next := src[i+1]
		if next == 'u' && i+5 < len(src) {
			code := string(src[i+2 : i+6])
			switch code {
			case "0008":
				out = append(out, '\\', 'b')
				i += 5
				continue
			case "000c":
				out = append(out, '\\', 'f')
				i += 5
				continue
			case "2028", "2029":
				r := rune(0x2028)
				if code == "2029" {
					r = 0x2029
				}
				var b [utf8.UTFMax]byte
				n := utf8.EncodeRune(b[:], r)
				out = append(out, b[:n]...)
				i += 5
				continue
			}
		}
		out = append(out, c, next)
		i++
	}
	return out, nil
}
