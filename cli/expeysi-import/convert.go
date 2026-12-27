package main

import (
	"fmt"
	"math"
	"sort"
	"strings"
	"time"
	"unicode/utf8"
)

const (
	openingCategory  = "Начальный остаток"
	transferCategory = "Перевод"
	migrationAuthor  = "csv-migration"
	defaultBookName  = "Семейные финансы"
	defaultBookIcon  = "wallet"
	defaultBookColor = "orange"
	defaultAcctIcon  = "wallet"
	defaultAcctColor = "default"
	defaultCatIcon   = "category"
	defaultCatColor  = "default"
)

type ConvertOptions struct {
	Now        time.Time
	Zone       *time.Location
	BookName   string
	BookIcon   string
	BookColor  string
	AppVersion string
	NewID      func() string
}

type Summary struct {
	SourceRows      int
	Accounts        int
	Balances        int
	RenamedAccounts int
	UserCategories  int
	Categories      int
	Events          int
	Openings        int
	Incomes         int
	Expenses        int
	Transfers       int
	Warnings        []string
}

type Converted struct {
	Book       Book
	Accounts   []Account
	Categories []Category
	Events     []Event
	Summary    Summary
}

type accountKey struct {
	Balance  string
	Account  string
	Currency string
}

type balanceKey struct {
	Name     string
	Currency string
}

type categoryKey struct {
	Name      string
	Direction string
}

type styleAccum struct {
	icon  map[string]int
	color map[string]int
}

func newStyleAccum() *styleAccum {
	return &styleAccum{icon: map[string]int{}, color: map[string]int{}}
}

func (s *styleAccum) add(icon, color string, line int) {
	icon = strings.TrimSpace(icon)
	color = strings.TrimSpace(color)
	if icon != "" {
		if _, ok := s.icon[icon]; !ok {
			s.icon[icon] = line
		}
	}
	if color != "" {
		if _, ok := s.color[color]; !ok {
			s.color[color] = line
		}
	}
}

func (s *styleAccum) one(values map[string]int, what, object string) (string, error) {
	if len(values) == 0 {
		return "", nil
	}
	if len(values) > 1 {
		keys := make([]string, 0, len(values))
		for value := range values {
			keys = append(keys, value)
		}
		sort.Strings(keys)
		details := make([]string, 0, len(keys))
		for _, value := range keys {
			details = append(details, fmt.Sprintf("%q (строка %d)", value, values[value]))
		}
		return "", fmt.Errorf("неоднозначное оформление %s: %s различается — %s", object, what, strings.Join(details, ", "))
	}
	for value := range values {
		return value, nil
	}
	return "", nil
}

func (s *styleAccum) uniqueOrEmpty(values map[string]int) string {
	if len(values) == 1 {
		for value := range values {
			return value
		}
	}
	return ""
}

type accountAccum struct {
	key   accountKey
	first int
	style *styleAccum
}

type balanceAccum struct {
	key   balanceKey
	style *styleAccum
}

type categoryAccum struct {
	key   categoryKey
	first int
	style *styleAccum
}

type parsedRow struct {
	src        SourceRow
	dateMillis int64
	amount     int64
	fee        int64
	catTrim    string
	link       string
	isOpening  bool
	isTransfer bool
	account    accountKey
}

type pendingTransfer struct {
	outAccount accountKey
	inAccount  accountKey
	outNet     int64
	inAmount   int64
	fee        int64
}

type pendingEvent struct {
	line     int
	date     int64
	typ      string
	note     string
	account  accountKey
	amount   int64
	category categoryKey
	transfer *pendingTransfer
}

func parseSourceRow(row SourceRow, zone *time.Location) (parsedRow, error) {
	currency := strings.TrimSpace(row.Currency)
	if !validCurrency(currency) {
		return parsedRow{}, fmt.Errorf("строка %d: неподдерживаемая валюта %q", row.Line, row.Currency)
	}
	accountName := row.Account
	if strings.TrimSpace(accountName) == "" {
		return parsedRow{}, fmt.Errorf("строка %d: пустое название счёта", row.Line)
	}
	dateText := strings.TrimSpace(row.Date)
	timeText := strings.TrimSpace(row.Time)
	var parsedTime time.Time
	var err error
	for _, layout := range []string{"2006-01-02 15:04", "2006-01-02 15:04:05"} {
		parsedTime, err = time.ParseInLocation(layout, dateText+" "+timeText, zone)
		if err == nil {
			break
		}
	}
	if err != nil {
		return parsedRow{}, fmt.Errorf("строка %d: некорректные дата/время %q %q", row.Line, row.Date, row.Time)
	}
	amount, err := parseScaled(row.Amount)
	if err != nil {
		return parsedRow{}, fmt.Errorf("строка %d: сумма: %w", row.Line, err)
	}
	if amount == 0 {
		return parsedRow{}, fmt.Errorf("строка %d: нулевая сумма не поддерживается", row.Line)
	}
	var fee int64
	if strings.TrimSpace(row.Fee) != "" {
		fee, err = parseScaled(row.Fee)
		if err != nil {
			return parsedRow{}, fmt.Errorf("строка %d: комиссия: %w", row.Line, err)
		}
		if fee < 0 {
			return parsedRow{}, fmt.Errorf("строка %d: комиссия не может быть отрицательной", row.Line)
		}
	}
	if utf8.RuneCountInString(row.Note) > 500 {
		return parsedRow{}, fmt.Errorf("строка %d: комментарий длиннее 500 символов", row.Line)
	}
	catTrim := strings.TrimSpace(row.Category)
	link := strings.TrimSpace(row.TransferLink)
	return parsedRow{
		src:        row,
		dateMillis: parsedTime.UnixMilli(),
		amount:     amount,
		fee:        fee,
		catTrim:    catTrim,
		link:       link,
		isOpening:  catTrim == openingCategory,
		isTransfer: catTrim == transferCategory,
		account: accountKey{
			Balance:  row.BalanceName,
			Account:  accountName,
			Currency: currency,
		},
	}, nil
}

func Convert(rows []SourceRow, opts ConvertOptions) (*Converted, error) {
	if opts.Now.IsZero() {
		opts.Now = time.Now()
	}
	if opts.Zone == nil {
		opts.Zone = time.Local
	}
	if opts.NewID == nil {
		opts.NewID = randomUUID
	}
	if strings.TrimSpace(opts.BookName) == "" {
		opts.BookName = defaultBookName
	}
	if strings.TrimSpace(opts.AppVersion) == "" {
		opts.AppVersion = "0.3.0-cli"
	}
	nowMillis := opts.Now.UnixMilli()

	accounts := map[accountKey]*accountAccum{}
	balances := map[balanceKey]*balanceAccum{}
	categories := map[categoryKey]*categoryAccum{}
	openings := map[accountKey]parsedRow{}
	transfers := map[string][]parsedRow{}
	var pending []pendingEvent
	var summary Summary
	summary.SourceRows = len(rows)

	for _, row := range rows {
		p, err := parseSourceRow(row, opts.Zone)
		if err != nil {
			return nil, err
		}
		acc := accounts[p.account]
		if acc == nil {
			acc = &accountAccum{key: p.account, first: row.Line, style: newStyleAccum()}
			accounts[p.account] = acc
		}
		acc.style.add(row.AccountIcon, row.AccountColor, row.Line)
		bk := balanceKey{Name: row.BalanceName, Currency: p.account.Currency}
		bal := balances[bk]
		if bal == nil {
			bal = &balanceAccum{key: bk, style: newStyleAccum()}
			balances[bk] = bal
		}
		bal.style.add(row.BalanceIcon, row.BalanceColor, row.Line)

		if p.isOpening {
			if p.link != "" {
				return nil, fmt.Errorf("строка %d: у начального остатка не может быть связки перевода", row.Line)
			}
			if p.fee != 0 {
				return nil, fmt.Errorf("строка %d: у начального остатка не может быть комиссии", row.Line)
			}
			if existing, ok := openings[p.account]; ok {
				return nil, fmt.Errorf(
					"строка %d: повтор начального остатка для счёта %q (первая строка %d)",
					row.Line, row.Account, existing.src.Line,
				)
			}
			openings[p.account] = p
			pending = append(pending, pendingEvent{
				line: row.Line, date: p.dateMillis, typ: "OPENING_BALANCE",
				note: row.Note, account: p.account, amount: p.amount,
			})
			summary.Openings++
			continue
		}
		if p.link != "" {
			if !p.isTransfer {
				return nil, fmt.Errorf(
					"строка %d: связка перевода указана у категории %q, ожидалась «Перевод»",
					row.Line, row.Category,
				)
			}
			transfers[p.link] = append(transfers[p.link], p)
			continue
		}
		if p.isTransfer {
			return nil, fmt.Errorf("строка %d: перевод без связки перевода", row.Line)
		}
		if p.catTrim == "" {
			return nil, fmt.Errorf("строка %d: пустая категория", row.Line)
		}
		if p.fee != 0 {
			return nil, fmt.Errorf("строка %d: комиссия поддерживается только у исходящей стороны перевода", row.Line)
		}
		direction := "INCOME"
		eventType := "INCOME"
		if p.amount < 0 {
			direction = "EXPENSE"
			eventType = "EXPENSE"
		}
		ck := categoryKey{Name: row.Category, Direction: direction}
		cat := categories[ck]
		if cat == nil {
			cat = &categoryAccum{key: ck, first: row.Line, style: newStyleAccum()}
			categories[ck] = cat
		}
		cat.style.add(row.CategoryIcon, row.CategoryColor, row.Line)
		pending = append(pending, pendingEvent{
			line: row.Line, date: p.dateMillis, typ: eventType,
			note: row.Note, account: p.account, amount: p.amount, category: ck,
		})
		if eventType == "INCOME" {
			summary.Incomes++
		} else {
			summary.Expenses++
		}
	}

	linkKeys := make([]string, 0, len(transfers))
	for link := range transfers {
		linkKeys = append(linkKeys, link)
	}
	sort.Strings(linkKeys)
	for _, link := range linkKeys {
		group := transfers[link]
		lines := make([]string, 0, len(group))
		for _, item := range group {
			lines = append(lines, fmt.Sprintf("%d", item.src.Line))
		}
		if len(group) != 2 {
			return nil, fmt.Errorf(
				"связка перевода %q должна состоять из двух строк, найдено %d (строки %s)",
				link, len(group), strings.Join(lines, ", "),
			)
		}
		var out, in *parsedRow
		for i := range group {
			item := &group[i]
			if item.amount < 0 {
				if out != nil {
					return nil, fmt.Errorf("связка перевода %q: две исходящие строки (%d и %d)", link, out.src.Line, item.src.Line)
				}
				out = item
			} else {
				if in != nil {
					return nil, fmt.Errorf("связка перевода %q: две входящие строки (%d и %d)", link, in.src.Line, item.src.Line)
				}
				in = item
			}
		}
		if out == nil || in == nil {
			return nil, fmt.Errorf("связка перевода %q: нужны одна исходящая и одна входящая строка (строки %s)", link, strings.Join(lines, ", "))
		}
		if out.account == in.account {
			return nil, fmt.Errorf("связка перевода %q: обе стороны на одном счёте (строки %d и %d)", link, out.src.Line, in.src.Line)
		}
		if out.dateMillis != in.dateMillis {
			return nil, fmt.Errorf(
				"связка перевода %q: дата/время сторон различаются (строки %d и %d)",
				link, out.src.Line, in.src.Line,
			)
		}
		if out.src.Note != in.src.Note {
			return nil, fmt.Errorf(
				"связка перевода %q: комментарии сторон различаются (строки %d и %d)",
				link, out.src.Line, in.src.Line,
			)
		}
		if in.fee != 0 {
			return nil, fmt.Errorf("строка %d: комиссия указана у входящей стороны перевода", in.src.Line)
		}
		outNet := -out.amount
		inAmount := in.amount
		if outNet <= 0 || inAmount <= 0 {
			return nil, fmt.Errorf("связка перевода %q: суммы должны быть ненулевыми (строки %d и %d)", link, out.src.Line, in.src.Line)
		}
		if out.fee > 0 && out.fee > math.MaxInt64-outNet {
			return nil, fmt.Errorf("связка перевода %q: переполнение суммы с комиссией", link)
		}
		if out.account.Currency == in.account.Currency && outNet != inAmount {
			return nil, fmt.Errorf(
				"связка перевода %q в одной валюте %s: чистые суммы не совпадают (строки %d и %d)",
				link, out.account.Currency, out.src.Line, in.src.Line,
			)
		}
		pending = append(pending, pendingEvent{
			line: out.src.Line, date: out.dateMillis, typ: "TRANSFER", note: out.src.Note,
			transfer: &pendingTransfer{
				outAccount: out.account, inAccount: in.account,
				outNet: outNet, inAmount: inAmount, fee: out.fee,
			},
		})
		summary.Transfers++
	}

	accountKeys := make([]accountKey, 0, len(accounts))
	for key := range accounts {
		accountKeys = append(accountKeys, key)
	}
	sort.Slice(accountKeys, func(i, j int) bool {
		a, b := accountKeys[i], accountKeys[j]
		if a.Balance != b.Balance {
			return a.Balance < b.Balance
		}
		if a.Account != b.Account {
			return a.Account < b.Account
		}
		return a.Currency < b.Currency
	})
	accountNames, renamed := assignAccountNames(accountKeys)
	summary.Accounts = len(accountKeys)
	summary.Balances = len(balances)
	summary.RenamedAccounts = renamed

	bookIcon := strings.TrimSpace(opts.BookIcon)
	bookColor := strings.TrimSpace(opts.BookColor)
	if len(balances) == 1 && (bookIcon == "" || bookColor == "") {
		for _, bal := range balances {
			if bookIcon == "" {
				bookIcon = bal.style.uniqueOrEmpty(bal.style.icon)
			}
			if bookColor == "" {
				bookColor = bal.style.uniqueOrEmpty(bal.style.color)
			}
		}
	}
	if bookIcon == "" {
		bookIcon = defaultBookIcon
	}
	if bookColor == "" {
		bookColor = defaultBookColor
	}
	bookID := opts.NewID()
	book := Book{
		Revision: Revision{
			ID: bookID, CreatedAt: nowMillis, CreatedBy: migrationAuthor,
			UpdatedAt: nowMillis, UpdatedBy: migrationAuthor,
		},
		Name: opts.BookName, IconKey: bookIcon, ColorKey: bookColor, Archived: false,
	}

	accountIDs := make(map[accountKey]string, len(accountKeys))
	accountList := make([]Account, 0, len(accountKeys))
	for _, key := range accountKeys {
		acc := accounts[key]
		icon, err := acc.style.one(acc.style.icon, "иконка счёта", fmt.Sprintf("счёта %q", key.Account))
		if err != nil {
			return nil, err
		}
		color, err := acc.style.one(acc.style.color, "цвет счёта", fmt.Sprintf("счёта %q", key.Account))
		if err != nil {
			return nil, err
		}
		bal := balances[balanceKey{Name: key.Balance, Currency: key.Currency}]
		if icon == "" && bal != nil {
			icon = bal.style.uniqueOrEmpty(bal.style.icon)
		}
		if color == "" && bal != nil {
			color = bal.style.uniqueOrEmpty(bal.style.color)
		}
		if icon == "" {
			icon = defaultAcctIcon
		}
		if color == "" {
			color = defaultAcctColor
		}
		id := opts.NewID()
		accountIDs[key] = id
		accountList = append(accountList, Account{
			Revision: Revision{
				ID: id, CreatedAt: nowMillis, CreatedBy: migrationAuthor,
				UpdatedAt: nowMillis, UpdatedBy: migrationAuthor,
			},
			Name: accountNames[key], Currency: key.Currency,
			IconKey: icon, ColorKey: color, Archived: false,
		})
	}

	type categoryDef struct {
		key       categoryKey
		role      string
		iconKey   string
		colorKey  string
		firstLine int
	}
	defs := make([]categoryDef, 0, len(categories)+3)
	for key, cat := range categories {
		icon, err := cat.style.one(cat.style.icon, "иконка категории", fmt.Sprintf("категории %q", key.Name))
		if err != nil {
			return nil, err
		}
		color, err := cat.style.one(cat.style.color, "цвет категории", fmt.Sprintf("категории %q", key.Name))
		if err != nil {
			return nil, err
		}
		if icon == "" {
			icon = defaultCatIcon
		}
		if color == "" {
			color = defaultCatColor
		}
		defs = append(defs, categoryDef{
			key: key, role: "NONE", iconKey: icon, colorKey: color, firstLine: cat.first,
		})
	}
	summary.UserCategories = len(categories)
	defs = append(defs,
		categoryDef{
			key:  categoryKey{Name: "Комиссии", Direction: "EXPENSE"},
			role: "TRANSFER_FEE", iconKey: "swap_horiz", colorKey: "default",
		},
		categoryDef{
			key:  categoryKey{Name: "Списание долга", Direction: "EXPENSE"},
			role: "DEBT_WRITE_OFF_EXPENSE", iconKey: "receipt", colorKey: "wine",
		},
		categoryDef{
			key:  categoryKey{Name: "Прощённый долг", Direction: "INCOME"},
			role: "DEBT_WRITE_OFF_INCOME", iconKey: "volunteer_activism", colorKey: "green",
		},
	)
	sort.SliceStable(defs, func(i, j int) bool {
		a, b := defs[i], defs[j]
		if a.key.Name != b.key.Name {
			return a.key.Name < b.key.Name
		}
		if a.key.Direction != b.key.Direction {
			return a.key.Direction < b.key.Direction
		}
		return a.role < b.role
	})
	categoryList := make([]Category, 0, len(defs))
	categoryIDs := make(map[categoryKey]string, len(categories))
	roleIDs := map[string]string{}
	for _, def := range defs {
		id := opts.NewID()
		if def.role == "NONE" {
			categoryIDs[def.key] = id
		} else {
			roleIDs[def.role] = id
		}
		categoryList = append(categoryList, Category{
			Revision: Revision{
				ID: id, CreatedAt: nowMillis, CreatedBy: migrationAuthor,
				UpdatedAt: nowMillis, UpdatedBy: migrationAuthor,
			},
			Name: def.key.Name, Direction: def.key.Direction, Role: def.role,
			IconKey: def.iconKey, ColorKey: def.colorKey, Archived: false,
		})
	}
	summary.Categories = len(categoryList)
	transferFeeCategory, ok := roleIDs["TRANSFER_FEE"]
	if !ok {
		return nil, fmt.Errorf("внутренняя ошибка: не создана системная категория комиссий")
	}

	sort.SliceStable(pending, func(i, j int) bool {
		if pending[i].date != pending[j].date {
			return pending[i].date < pending[j].date
		}
		return pending[i].line < pending[j].line
	})
	events := make([]Event, 0, len(pending))
	for _, item := range pending {
		eventID := opts.NewID()
		rev := Revision{
			ID: eventID, CreatedAt: item.date, CreatedBy: migrationAuthor,
			UpdatedAt: item.date, UpdatedBy: migrationAuthor,
		}
		ev := Event{
			Revision: rev, Type: item.typ, Date: item.date, Note: item.note,
			Cash: []Movement{}, Allocations: []Allocation{}, Claims: []Movement{},
		}
		switch item.typ {
		case "OPENING_BALANCE":
			ev.Cash = append(ev.Cash, Movement{
				ID: opts.NewID(), TargetID: accountIDs[item.account],
				Amount: item.amount, Currency: item.account.Currency,
			})
		case "INCOME", "EXPENSE":
			ev.Cash = append(ev.Cash, Movement{
				ID: opts.NewID(), TargetID: accountIDs[item.account],
				Amount: item.amount, Currency: item.account.Currency,
			})
			allocationAmount := item.amount
			if allocationAmount < 0 {
				allocationAmount = -allocationAmount
			}
			ev.Allocations = append(ev.Allocations, Allocation{
				ID: opts.NewID(), CategoryID: categoryIDs[item.category],
				Amount: allocationAmount, Currency: item.account.Currency,
				Direction: item.category.Direction, Role: "REGULAR",
			})
		case "TRANSFER":
			t := item.transfer
			outCurrency := t.outAccount.Currency
			inCurrency := t.inAccount.Currency
			if t.fee > math.MaxInt64-t.outNet {
				return nil, fmt.Errorf("строка %d: переполнение суммы перевода", item.line)
			}
			ev.Cash = append(ev.Cash,
				Movement{
					ID: opts.NewID(), TargetID: accountIDs[t.outAccount],
					Amount: -(t.outNet + t.fee), Currency: outCurrency,
				},
				Movement{
					ID: opts.NewID(), TargetID: accountIDs[t.inAccount],
					Amount: t.inAmount, Currency: inCurrency,
				},
			)
			if t.fee > 0 {
				ev.Allocations = append(ev.Allocations, Allocation{
					ID: opts.NewID(), CategoryID: transferFeeCategory,
					Amount: t.fee, Currency: outCurrency,
					Direction: "EXPENSE", Role: "SOURCE_FEE",
				})
			}
		default:
			return nil, fmt.Errorf("внутренняя ошибка: неизвестный тип события %q", item.typ)
		}
		events = append(events, ev)
	}
	summary.Events = len(events)
	return &Converted{
		Book: book, Accounts: accountList, Categories: categoryList,
		Events: events, Summary: summary,
	}, nil
}

func assignAccountNames(keys []accountKey) (map[accountKey]string, int) {
	groups := make(map[string][]accountKey)
	for _, key := range keys {
		groups[key.Account] = append(groups[key.Account], key)
	}
	used := make(map[string]bool)
	result := make(map[accountKey]string, len(keys))
	renamed := 0
	baseNames := make([]string, 0, len(groups))
	for base := range groups {
		baseNames = append(baseNames, base)
	}
	sort.Strings(baseNames)
	for _, base := range baseNames {
		group := groups[base]
		if len(group) == 1 {
			result[group[0]] = base
			used[base] = true
		}
	}
	for _, base := range baseNames {
		group := groups[base]
		if len(group) < 2 {
			continue
		}
		sort.Slice(group, func(i, j int) bool {
			a, b := group[i], group[j]
			if a.Balance != b.Balance {
				return a.Balance < b.Balance
			}
			return a.Currency < b.Currency
		})
		for _, key := range group {
			suffix := strings.TrimSpace(key.Balance)
			if suffix == "" {
				suffix = key.Currency
			}
			candidate := fmt.Sprintf("%s (%s)", key.Account, suffix)
			if used[candidate] {
				for n := 2; ; n++ {
					numbered := fmt.Sprintf("%s (%s %d)", key.Account, suffix, n)
					if !used[numbered] {
						candidate = numbered
						break
					}
				}
			}
			used[candidate] = true
			result[key] = candidate
			renamed++
		}
	}
	return result, renamed
}
