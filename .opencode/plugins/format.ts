// Автоформатирование после правок: по завершении инструментов edit/write/patch
// запускает scripts/format-changed.sh (ktlint только по изменённым .kt/.kts,
// без компиляции). Формат хука и расположение файлов:
// https://opencode.ai/docs/plugins/ — каталог должен называться
// .opencode/plugins/ (не plugin/), прямой .ts-файл подхватывается сам.
//
// Формат default export соответствует форме, которую V2-загрузчик читает
// напрямую (поле id + setup), поэтому явный импорт @opencode/plugin не нужен
// и плагин не зависит от резолвинга этого пакета для одиночного файла.
import { spawn } from "child_process"

type ToolEvent = {
  tool?: string
  status?: string
}

const EDIT_TOOLS = ["edit", "write", "patch"]

const BASH_CANDIDATES = [
  "bash",
  "C:\\Program Files\\Git\\bin\\bash.exe",
  "C:\\Program Files\\Git\\usr\\bin\\bash.exe",
]

let bashPath: string | null = null
let chain: Promise<unknown> = Promise.resolve()

function runBash(script: string, cwd: string): Promise<void> {
  const args = [script]
  return new Promise((resolve, reject) => {
    const proc = spawn(...makeCommand(args), { cwd, env: process.env })
    let stderr = ""
    proc.stderr?.on("data", (chunk: Buffer) => {
      stderr += chunk.toString()
    })
    let stdout = ""
    proc.stdout?.on("data", (chunk: Buffer) => {
      stdout += chunk.toString()
    })
    // Скрипт сам ограничен `timeout 180`; здесь страховка на случай, если bash не стартовал.
    const killTimer = setTimeout(() => proc.kill(), 200_000)
    proc.on("error", (error) => reject(error))
    proc.on("close", (code) => {
      clearTimeout(killTimer)
      if (code === 0) resolve()
      else reject(new Error(`format-changed.sh exit ${code}: ${stdout}${stderr}`))
    })
  })
}

function makeCommand(args: string[]): [string, string[]] {
  return [bashPath ?? "bash", args]
}

async function spawnScript(cwd: string): Promise<void> {
  if (bashPath === null) {
    // Ищем рабочий bash один раз; дальше используем его.
    for (const candidate of BASH_CANDIDATES) {
      try {
        await runProbe(candidate)
        bashPath = candidate
        break
      } catch {
        // кандидат не подходит — пробуем следующий
      }
    }
    if (bashPath === null) {
      console.error("[expeysi.format] не удалось найти bash; автоформатирование отключено")
      return
    }
  }
  try {
    await runBash("scripts/format-changed.sh", cwd)
  } catch (error) {
    console.error("[expeysi.format]", error)
  }
}

function runProbe(candidate: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const proc = spawn(candidate, ["-lc", "exit 0"], { env: process.env })
    proc.on("error", reject)
    proc.on("close", (code) => (code === 0 ? resolve() : reject(new Error(`exit ${code}`))))
  })
}

export default {
  id: "expeysi.format",
  async setup(ctx) {
    const cwd = ctx.location.directory
    await ctx.tool.hook("execute.after", (event: ToolEvent) => {
      const toolName = (event?.tool ?? "").toLowerCase()
      if (!EDIT_TOOLS.includes(toolName)) return
      if (event.status !== "completed") return
      // Последовательно: один формат-прогон за другим, без наложения гонок.
      chain = chain.then(() => spawnScript(cwd))
      chain = chain.catch((error) => console.error("[expeysi.format]", error))
    })
  },
}
