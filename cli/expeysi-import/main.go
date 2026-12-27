package main

import (
	"bufio"
	"flag"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"time"
	_ "time/tzdata"
)

type cliConfig struct {
	input      string
	output     string
	zoneName   string
	bookName   string
	bookIcon   string
	bookColor  string
	appVersion string
	force      bool
	yes        bool
}

func main() {
	os.Exit(run(os.Args[1:], os.Stdin, os.Stdout, os.Stderr))
}

func run(args []string, stdin io.Reader, stdout, stderr io.Writer) int {
	var cfg cliConfig
	fs := flag.NewFlagSet("expeysi-import", flag.ContinueOnError)
	fs.SetOutput(stderr)
	fs.StringVar(&cfg.input, "input", "", "входной CSV Expeysi v0.2.0")
	fs.StringVar(&cfg.input, "in", "", "то же, что -input")
	fs.StringVar(&cfg.output, "output", "", "выходной файл .expeisy")
	fs.StringVar(&cfg.output, "out", "", "то же, что -output")
	fs.StringVar(&cfg.zoneName, "tz", "", "IANA-зона исходных дат и времени (например Asia/Ho_Chi_Minh) или local")
	fs.StringVar(&cfg.bookName, "book-name", defaultBookName, "название создаваемой книги")
	fs.StringVar(&cfg.bookIcon, "book-icon", "", "иконка книги (по умолчанию из единственного баланса или wallet)")
	fs.StringVar(&cfg.bookColor, "book-color", "", "цвет книги (по умолчанию из единственного баланса или orange)")
	fs.StringVar(&cfg.appVersion, "app-version", "0.3.0-cli", "значение appVersion в манифесте")
	fs.BoolVar(&cfg.force, "force", false, "заменить существующий выходной файл")
	fs.BoolVar(&cfg.yes, "yes", false, "не спрашивать подтверждение")
	fs.Usage = func() {
		fmt.Fprintln(stderr, "expeysi-import — преобразование полного CSV Expeysi v0.2.0 в .expeisy v1")
		fmt.Fprintln(stderr)
		fmt.Fprintln(stderr, "Обязательные параметры: -input, -output и -tz.")
		fmt.Fprintln(stderr)
		fs.PrintDefaults()
	}
	if err := fs.Parse(args); err != nil {
		return 2
	}
	if fs.NArg() != 0 {
		fmt.Fprintln(stderr, "лишние аргументы; используйте -input и -output")
		return 2
	}
	if cfg.input == "" || cfg.output == "" {
		fmt.Fprintln(stderr, "нужно указать -input и -output")
		fs.Usage()
		return 2
	}
	if cfg.zoneName == "" {
		fmt.Fprintln(stderr, "нужно указать исходную зону -tz (например Asia/Ho_Chi_Minh); это защищает даты от сдвига")
		return 2
	}
	if !strings.HasSuffix(strings.ToLower(cfg.output), ".expeisy") {
		fmt.Fprintln(stderr, "выходной файл должен иметь расширение .expeisy")
		return 2
	}
	var zone *time.Location
	var err error
	if cfg.zoneName == "local" {
		zone = time.Local
	} else {
		zone, err = time.LoadLocation(cfg.zoneName)
		if err != nil {
			fmt.Fprintf(stderr, "неизвестная часовая зона %q: %v\n", cfg.zoneName, err)
			return 2
		}
	}
	if _, err := os.Stat(cfg.output); err == nil && !cfg.force {
		fmt.Fprintf(stderr, "файл %q уже существует; укажите другой -output или -force\n", cfg.output)
		return 1
	} else if err != nil && !os.IsNotExist(err) {
		fmt.Fprintf(stderr, "не удалось проверить выходной файл: %v\n", err)
		return 1
	}

	data, err := os.ReadFile(cfg.input)
	if err != nil {
		fmt.Fprintf(stderr, "не удалось прочитать %q: %v\n", cfg.input, err)
		return 1
	}
	parsed, err := ParseCSV(data)
	if err != nil {
		fmt.Fprintf(stderr, "ошибка CSV: %v\n", err)
		return 1
	}
	now := time.Now()
	converted, err := Convert(parsed.Rows, ConvertOptions{
		Now: now, Zone: zone, BookName: cfg.bookName, BookIcon: cfg.bookIcon,
		BookColor: cfg.bookColor, AppVersion: cfg.appVersion, NewID: randomUUID,
	})
	if err != nil {
		fmt.Fprintf(stderr, "данные не преобразованы: %v\n", err)
		return 1
	}
	s := converted.Summary
	fmt.Fprintf(stdout, "Вход: %s\n", cfg.input)
	fmt.Fprintf(stdout, "Строк CSV: %d, разделитель: %q\n", s.SourceRows, string(parsed.Delimiter))
	fmt.Fprintf(stdout, "Часовой пояс дат: %s (UTC%s)\n", zone.String(), now.In(zone).Format("-07:00"))
	fmt.Fprintf(stdout, "Книга: %q\n", converted.Book.Name)
	fmt.Fprintf(stdout, "Счетов: %d, старых балансов: %d", s.Accounts, s.Balances)
	if s.RenamedAccounts > 0 {
		fmt.Fprintf(stdout, ", переименовано одноимённых счетов: %d", s.RenamedAccounts)
	}
	fmt.Fprintln(stdout)
	fmt.Fprintf(stdout, "Категорий: %d (пользовательских: %d, системных: 3)\n", s.Categories, s.UserCategories)
	fmt.Fprintf(
		stdout,
		"Событий: %d (начальных остатков: %d, доходов: %d, расходов: %d, переводов: %d)\n",
		s.Events, s.Openings, s.Incomes, s.Expenses, s.Transfers,
	)
	if s.Balances > 1 {
		fmt.Fprintf(stdout, "Примечание: у %d старых балансов оформление не хранится отдельным объектом в новой модели.\n", s.Balances)
	}
	if _, err := os.Stat(cfg.output); err == nil {
		fmt.Fprintf(stdout, "Существующий файл %q будет заменён.\n", cfg.output)
	}
	fmt.Fprintf(stdout, "Выход: %s\n", cfg.output)
	if !cfg.yes {
		fmt.Fprint(stdout, "Продолжить? [y/N]: ")
		line, _ := bufio.NewReader(stdin).ReadString('\n')
		answer := strings.ToLower(strings.TrimSpace(line))
		if answer != "y" && answer != "yes" && answer != "д" && answer != "да" {
			fmt.Fprintln(stdout, "Отменено.")
			return 0
		}
	}

	dir := filepath.Dir(cfg.output)
	tmp, err := os.CreateTemp(dir, ".expeysi-*.tmp")
	if err != nil {
		fmt.Fprintf(stderr, "не удалось создать временный файл: %v\n", err)
		return 1
	}
	tmpName := tmp.Name()
	cleanup := func() {
		_ = tmp.Close()
		_ = os.Remove(tmpName)
	}
	manifest, err := WriteContainer(tmp, converted, randomUUID(), now.UnixMilli(), cfg.appVersion)
	if err == nil {
		err = tmp.Close()
	}
	if err != nil {
		cleanup()
		fmt.Fprintf(stderr, "не удалось записать копию: %v\n", err)
		return 1
	}
	written, err := os.ReadFile(tmpName)
	if err != nil {
		cleanup()
		fmt.Fprintf(stderr, "не удалось перечитать копию: %v\n", err)
		return 1
	}
	verified, err := ReadContainer(written)
	if err != nil {
		cleanup()
		fmt.Fprintf(stderr, "проверка копии не пройдена: %v\n", err)
		return 1
	}
	if manifest == nil || !reflect.DeepEqual(verified.Manifest, *manifest) {
		cleanup()
		fmt.Fprintln(stderr, "проверка копии не пройдена: манифест не совпал")
		return 1
	}
	if _, err := os.Stat(cfg.output); err == nil {
		if !cfg.force {
			cleanup()
			fmt.Fprintf(stderr, "файл %q уже существует\n", cfg.output)
			return 1
		}
		if err := os.Remove(cfg.output); err != nil {
			cleanup()
			fmt.Fprintf(stderr, "не удалось заменить %q: %v\n", cfg.output, err)
			return 1
		}
	}
	if err := os.Rename(tmpName, cfg.output); err != nil {
		cleanup()
		fmt.Fprintf(stderr, "не удалось сохранить %q: %v\n", cfg.output, err)
		return 1
	}
	fmt.Fprintf(stdout, "Готово: %s (%d байт), backupId %s\n", cfg.output, len(written), manifest.BackupID)
	return 0
}
