# MKS Store
Goal: Billing, stock, credit and daily-report app for his akka's grocery shop (MKS Store).
Users: His sister (shop owner) on Redmi 10 / Redmi Note 10; later maybe a second phone (family/staff).
Stack: Android, Kotlin, Jetpack Compose (BOM 2024.12.01), Room 2.6.1, minSdk 26, compileSdk 35.
Repo / live link: github.com/mydeen144/mks-store-app (public, APK releases + auto-update). Old repo mydeen144/MKS-store- stays private.
Build: GitHub Actions `.github/workflows/build.yml` runs on every push to main → signed APK release → app auto-updates. versionName = 1.<build number>. Changes only to *.md or .github/ do not trigger a build (run it manually from Actions if needed).

## Requirements
- Everything free: no paid server, one phone, Google Drive backup, data stays on phone.
- Tamil + English UI; voice entry that understands natural speech (no fixed phrases), works without any AI API.
- Billing with margin-based selling price, change calculation, sell by amount ("10 ரூபாய்க்கு பருப்பு" → qty).
- Lot pricing ("கத்திரிக்காய் 2.5 கிலோ 100 ரூபா" → per-kg buy and sell rate). Daily-changing vegetable prices.
- Credit given/taken, stock with reorder list, home-use entries deducted from profit.
- WhatsApp bill only when balance is pending. Thermal printer bills. UPI QR (UPI ID in Settings).
- Day In / Day Out daily (drawer count, A-to-Z day report).
- Modern Apple-style UI, GPay-blue theme (not green), animations, small APK, low battery, strong security.

## Structure
- `data/` Room: Entities, MksDao, AppDatabase, Repo
- `domain/` logic: Pricing, VoiceParser, Lexicon, Catalog, Credit, Accounts, ItemCode, Festivals
- `ui/` App, Theme, Components, Logo, ThermalPrinter, Share, DayReport, Undo, UpdateUi, HandoverUi, Scan
- `ui/screens/` Home, Billing, Payment, Credit, Stock, Report, Day, Settings, Setup, Lock, Pickers, More
- `security/` Secure, Backup, Drive, Handover, Updater
- `work/Reminders.kt`
- `app/src/test/.../LogicTest.kt` (40 unit tests)

## Done ✅
- Billing (Tiles is the default bill mode; fruit hidden unless turned on in Settings), payment screen, change
- Voice entry with heard-text, Tamil/English lexicon, voice parser
- Lot pricing, credit screens with overdue colouring, contact picker, UPI
- Stock screens, reports (Today / 7 days / This month)
- Day In / Day Out + day report, dashboard, animated logo intro
- PIN lock, Drive backup, handover to a second phone (one phone at a time, with data)
- Thermal printer, WhatsApp share, auto-update from GitHub releases, reminders

## To-do ⏳ (top = next)
- Verify on akka's phone: multi-item daily price by voice (buy + sell), edit/delete everywhere, printable bill layout
- Landing page for the app
- Idea stage: sell the app to other shops commercially

## Decisions
- 2026-11 No paid server or sync; Drive backup only, because everything must be free.
- 2026-11 Core voice understanding must not depend on Gemini or any AI API, so the app keeps working if the API stops.
- 2026-11 Second phone = handover with data, no live sync; no staff restrictions for now.
- 2026-11 Apple-style layout + GPay-blue colours (no green as main colour).

## Last session (2026-12-03)
- Log created from repo structure + earlier chats. Last code commit (2026-12-01): Tiles as default bill mode, fruit hidden unless enabled.
- Next: tell Claude what akka reported after using the latest APK, then pick the top To-do.
