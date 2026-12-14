# Market Intelligence Agent

A Java 21 research desk for signed-in users. One SQLite database holds accounts, portfolios, and watchlists. The terminal and the Swing window call the same services for quotes, ETF analysis, news, and movement explanations.

External data goes through one `DataProvider` interface. `ProviderRouter` chooses an adapter for each capability, in the order it was registered. Leaving a key unset drops that adapter. The rest of the desk does not change.

| Capability | First adapter | Fallback |
| --- | --- | --- |
| Quotes | Finnhub | Twelve Data, then Alpha Vantage |
| Company overview | Finnhub | Alpha Vantage |
| News | Marketaux, when its token is set | Finnhub company news |
| ETF holdings | Alpha Vantage | none |
| Financial statements | Financial Modeling Prep | none |
| Daily prices and RSI | Twelve Data | none |
| Sentiment score | SentiSense | none |

Alpha Vantage can also serve news. That route is not registered, because the free plan is about 25 calls a day and news is already covered. ETF holdings stay on Alpha Vantage: Finnhub's fund datasets are not on the free plan this desk uses.

This is a market-research tool for EECS 3311. It does not give investment advice.

## Demonstration video

The Stage 2 demonstration recording shows the window (GUI) and the terminal (CLI): [https://www.youtube.com/watch?v=J7uWTaclC8k](https://www.youtube.com/watch?v=J7uWTaclC8k).

One recording shows both together. Per-feature timestamps are in the Demonstration index of the Stage 2 report, [docs/stage2/stage2-report.pdf](docs/stage2/stage2-report.pdf) (source: [docs/stage2/stage2-report.tex](docs/stage2/stage2-report.tex)).

## Requirements

- JDK 21
- The Maven wrapper in this repository (`./mvnw`)

API keys are optional. The application reads them from the environment. It does not load a `.env` file by itself. `.env.example` lists the names only. Do not commit real keys.

## Configuration

Copy the example, put your own keys in the copy, and load that copy into the shell. `.env` is gitignored.

```bash
cp .env.example .env
# Edit .env. Replace each placeholder. Leave unused keys unset.
set -a
source .env
set +a
```

You can also export the keys you have before launch:

```bash
export FINNHUB_API_KEY="your-finnhub-key"
export ALPHA_VANTAGE_API_KEY="your-alpha-vantage-key"
export MARKETAUX_API_TOKEN="your-marketaux-token"
export FMP_API_KEY="your-fmp-key"
export TWELVE_DATA_API_KEY="your-twelve-data-key"
export SENTISENSE_API_KEY="your-sentisense-key"
export GEMINI_API_KEY="your-gemini-key"
export GEMINI_MODEL="gemini-3.5-flash-lite"   # optional; this is also the default
export MI_SCROLLBACK=1                    # optional
```

| Variable | Role |
| --- | --- |
| `FINNHUB_API_KEY` | Quotes, company profiles, headquarters countries, and company news when Marketaux is absent |
| `ALPHA_VANTAGE_API_KEY` | ETF profiles, holdings, sector weights, and overlap. Quote and overview fallback when Finnhub is absent |
| `MARKETAUX_API_TOKEN` | Recent financial news, preferred over Finnhub news when both are set |
| `FMP_API_KEY` | Annual income statement, balance sheet, and cash-flow statement |
| `TWELVE_DATA_API_KEY` | Daily price history, 14-day RSI, and a quote fallback |
| `SENTISENSE_API_KEY` | Latest news-and-social sentiment score |
| `GEMINI_API_KEY` | Short movement notes, and optional follow-up planning. The model sees the tool result, not portfolio weights |
| `GEMINI_MODEL` | Model name. Omit it to use the client default |
| `MI_SCROLLBACK` | Set to `1` to keep terminal history. Otherwise each view clears the screen |
| `RUN_GEMINI_LIVE_TEST` | Set to `1`, with `GEMINI_API_KEY`, to run the live Gemini smoke test |
| `MI_USERNAME` | Batch-mode account. Used when `--user` is omitted |
| `MI_PASSWORD` | Password for `MI_USERNAME` or for `--user` when `--password` is omitted |
| `MI_GUEST` | Set to `1` to force the local demo account in batch mode |
| `MI_DATABASE` | SQLite file, or a `jdbc:sqlite:` URL. Default is `data/market-intelligence.db` |

`./mvnw test` does not call live APIs.

The call budgets below come from the vendors' public pages and should be confirmed at signup. They are not enforced by a shared counter in this process.

| Provider | Free-plan budget used here |
| --- | --- |
| Finnhub | About 60 requests a minute. Quotes, profiles, and company news. |
| Alpha Vantage | About 25 requests a day. ETF profile and holdings. Company overview is a premium endpoint. |
| Financial Modeling Prep | About 250 requests a day. `statements` uses three of them. |
| Twelve Data | About 800 requests a day and 8 a minute. `history` uses two when RSI is included. |
| SentiSense | About 1,000 requests a month and 30 a minute. `sentiment` uses one. |
| Marketaux | Existing news token. Article sentiment stays on the article. |

### What each plan actually returns

Finnhub's free plan serves quotes and company profiles for US listings, at 60 requests per minute. A profile includes currency, exchange, headquarters country, and a Finnhub industry label. It has no company description and no separate GICS sector, and the overview says so. Non-US symbols such as `XEQT.TO` are refused, so a TSX position stays unpriced and the exposure report names it. An ETF has no company profile, so an ETF position is valued in US dollars with a note.

Alpha Vantage's free plan serves ETF profiles and holdings, with a limit of 25 requests per day. Its company overview is a premium endpoint. If neither Finnhub nor Twelve Data is configured, quotes fall back to Alpha Vantage and overviews return that premium error. A daily-limit response is shown without the API key.

Financial Modeling Prep returns up to four annual periods. A line the filing did not include stays blank. Twelve Data returns thirty daily bars and the latest 14-day RSI. The screen shows the eight newest bars. SentiSense returns the latest sentiment point. Finnhub company news covers the last seven days and has no sentiment score.

| Missing key | Result |
| --- | --- |
| No `FINNHUB_API_KEY` | Quotes use Twelve Data when that key is set, otherwise Alpha Vantage. Overviews use Alpha Vantage when that key is set. Otherwise those actions are unavailable |
| No `ALPHA_VANTAGE_API_KEY` | Sector, overlap, and ETF holdings are unavailable. ETF positions in a portfolio are reported as unknown |
| No `MARKETAUX_API_TOKEN` | News uses Finnhub company news when `FINNHUB_API_KEY` is set. Otherwise news is unavailable. Movement analysis needs both a quote and news |
| No `FMP_API_KEY` | `statements` is unavailable |
| No `TWELVE_DATA_API_KEY` | `history` is unavailable. Quotes are unaffected while Finnhub or Alpha Vantage is set |
| No `SENTISENSE_API_KEY` | `sentiment` is unavailable. Article sentiment from Marketaux is unchanged |
| No `GEMINI_API_KEY` | Movement analysis still shows the quote and the news, and states that the explanation is unavailable. Follow-up questions use the keyword planner and show the tool result without a model sentence |

## Run

```bash
./mvnw test
./mvnw compile exec:java -Dexec.args="--cli"
./mvnw compile exec:java -Dexec.args="--gui"
```

With no arguments, the process starts the interactive command-line interface. The window does not need an interactive terminal after it opens. Both interfaces use `data/market-intelligence.db`.

## Standalone jar and batch mode

`./mvnw -DskipTests package` writes a runnable jar at `target/Agent.jar`. The manifest `Main-Class` is `com.marketintel.Main`. Dependencies, including the SQLite driver, are inside that jar.

Run a task file from the repository root. This is the form the course asks for. It does not prompt:

```bash
./mvnw -DskipTests package
java -jar target/Agent.jar -LLMAPI -input task.txt
```

`task.txt` in the repository root is a working example. It signs in, prints the session, adds and removes a portfolio position, adds and removes a watchlist symbol, and logs out. Those commands stay on the local database. Market-data lines in that file are comments, so `./mvnw test` and this example do not call a live API. Delete the leading `#` on a `quote` or `news` line only after the matching key is exported.

The same verbs as the interactive terminal are accepted, one command per line. A blank line is skipped. A line that starts with `#` is a comment. A sentence that is not a verb is a follow-up, the same way the interactive terminal treats it. Results are printed to standard output and the process then exits. `logout` or `exit` ends the run. Later lines in the file are not executed.

### Options

| Option | Meaning |
| --- | --- |
| `--cli`, `-cli` | Interactive terminal. This is the default when nothing is piped |
| `--gui`, `-gui` | Swing window. Sign-in stays on that window. Do not combine it with `-input` |
| `-input`, `--input` `<file>` | Read commands from `file` and exit |
| `-input -` | Read commands from standard input and exit |
| `--batch`, `-batch` | Read commands from standard input and exit |
| `-c`, `--command` `<text>` | Run one command and exit. Repeat the flag for another command |
| `-LLMAPI`, `--LLMAPI`, `--llm` | Marks the run as an LLM run. It does not take a key. Movement notes still need `GEMINI_API_KEY` |
| `--guest`, `-guest` | Force the local demo account |
| `--user`, `-user` `<name>` | Use this account instead of the demo account |
| `--password`, `-password` `<value>` | Password for `--user`. Prefer `MI_PASSWORD` so the shell history stays empty |
| `--register`, `-register` | Create `--user` when that account is not already in the database |
| `--database`, `-database` `<path>` | SQLite file for this run. `MI_DATABASE` is the same setting |
| `--help`, `-h` | Print the option list and exit |

A pipe selects batch mode on its own. `-input -` reads standard input as well. `--cli` forces the interactive menu even when standard input is a pipe.

```bash
cat task.txt | java -jar target/Agent.jar
java -jar target/Agent.jar -c "portfolio"
java -jar target/Agent.jar --help
```

Exit status `0` means every command succeeded. `1` means at least one command failed and the rest were still attempted. `2` means the arguments, the file, or the sign-in could not be used.

### Batch sign-in

The interactive terminal still asks for a username and a password. Batch mode does not.

When `-input`, `-c`, `--batch`, or a pipe is used and no account is given, the process signs in as the local demo user `guest` with password `guest-demo`. The account is created in the SQLite file on first use. This is a row in the local database, not a remote login, and the password is not an API key. The run prints that it used the demo account. Give `--user` and `--password`, or export `MI_USERNAME` and `MI_PASSWORD`, to use a different account. `--register` creates that account the first time. `MI_GUEST=1` or `--guest` forces the demo account even if `MI_USERNAME` is set.

```bash
java -jar target/Agent.jar --user grader --password grader-demo --register -c "whoami"
export MI_USERNAME=grader
export MI_PASSWORD=grader-demo
java -jar target/Agent.jar -LLMAPI -input task.txt
```

Do not put `GEMINI_API_KEY` or any other provider key on the command line. `-LLMAPI` only records that the run expects LLM features. If the key is unset, the desk says so and still runs the other commands.

`java -jar target/Agent.jar` and `java -jar target/Agent.jar --gui` behave like `./mvnw compile exec:java` with `--cli` and `--gui`. An explicit `--guest` or `--user` before an interactive launch signs that session in and skips the menu.

## Command line

Sign in, then:

```text
help
whoami
quote NVDA
overview NVDA
compare NVDA MSFT
sector QQQ
geography QQQ
overlap QQQ SPY
news NVDA
statements NVDA
history NVDA
sentiment NVDA
why NVDA
why did microsoft fall
ask what about its sector exposure
portfolio
portfolio add NVDA 10 STOCK
portfolio remove NVDA
portfolio exposure
watchlist
watchlist add NVDA
watchlist remove NVDA
logout
exit
```

A leading slash still works. A sentence that is not one of these verbs is a follow-up.

Portfolio asset types are `STOCK`, `ETF`, and `OTHER`.

| Command | Result |
| --- | --- |
| `quote` | Last price, previous close, and percent change |
| `overview` | Name, exchange, currency, and industry label |
| `compare` | Difference between two percent changes |
| `sector` | Provider sector weights for one ETF |
| `geography` | Country weights for one ETF. See below |
| `overlap` | Shared holdings of two ETFs |
| `news` | Recent articles that mention the symbol |
| `statements` | Annual income, balance sheet, and cash flow from Financial Modeling Prep |
| `history` | Recent daily bars and the latest 14-day RSI from Twelve Data |
| `sentiment` | Latest SentiSense score. The label is this desk's band for that score |
| `why` | Quote, news, and a short Gemini note grounded in that evidence. `why MSFT` is the symbol form. A sentence such as `why did microsoft fall` is a follow-up, not a ticker |
| `ask` | Follow-up. With `GEMINI_API_KEY`, Gemini may choose one allowed action and write a short reply from the tool result. A bad or disallowed model reply falls back to keywords. Without the key, keywords are used. A pronoun such as "its" uses the last symbol stored for this user. Home and tape refreshes do not replace that symbol. Portfolio exposure is calculated in Java and is not narrated by the model |
| `portfolio exposure` | Sector weights of the signed-in portfolio by market value |
| `/quote` | Last price, previous close, and percent change |
| `/overview` | Name, exchange, currency, and industry label |
| `/compare` | Difference between two percent changes |
| `/sector` | Provider sector weights for one ETF |
| `/geography` | Country weights for one ETF. See below |
| `/overlap` | Shared holdings of two ETFs |
| `/news` | Recent articles that mention the symbol |
| `/statements` | Annual income, balance sheet, and cash flow from Financial Modeling Prep |
| `/history` | Recent daily bars and the latest 14-day RSI from Twelve Data |
| `/sentiment` | Latest SentiSense score. The label is this desk's band for that score |
| `/why` | Quote, news, and a short Gemini note grounded in that evidence. `WHY MSFT` is the symbol form. A sentence such as `why did microsoft fall` is a follow-up, not a ticker |
| `/ask` | Follow-up. With `GEMINI_API_KEY`, Gemini may choose one allowed action and write a short reply from the tool result. A greeting, "what can you do", or "say that more simply" continues the conversation from the last reply and does not fetch new data. A bad or disallowed model reply falls back to keywords. Without the key, keywords are used. A pronoun such as "its" uses the last symbol stored for this user. Home and tape refreshes do not replace that symbol. Portfolio exposure is calculated in Java and is not narrated by the model |
| `/portfolio exposure` | Sector weights of the signed-in portfolio by market value |

## Window

`./mvnw compile exec:java -Dexec.args="--gui"` opens the desk. Sign in, then type in the box at the bottom the way you would message someone. Enter sends. Shift+Enter starts a new line. The reply stays in the conversation on `5 CHAT`. Function keys still open the other screens.

| Key | Screen |
| --- | --- |
| F1 | Home |
| F2 | Research |
| F3 | Portfolio |
| F4 | Watchlist |
| F5 | Conversation |

The same screens are labeled `1 HOME` through `5 CHAT`. Home shows market value and day move together, a stacked allocation bar, and one row per position sorted by market value. Each priced row shows weight, value, day dollars, and the quote percent. Unpriced positions stay named and are left out of the total. A quote that fails names the reason under the figures. When every holding fails the same way, that reason is the note and the total stays a dash. When none can be priced and no reason came back, the note stays "NO POSITION COULD BE PRICED." The holding list scrolls, and the twelve function tiles stay on one row. Holdings refresh on the same 90-second cadence as the tape. A later refresh keeps the last totals until the new quotes return. The tape still slides index quotes, portfolio quotes, and a few headlines. Network and model calls run off the Swing event thread. Log out before another person uses the same window.

Sign-on and account creation are separate screens. The sign-on screen does not ask you to confirm the password.

The command line accepts the terminal verbs, with or without a leading slash:

```text
QUOTE NVDA
OVERVIEW NVDA
COMPARE NVDA MSFT
SECTOR QQQ
GEO QQQ
OVERLAP QQQ SPY
NEWS NVDA
STATEMENTS NVDA
HISTORY NVDA
SENTIMENT NVDA
WHY NVDA
why did microsoft fall
ASK what about its sector exposure
PORT
PORT ADD NVDA 10 STOCK
PORT REMOVE NVDA
EXPOSURE
WATCH ADD NVDA
HELP
LOGOUT
```

## Country and portfolio exposure

`geography QQQ` and `GEO QQQ` ask Finnhub for the fund's published country weights. The free plan refuses that report. The command then reads the ETF's holdings from Alpha Vantage and the headquarters country of each company from Finnhub, for at most the 25 largest reported holdings. Both keys are required for that fallback.

The weights are headquarters countries of those holdings. A holding with no profile is `Unknown`. Weight the provider did not assign is left unassigned and named in the note. A single stock such as `NVDA` has no holdings list, so it produces no country breakdown.

`portfolio exposure` and `EXPOSURE` value each signed-in position as quantity times the latest price. Currencies stay in separate books. A position with no price is excluded and named. ETF holdings are reported as look-through when the holding list is available.

## Limits

- Provider data can be delayed, incomplete, or rate-limited.
- A news match means the ticker was associated with the article. It does not show that the article caused the price move.
- Finnhub quotes include a last-trade time. Articles published after that time are marked. Alpha Vantage quotes have no trade time, and the screens say so.
- A follow-up can run only the actions on the planner allowlist. It cannot add or remove a position, and it will not run a sentence that tries to override the instructions.
- If `GEMINI_MODEL` is set to an older name such as `gemini-2.5-flash` or `gemini-3.8-flash`, unset it. The client default is `gemini-3.5-flash-lite`.
- Explanations are research notes, not a recommendation to buy or sell.

## Layout

Java 21, Maven, SQLite JDBC, BCrypt, Jackson, and JUnit 5.

```text
src/main/java/com/marketintel/
  agent/           follow-up planner, tools registry, reply text
  auth/            accounts and sessions
  persistence/     SQLite repositories
  providers/       DataProvider adapters, ProviderRouter, Gemini
  services/        validation, exposure arithmetic, conversation memory
  tools/           research tools
  gui/             Swing desk
  ui/              terminal, including the batch runner's command output
  bootstrap/       wiring, launch options, and the non-interactive sign-in
docs/stage2/uml/     Stage 2 PlantUML sources and rendered figures
docs/Stage1-pdfs/  rendered Stage 1 diagrams, kept for comparison
docs/stage2/stage2-report.pdf
```

The Stage 2 implementation report is `docs/stage2/stage2-report.pdf`. Diagram sources are in `docs/stage2/uml/`. Rendered Stage 2 figures are in `docs/stage2/uml/rendered/`.

## Stage 3 testing and validation

The Stage 2 demonstration of the window and the terminal is linked under [Demonstration video](#demonstration-video). Per-feature timestamps are in the Demonstration index of [docs/stage2/stage2-report.pdf](docs/stage2/stage2-report.pdf).

[Step-by-step execution trajectory](docs/stage3/execution-trajectory.md): commands, actual saved outputs, all 30 original agent turns across ten Cases, and separate before/after retests.

See [evaluation/README.md](evaluation/README.md) for Java 21 Docker build, stateful JSON evaluation, local preflight, and official KUMA runs. Stage 3 evidence and collaboration notes are under [docs/stage3](docs/stage3). The evaluation adapter calls the real conversational agent and isolates each Case in a fresh temporary database.

Stage 3 verification command: `./mvnw -B clean package`. Recorded result: **285 tests, 0 failures, 0 errors, 2 skipped**.

- [Local build and preflight](evaluation/README.md#build-and-local-verification)
- [Official KUMA evaluation](evaluation/README.md#official-cases)
- [Stage 3 report](docs/stage3/stage3-report.pdf)

The report uses [the LaTeX source](docs/stage3/stage3-report.tex). Section 1.7 contains the command/output execution trajectory and links to the full walkthrough. Build from `docs/stage3/` with `latexmk -pdf stage3-report.tex`.
