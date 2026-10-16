package com.ledgerly.app.data.export

import com.ledgerly.app.data.db.BudgetEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.ProfileEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.BudgetPeriod
import com.ledgerly.app.domain.model.TxType
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Pure JSON codec for the offline backup format. All parsing/validation happens
 * here so it can be unit tested on the JVM.
 */

data class ExportProfile(
    val profile: ProfileEntity,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val budgets: List<BudgetEntity>,
    val accounts: List<com.ledgerly.app.data.db.AccountEntity> = emptyList(),
    val transfers: List<com.ledgerly.app.data.db.TransferEntity> = emptyList(),
)

class BackupException(message: String) : Exception(message)

data class ParsedCategory(val name: String, val type: TxType, val icon: String, val colorArgb: Long, val isSystem: Boolean, val archived: Boolean)

data class ParsedTransaction(
    val categoryKey: String,
    val type: TxType,
    val amountMinor: Long,
    val dateEpochDay: Long,
    val note: String,
    val createdAt: Long,
    val accountName: String = "",
)

data class ParsedAccount(
    val name: String,
    val type: com.ledgerly.app.data.db.AccountType,
    val colorArgb: Long,
    val openingBalanceMinor: Long,
    val currencyCode: String,
    val archived: Boolean,
)

data class ParsedTransfer(
    val kind: com.ledgerly.app.data.db.TransferKind,
    val fromAccount: String?,
    val toAccount: String?,
    val amountMinor: Long,
    val dateEpochDay: Long,
    val note: String,
    val createdAt: Long,
    val toAmountMinor: Long? = null,
)

data class ParsedBudget(val categoryKey: String, val amountMinor: Long, val period: BudgetPeriod)

data class ParsedProfile(
    val name: String,
    val icon: String,
    val colorArgb: Long,
    val currencyCode: String,
    val createdAt: Long,
    val categories: List<ParsedCategory>,
    val transactions: List<ParsedTransaction>,
    val budgets: List<ParsedBudget>,
    val accounts: List<ParsedAccount> = emptyList(),
    val transfers: List<ParsedTransfer> = emptyList(),
)

data class ParsedBackup(
    val profiles: List<ParsedProfile>,
    var warnings: MutableList<String> = mutableListOf(),
)

object BackupCodec {

    /** v2 (schema v3): amounts at Money.SCALE = 1000; v1 files stored amounts at 1/100. */
    const val FILE_VERSION = 2

    /** Reserved category key marking a budget that spans ALL monthly spending. */
    const val OVERALL_KEY = "OVERALL"

    private val MIN_DAY = LocalDate.of(1970, 1, 1).toEpochDay()
    private val MAX_DAY = LocalDate.of(2200, 12, 31).toEpochDay()

    fun categoryKey(type: TxType, name: String): String = type.name + "|" + name.trim().lowercase()

    /** Normalizes keys read from older backups ("EXPENSE|Food") to the case-insensitive form. */
    fun normalizeKey(raw: String): String {
        val type = raw.substringBefore("|", "")
        val t = runCatching { TxType.valueOf(type) }.getOrNull() ?: return raw
        return categoryKey(t, raw.substringAfter("|"))
    }

    fun encode(profiles: List<ExportProfile>): String {
        val root = JSONObject()
        root.put("ledgerly_backup", true)
        root.put("file_version", FILE_VERSION)
        root.put("exported_at", System.currentTimeMillis())
        val arr = JSONArray()
        for (ep in profiles) {
            val p = ep.profile
            val profile = JSONObject()
            profile.put("name", p.name)
            profile.put("icon", p.icon)
            profile.put("color", p.colorArgb)
            profile.put("currency", p.currencyCode)
            profile.put("created_at", p.createdAt)

            val idToKey = ep.categories.associate { it.id to categoryKey(it.type, it.name) }
            val fallbackKey = categoryKey(TxType.EXPENSE, "Other")

            val categories = JSONArray()
            for (c in ep.categories.sortedBy { it.id }) {
                val j = JSONObject()
                j.put("name", c.name)
                j.put("type", c.type.name)
                j.put("icon", c.icon)
                j.put("color", c.colorArgb)
                j.put("system", c.isSystem)
                j.put("archived", c.archived)
                categories.put(j)
            }
            profile.put("categories", categories)

            val accountName = ep.accounts.associate { it.id to it.name }
            val accounts = JSONArray()
            for (a in ep.accounts.sortedBy { it.id }) {
                val j = JSONObject()
                j.put("name", a.name)
                j.put("type", a.type.name)
                j.put("color", a.colorArgb)
                j.put("opening", a.openingBalanceMinor)
                j.put("currency", a.currencyCode)
                j.put("archived", a.archived)
                accounts.put(j)
            }
            profile.put("accounts", accounts)

            val transfers = JSONArray()
            for (t in ep.transfers.sortedBy { it.id }) {
                val j = JSONObject()
                j.put("kind", t.kind.name)
                t.fromAccountId?.let { j.put("from", accountName[it]) }
                t.toAccountId?.let { j.put("to", accountName[it]) }
                j.put("amount", t.amountMinor)
                t.toAmountMinor?.let { j.put("to_amount", it) }
                j.put("date", t.dateEpochDay)
                j.put("note", t.note)
                j.put("created_at", t.createdAt)
                transfers.put(j)
            }
            profile.put("transfers", transfers)

            val txs = JSONArray()
            for (t in ep.transactions.sortedBy { it.id }) {
                val j = JSONObject()
                j.put("category", idToKey[t.categoryId] ?: fallbackKey)
                j.put("type", t.type.name)
                j.put("amount", t.amountMinor)
                j.put("date", t.dateEpochDay)
                j.put("note", t.note)
                j.put("created_at", t.createdAt)
                accountName[t.accountId]?.let { j.put("account", it) }
                txs.put(j)
            }
            profile.put("transactions", txs)

            val budgets = JSONArray()
            for (b in ep.budgets.sortedBy { it.id }) {
                val j = JSONObject()
                j.put("category", if (b.categoryId == null) OVERALL_KEY else (idToKey[b.categoryId] ?: fallbackKey))
                j.put("amount", b.amountMinor)
                j.put("period", b.period.name)
                budgets.put(j)
            }
            profile.put("budgets", budgets)

            arr.put(profile)
        }
        root.put("profiles", arr)
        return root.toString(2)
    }

    fun parse(raw: String): ParsedBackup {
        if (raw.isBlank()) throw BackupException("File is empty.")
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw BackupException("Not valid JSON: ${e.message}")
        }
        if (!root.optBoolean("ledgerly_backup", false)) {
            throw BackupException("This file is not a Ledgerly backup.")
        }
        val warningList = mutableListOf<String>()
        val profilesJson = root.optJSONArray("profiles") ?: JSONArray()
        val parsedProfiles = mutableListOf<ParsedProfile>()
        for (i in 0 until profilesJson.length()) {
            val pj = profilesJson.optJSONObject(i) ?: continue
            parsedProfiles += parseProfile(pj, warningList, if (root.optInt("file_version", 1) < 2) 10L else 1L)
        }
        val backup = ParsedBackup(parsedProfiles, warningList)
        if (backup.profiles.isEmpty()) warningList += "No profiles found in backup file."
        return backup
    }

    private fun parseProfile(pj: JSONObject, warnings: MutableList<String>, amountFactor: Long): ParsedProfile {
        val name = pj.optString("name", "").trim()
        if (name.isEmpty()) warnings += "Skipped a profile with an empty name."
        val currency = pj.optString("currency", "")
        if (currency.isEmpty()) warnings += "Profile '$name' has no currency; using default."

        val cats = mutableListOf<ParsedCategory>()
        val catsJson = pj.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until catsJson.length()) {
            val cj = catsJson.optJSONObject(i) ?: continue
            val cName = cj.optString("name", "").trim()
            if (cName.isEmpty()) { warnings += "Skipped an unnamed category in '$name'."; continue }
            val type = safeType(cj.optString("type", ""))
            if (type == null) { warnings += "Skipped category '$cName' in '$name' (bad type)."; continue }
            cats += ParsedCategory(
                name = cName,
                type = type,
                icon = cj.optString("icon", IconCatalog.OTHER.key).ifBlank { IconCatalog.OTHER.key },
                colorArgb = cj.optLong("color", 0xFF0EA5A4L),
                isSystem = cj.optBoolean("system", false),
                archived = cj.optBoolean("archived", false),
            )
        }

        val txs = mutableListOf<ParsedTransaction>()
        val txJson = pj.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txJson.length()) {
            val tj = txJson.optJSONObject(i) ?: continue
            val catKey = tj.optString("category", "").trim()
            val type = safeType(tj.optString("type", "")) ?: continue
            val amount = tj.optLong("amount", -1).takeIf { it >= 0 } ?: continue
            val date = tj.optLong("date", -1)
            if (catKey.isEmpty()) { warnings += "Skipped a transaction with no category in '$name'."; continue }
            if (date < MIN_DAY || date > MAX_DAY) { warnings += "Skipped a transaction in '$name' with an invalid date."; continue }
            txs += ParsedTransaction(
                categoryKey = normalizeKey(catKey),
                type = type,
                amountMinor = amount * amountFactor,
                dateEpochDay = date,
                note = tj.optString("note", ""),
                createdAt = tj.optLong("created_at", System.currentTimeMillis()),
                accountName = tj.optString("account", ""),
            )
        }

        val budgets = mutableListOf<ParsedBudget>()
        val budgetsJson = pj.optJSONArray("budgets") ?: JSONArray()
        for (i in 0 until budgetsJson.length()) {
            val bj = budgetsJson.optJSONObject(i) ?: continue
            val catKey = bj.optString("category", "").trim()
            val amount = bj.optLong("amount", -1).takeIf { it > 0 } ?: continue
            val periodName = bj.optString("period", BudgetPeriod.MONTHLY.name)
            val period = try { BudgetPeriod.valueOf(periodName) } catch (e: Exception) { BudgetPeriod.MONTHLY }
            if (catKey.isEmpty()) continue
            budgets += ParsedBudget(if (catKey.equals(OVERALL_KEY, ignoreCase = true)) catKey else normalizeKey(catKey), amount * amountFactor, period)
        }

        val accounts = mutableListOf<ParsedAccount>()
        val accJson = pj.optJSONArray("accounts") ?: JSONArray()
        for (i in 0 until accJson.length()) {
            val aj = accJson.optJSONObject(i) ?: continue
            val accName = aj.optString("name", "").trim()
            if (accName.isEmpty()) continue
            accounts += ParsedAccount(
                name = accName,
                type = runCatching { com.ledgerly.app.data.db.AccountType.valueOf(aj.optString("type", "OTHER")) }.getOrDefault(com.ledgerly.app.data.db.AccountType.OTHER),
                colorArgb = aj.optLong("color", 0xFF2F6B55L),
                openingBalanceMinor = aj.optLong("opening", 0) * amountFactor,
                currencyCode = aj.optString("currency", currency.ifEmpty { "USD" }),
                archived = aj.optBoolean("archived", false),
            )
        }
        val transfers = mutableListOf<ParsedTransfer>()
        val trJson = pj.optJSONArray("transfers") ?: JSONArray()
        for (i in 0 until trJson.length()) {
            val tj = trJson.optJSONObject(i) ?: continue
            val kind = runCatching { com.ledgerly.app.data.db.TransferKind.valueOf(tj.optString("kind", "TRANSFER")) }.getOrNull() ?: continue
            val amount = tj.optLong("amount", -1).takeIf { it > 0 } ?: continue
            transfers += ParsedTransfer(
                kind = kind,
                fromAccount = tj.optString("from", "").ifBlank { null },
                toAccount = tj.optString("to", "").ifBlank { null },
                amountMinor = amount * amountFactor,
                dateEpochDay = tj.optLong("date", 0),
                note = tj.optString("note", ""),
                createdAt = tj.optLong("created_at", System.currentTimeMillis()),
                toAmountMinor = if (tj.has("to_amount")) tj.optLong("to_amount") * amountFactor else null,
            )
        }
        return ParsedProfile(
            name = name.ifEmpty { "Imported" },
            icon = pj.optString("icon", IconCatalog.AV_WALLET.key).ifBlank { IconCatalog.AV_WALLET.key },
            colorArgb = pj.optLong("color", 0xFF0EA5A4L),
            currencyCode = currency.ifEmpty { "USD" },
            createdAt = pj.optLong("created_at", System.currentTimeMillis()),
            categories = cats,
            transactions = txs,
            budgets = budgets,
            accounts = accounts,
            transfers = transfers,
        )
    }

    private fun safeType(value: String): TxType? = when (value) {
        TxType.INCOME.name -> TxType.INCOME
        TxType.EXPENSE.name -> TxType.EXPENSE
        else -> null
    }
}