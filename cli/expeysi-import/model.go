package main

// Структуры повторяют BackupModels.kt из :core. Порядок полей важен:
// kotlinx.serialization при чтении требует побайтово тот же JSON.

type Revision struct {
	ID        string `json:"id"`
	CreatedAt int64  `json:"createdAt"`
	CreatedBy string `json:"createdBy"`
	UpdatedAt int64  `json:"updatedAt"`
	UpdatedBy string `json:"updatedBy"`
}

type Book struct {
	Revision Revision `json:"revision"`
	Name     string   `json:"name"`
	IconKey  string   `json:"iconKey"`
	ColorKey string   `json:"colorKey"`
	Archived bool     `json:"archived"`
}

type Account struct {
	Revision Revision `json:"revision"`
	Name     string   `json:"name"`
	Currency string   `json:"currency"`
	IconKey  string   `json:"iconKey"`
	ColorKey string   `json:"colorKey"`
	Archived bool     `json:"archived"`
}

type Category struct {
	Revision  Revision `json:"revision"`
	Name      string   `json:"name"`
	Direction string   `json:"direction"`
	Role      string   `json:"role"`
	IconKey   string   `json:"iconKey"`
	ColorKey  string   `json:"colorKey"`
	Archived  bool     `json:"archived"`
}

type Party struct {
	Revision Revision `json:"revision"`
	Name     string   `json:"name"`
	Type     string   `json:"type"`
	Note     string   `json:"note"`
	Archived bool     `json:"archived"`
}

type Debt struct {
	Revision Revision `json:"revision"`
	PartyID  string   `json:"partyId"`
	Currency string   `json:"currency"`
	Side     string   `json:"side"`
	Title    string   `json:"title"`
	DueDay   *int64   `json:"dueDay"`
	Note     string   `json:"note"`
}

type Movement struct {
	ID       string `json:"id"`
	TargetID string `json:"targetId"`
	Amount   int64  `json:"amount"`
	Currency string `json:"currency"`
}

type Allocation struct {
	ID         string `json:"id"`
	CategoryID string `json:"categoryId"`
	Amount     int64  `json:"amount"`
	Currency   string `json:"currency"`
	Direction  string `json:"direction"`
	Role       string `json:"role"`
}

type Event struct {
	Revision    Revision     `json:"revision"`
	Type        string       `json:"type"`
	Date        int64        `json:"date"`
	Note        string       `json:"note"`
	Cash        []Movement   `json:"cash"`
	Allocations []Allocation `json:"allocations"`
	Claims      []Movement   `json:"claims"`
}

type LedgerSummary struct {
	SourceLedgerID string        `json:"sourceLedgerId"`
	Archived       bool          `json:"archived"`
	SchemaVersion  int           `json:"schemaVersion"`
	Entries        []BackupEntry `json:"entries"`
}

type BackupEntry struct {
	Path   string `json:"path"`
	Count  int    `json:"count"`
	Bytes  int64  `json:"bytes"`
	SHA256 string `json:"sha256"`
}

type BackupManifest struct {
	FormatVersion int             `json:"formatVersion"`
	BackupID      string          `json:"backupId"`
	CreatedAt     int64           `json:"createdAt"`
	AppVersion    string          `json:"appVersion"`
	MoneyScale    int             `json:"moneyScale"`
	Ledgers       []LedgerSummary `json:"ledgers"`
}
