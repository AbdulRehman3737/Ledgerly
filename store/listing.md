# Ledgerly: Google Play listing kit

Everything Play Console asks for, ready to paste. Character limits are Play's; counts are checked.
Graphics live next to this file (`screenshots/`, `feature-graphic.png`, `icon-512.png`).

## Store listing

**App name** (≤30): `Ledgerly: Private Budget App`

**Short description** (≤80):
`Offline expense & budget tracker. No account, no ads. Imports Money Manager.`

**Full description** (≤4000):

```
Ledgerly is a calm, private money tracker that lives entirely on your phone.

No account. No ads. No tracking. Your ledger never leaves your device unless you export it.

LOG IN SECONDS
• Add an expense or income in a couple of taps, with a built-in calculator
• Tag with #hashtags in the note, attach a receipt photo, search everything later
• Recurring bills and salary post themselves
• A home-screen widget and an "Add" shortcut for the fastest entry

SEE WHERE IT GOES
• A clean dashboard for this month: spent, left, and how fast you're going
• Category breakdowns, month-on-month changes, unusual spends and no-spend days
• A shareable monthly recap card

BUDGETS THAT WORK
• Per-category and overall budgets, with suggestions from your own history
• Gentle alerts at 80% and 100%

ALL YOUR MONEY IN ONE PLACE
• Cash, bank and card accounts with balances and transfers
• Multiple currencies with your own exchange rates
• Debts and loans with partial payments, and savings goals with a monthly pace

SWITCHING FROM MONEY MANAGER?
Export your history as .xlsx and import it into Ledgerly in one step. Importing the same file twice never doubles anything. You can export back to the same format at any time, so you're never locked in.

PRIVATE BY DESIGN
• Everything is stored on your phone
• Optional app lock with fingerprint, face or device PIN, and screenshot blocking
• Backups go only where you choose, and can be encrypted with a passphrase
• Daily automatic backups to a folder you pick

LEDGERLY PRO
One payment, yours forever. No subscription. Pro adds home-screen widgets, multiple currencies, receipt photos, debts and goals, the deeper insights and monthly recap, and daily automatic backups. Everything else is free, with no limits on entries, accounts or budgets.
```

**App category**: Finance
**Tags** (pick up to 5 in Console): Budget, Expense tracker, Personal finance, Money manager, Bill tracker
**Contact email**: your public support address (the privacy page uses the one in `portfolio/lib/profile.ts`)
**Privacy policy URL**: `https://<portfolio-domain>/ledgerly/privacy`
**Website** (optional): `https://<portfolio-domain>/ledgerly`

## Graphics
| Asset | File | Play requirement |
|---|---|---|
| App icon | `icon-512.png` | 512×512 PNG, 32-bit |
| Feature graphic | `feature-graphic.png` | 1024×500, no alpha |
| Phone screenshots | `screenshots/01-…png` … | 2–8, 1080px+ on the short side, 16:9 to 9:16 |

Upload the screenshots in file order: the first three show in search results.

## Data safety

Ledgerly itself collects and sends nothing. The one thing that touches the network is Google Play's
Billing Library, included to sell Pro. Google's guidance lists "Uses Google Play's Billing Library" as an
example of accessing **financial info**, but doesn't spell out which data types to declare. Declaring it
conservatively is the safe choice: an under-declaration can get the app removed, an honest one can't.

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **Yes** |
| Is all of the user data collected by your app encrypted in transit? | **Yes** (Play Billing uses TLS) |
| Do you provide a way for users to request that their data is deleted? | **Yes**: Settings → Erase all data deletes everything on the device; Ledgerly holds no copy elsewhere |

Data types (all others: not collected, not shared):

| Type | Collected | Shared | Optional? | Purpose |
|---|---|---|---|---|
| Financial info → Purchase history | Yes (by Google Play Billing, only if the user buys Pro) | No | Optional | App functionality (unlocking Pro) |
| App info and performance → Diagnostics | Yes (Billing Library's own diagnostics to Google) | No | Required | App functionality |

Do **not** declare the user's transactions, accounts or notes: they never leave the device, and
on-device-only processing isn't "collection" under Play's definition.

If Google later publishes a Billing Library disclosure table, follow it instead and update the privacy page
to match.

## App content

- **Ads**: No ads.
- **App access**: All functionality is available without special access. (Pro can be shown to the reviewer as a
  feature list; no login exists.)
- **Content rating** (IARC questionnaire): category *Utility, Productivity, Communication, or Other*. Answer **No** to
  violence, sexuality, language, controlled substances, gambling, user interaction/chat, sharing location, and digital
  purchases **Yes** (it has an in-app purchase). Expected rating: Everyone / PEGI 3.
- **Target audience**: 18 and over. (Keeps the app out of the Families policy; personal finance is an adult tool.)
- **News app**: No. **Government app**: No. **Financial features declaration**: none of the listed regulated features
  (no loans, banking, crypto, trading, money transfer). Declare "My app doesn't provide any financial features" if
  Console asks; Ledgerly is a personal record-keeping tool.
- **Health apps**: No.

## In-app product
| Field | Value |
|---|---|
| Product ID | `ledgerly_pro` (must match the code) |
| Type | One-time, non-consumable |
| Name | Ledgerly Pro |
| Description | Widgets, multiple currencies, receipt photos, debts and goals, deeper insights and monthly recap, daily automatic backups. One payment, no subscription. |
| Default price | USD 4.99, then "Set prices" → use Play's local-price templates |

Products can only be created after a build containing the Billing Library has been uploaded to a test track.

## Release notes, version 1.0.0 (≤500)
```
First release. Track spending and income, budgets, accounts and transfers, recurring entries, insights, and a one-step import from Money Manager. Everything stays on your phone.
```

## Closed-test checklist (new personal accounts: 12+ testers for 14 days)
1. Create the app, fill this listing, upload the signed AAB (`./gradlew bundleRelease` with `keystore.properties`) to **Closed testing**.
2. Add the testers (a Google Group is easiest) and share the opt-in link.
3. Create `ledgerly_pro`, add the testers as **license testers** (Settings → License testing) so test purchases are free.
4. Ask testers to open the app on most days; push at least one update during the 14 days.
5. After 14 days with 12+ opted-in testers, apply for production access from the Dashboard.
