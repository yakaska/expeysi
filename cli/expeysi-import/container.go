package main

import (
	"bufio"
	"bytes"
	"crypto/sha256"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"fmt"
	"io"
	"reflect"
)

const (
	magic          = 0x45585059
	formatVersion  = 1
	maxRecordBytes = 1_048_576
	maxBooks       = 128
)

func WriteContainer(
	w io.Writer,
	converted *Converted,
	backupID string,
	createdAt int64,
	appVersion string,
) (*BackupManifest, error) {
	digest := sha256.New()
	hashed := io.MultiWriter(w, digest)
	out := bufio.NewWriter(hashed)
	if err := writeInt32(out, magic); err != nil {
		return nil, err
	}
	if err := writeInt32(out, formatVersion); err != nil {
		return nil, err
	}
	if err := out.WriteByte(1); err != nil {
		return nil, err
	}
	bookID := converted.Book.Revision.ID
	entries := make([]BackupEntry, 0, 6)
	type section struct {
		name string
		fn   func(io.Writer) (BackupEntry, error)
	}
	sections := []section{
		{"ledger", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "ledger", []Book{converted.Book})
		}},
		{"accounts", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "accounts", converted.Accounts)
		}},
		{"categories", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "categories", converted.Categories)
		}},
		{"counterparties", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "counterparties", []Party{})
		}},
		{"debts", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "debts", []Debt{})
		}},
		{"events", func(w io.Writer) (BackupEntry, error) {
			return writeSection(w, bookID, "events", converted.Events)
		}},
	}
	for _, sec := range sections {
		entry, err := sec.fn(out)
		if err != nil {
			return nil, fmt.Errorf("раздел %s: %w", sec.name, err)
		}
		entries = append(entries, entry)
	}
	if err := out.WriteByte(0); err != nil {
		return nil, err
	}
	manifest := BackupManifest{
		FormatVersion: formatVersion,
		BackupID:      backupID,
		CreatedAt:     createdAt,
		AppVersion:    appVersion,
		MoneyScale:    moneyScale,
		Ledgers: []LedgerSummary{{
			SourceLedgerID: bookID,
			Archived:       converted.Book.Archived,
			SchemaVersion:  1,
			Entries:        entries,
		}},
	}
	manifestBytes, err := encodeJSON(manifest)
	if err != nil {
		return nil, err
	}
	if err := writeFrame(out, manifestBytes); err != nil {
		return nil, err
	}
	if err := out.Flush(); err != nil {
		return nil, err
	}
	if _, err := w.Write(digest.Sum(nil)); err != nil {
		return nil, err
	}
	return &manifest, nil
}

func writeSection[T any](w io.Writer, bookID, name string, records []T) (BackupEntry, error) {
	digest := sha256.New()
	count := 0
	var total int64
	for _, record := range records {
		encoded, err := encodeJSON(record)
		if err != nil {
			return BackupEntry{}, err
		}
		if err := writeFrame(w, encoded); err != nil {
			return BackupEntry{}, err
		}
		_, _ = digest.Write(encoded)
		count++
		total += int64(len(encoded))
	}
	if err := writeInt32(w, 0); err != nil {
		return BackupEntry{}, err
	}
	return BackupEntry{
		Path:   fmt.Sprintf("ledgers/%s/%s.json", bookID, name),
		Count:  count,
		Bytes:  total,
		SHA256: hex.EncodeToString(digest.Sum(nil)),
	}, nil
}

func writeFrame(w io.Writer, payload []byte) error {
	if len(payload) < 1 || len(payload) > maxRecordBytes {
		return fmt.Errorf("запись содержит %d байт, допустимо 1..%d", len(payload), maxRecordBytes)
	}
	if err := writeInt32(w, int32(len(payload))); err != nil {
		return err
	}
	_, err := w.Write(payload)
	return err
}

func writeInt32(w io.Writer, value int32) error {
	var b [4]byte
	binary.BigEndian.PutUint32(b[:], uint32(value))
	_, err := w.Write(b[:])
	return err
}

type ContainerContents struct {
	Manifest   BackupManifest
	Books      []Book
	Accounts   []Account
	Categories []Category
	Parties    []Party
	Debts      []Debt
	Events     []Event
}

// ReadContainer повторяет проверки BackupCodec.read: канонический JSON,
// контрольные суммы разделов и всего файла, манифест и ссылки.
func ReadContainer(data []byte) (*ContainerContents, error) {
	if len(data) < 4+4+32 {
		return nil, fmt.Errorf("файл слишком короткий")
	}
	payload := data[:len(data)-32]
	expectedDigest := data[len(data)-32:]
	sum := sha256.Sum256(payload)
	if !bytes.Equal(sum[:], expectedDigest) {
		return nil, fmt.Errorf("неверная контрольная сумма файла")
	}
	r := bytes.NewReader(payload)
	magicValue, err := readInt32(r)
	if err != nil {
		return nil, err
	}
	if magicValue != magic {
		return nil, fmt.Errorf("неверный заголовок файла")
	}
	version, err := readInt32(r)
	if err != nil {
		return nil, err
	}
	if version != formatVersion {
		return nil, fmt.Errorf("неподдерживаемая версия контейнера %d", version)
	}
	contents := &ContainerContents{}
	var summaries []LedgerSummary
	for {
		tag, err := r.ReadByte()
		if err != nil {
			return nil, fmt.Errorf("неожиданный конец файла: %w", err)
		}
		if tag == 0 {
			break
		}
		if tag != 1 {
			return nil, fmt.Errorf("неизвестный маркер книги %d", tag)
		}
		if len(contents.Books) >= maxBooks {
			return nil, fmt.Errorf("слишком много книг")
		}
		bookEntries := make([]BackupEntry, 0, 6)
		var book Book
		sectionDefs := []struct {
			name string
			read func([]byte) error
		}{
			{"ledger", func(b []byte) error {
				var v Book
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				book = v
				contents.Books = append(contents.Books, v)
				return nil
			}},
			{"accounts", func(b []byte) error {
				var v Account
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				contents.Accounts = append(contents.Accounts, v)
				return nil
			}},
			{"categories", func(b []byte) error {
				var v Category
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				contents.Categories = append(contents.Categories, v)
				return nil
			}},
			{"counterparties", func(b []byte) error {
				var v Party
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				contents.Parties = append(contents.Parties, v)
				return nil
			}},
			{"debts", func(b []byte) error {
				var v Debt
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				contents.Debts = append(contents.Debts, v)
				return nil
			}},
			{"events", func(b []byte) error {
				var v Event
				if err := decodeCanonical(b, &v); err != nil {
					return err
				}
				contents.Events = append(contents.Events, v)
				return nil
			}},
		}
		for _, def := range sectionDefs {
			entry, count, err := readSection(r, book, def.name, def.read)
			if err != nil {
				return nil, fmt.Errorf("раздел %s: %w", def.name, err)
			}
			if def.name == "ledger" && count != 1 {
				return nil, fmt.Errorf("в разделе ledger должна быть ровно одна запись")
			}
			if def.name == "ledger" {
				entry.Path = fmt.Sprintf("ledgers/%s/ledger.json", book.Revision.ID)
			}
			bookEntries = append(bookEntries, entry)
		}
		summaries = append(summaries, LedgerSummary{
			SourceLedgerID: book.Revision.ID,
			Archived:       book.Archived,
			SchemaVersion:  1,
			Entries:        bookEntries,
		})
	}
	manifestPayload, err := readFrame(r)
	if err != nil {
		return nil, fmt.Errorf("манифест: %w", err)
	}
	if manifestPayload == nil {
		return nil, fmt.Errorf("манифест отсутствует")
	}
	var manifest BackupManifest
	if err := decodeCanonical(manifestPayload, &manifest); err != nil {
		return nil, fmt.Errorf("манифест: %w", err)
	}
	if r.Len() != 0 {
		return nil, fmt.Errorf("лишние байты после манифеста")
	}
	if manifest.FormatVersion != formatVersion || manifest.MoneyScale != moneyScale {
		return nil, fmt.Errorf("неподдерживаемый формат или масштаб денег")
	}
	if manifest.Ledgers == nil {
		manifest.Ledgers = []LedgerSummary{}
	}
	if !reflect.DeepEqual(manifest.Ledgers, summaries) {
		return nil, fmt.Errorf("манифест не совпадает с содержимым файла")
	}
	contents.Manifest = manifest
	if err := validateReferences(contents); err != nil {
		return nil, err
	}
	return contents, nil
}

type sectionRecordReader func([]byte) error

func readSection(r *bytes.Reader, book Book, name string, accept sectionRecordReader) (BackupEntry, int, error) {
	digest := sha256.New()
	count := 0
	var total int64
	for {
		record, err := readFrame(r)
		if err != nil {
			return BackupEntry{}, 0, err
		}
		if record == nil {
			break
		}
		if err := accept(record); err != nil {
			return BackupEntry{}, 0, err
		}
		_, _ = digest.Write(record)
		count++
		total += int64(len(record))
	}
	return BackupEntry{
		Path:   fmt.Sprintf("ledgers/%s/%s.json", book.Revision.ID, name),
		Count:  count,
		Bytes:  total,
		SHA256: hex.EncodeToString(digest.Sum(nil)),
	}, count, nil
}

func readFrame(r *bytes.Reader) ([]byte, error) {
	size, err := readInt32(r)
	if err != nil {
		return nil, err
	}
	if size == 0 {
		return nil, nil
	}
	if size < 1 || size > maxRecordBytes {
		return nil, fmt.Errorf("недопустимая длина записи %d", size)
	}
	buf := make([]byte, int(size))
	if _, err := io.ReadFull(r, buf); err != nil {
		return nil, err
	}
	return buf, nil
}

func readInt32(r io.Reader) (int32, error) {
	var b [4]byte
	if _, err := io.ReadFull(r, b[:]); err != nil {
		return 0, err
	}
	return int32(binary.BigEndian.Uint32(b[:])), nil
}

func decodeCanonical[T any](data []byte, dst *T) error {
	if err := json.Unmarshal(data, dst); err != nil {
		return err
	}
	encoded, err := encodeJSON(*dst)
	if err != nil {
		return err
	}
	if !bytes.Equal(encoded, data) {
		return fmt.Errorf("неканонический JSON")
	}
	return nil
}

func validateReferences(contents *ContainerContents) error {
	if len(contents.Books) == 0 {
		return fmt.Errorf("в файле нет книг")
	}
	bookIDs := map[string]bool{}
	for _, book := range contents.Books {
		if bookIDs[book.Revision.ID] {
			return fmt.Errorf("дубликат ID книги %q", book.Revision.ID)
		}
		bookIDs[book.Revision.ID] = true
	}
	if len(contents.Books) != 1 {
		return fmt.Errorf("CLI создаёт ровно одну книгу")
	}
	bookIDsBySection := map[string]map[string]bool{
		"accounts": {}, "categories": {}, "parties": {}, "debts": {}, "events": {},
	}
	ids := map[string]bool{}
	for i := range contents.Accounts {
		id := contents.Accounts[i].Revision.ID
		if ids[id] {
			return fmt.Errorf("дубликат ID счёта %q", id)
		}
		ids[id] = true
		bookIDsBySection["accounts"][id] = true
	}
	ids = map[string]bool{}
	for i := range contents.Categories {
		id := contents.Categories[i].Revision.ID
		if ids[id] {
			return fmt.Errorf("дубликат ID категории %q", id)
		}
		ids[id] = true
		bookIDsBySection["categories"][id] = true
	}
	ids = map[string]bool{}
	for i := range contents.Parties {
		id := contents.Parties[i].Revision.ID
		if ids[id] {
			return fmt.Errorf("дубликат ID контрагента %q", id)
		}
		ids[id] = true
		bookIDsBySection["parties"][id] = true
	}
	ids = map[string]bool{}
	for i := range contents.Debts {
		id := contents.Debts[i].Revision.ID
		if ids[id] {
			return fmt.Errorf("дубликат ID долга %q", id)
		}
		ids[id] = true
		bookIDsBySection["debts"][id] = true
		if !bookIDsBySection["parties"][contents.Debts[i].PartyID] {
			return fmt.Errorf("долг %q ссылается на неизвестного контрагента", id)
		}
	}
	ids = map[string]bool{}
	for i := range contents.Events {
		ev := contents.Events[i]
		if ids[ev.Revision.ID] {
			return fmt.Errorf("дубликат ID события %q", ev.Revision.ID)
		}
		ids[ev.Revision.ID] = true
		lineIDs := map[string]bool{ev.Revision.ID: true}
		for _, line := range ev.Cash {
			if lineIDs[line.ID] {
				return fmt.Errorf("дубликат ID движения %q", line.ID)
			}
			lineIDs[line.ID] = true
			if !bookIDsBySection["accounts"][line.TargetID] {
				return fmt.Errorf("событие %q ссылается на неизвестный счёт", ev.Revision.ID)
			}
		}
		for _, line := range ev.Allocations {
			if lineIDs[line.ID] {
				return fmt.Errorf("дубликат ID распределения %q", line.ID)
			}
			lineIDs[line.ID] = true
			if !bookIDsBySection["categories"][line.CategoryID] {
				return fmt.Errorf("событие %q ссылается на неизвестную категорию", ev.Revision.ID)
			}
		}
		for _, line := range ev.Claims {
			if lineIDs[line.ID] {
				return fmt.Errorf("дубликат ID обязательства %q", line.ID)
			}
			lineIDs[line.ID] = true
			if !bookIDsBySection["debts"][line.TargetID] {
				return fmt.Errorf("событие %q ссылается на неизвестный долг", ev.Revision.ID)
			}
		}
	}
	return nil
}
