package com.ledgerly.app.data.db

import androidx.room.TypeConverter
import com.ledgerly.app.domain.model.BudgetPeriod
import com.ledgerly.app.domain.model.TxType

class Converters {
    @TypeConverter
    fun txTypeToString(value: TxType): String = value.name

    @TypeConverter
    fun stringToTxType(value: String): TxType = TxType.valueOf(value)

    @TypeConverter
    fun budgetPeriodToString(value: BudgetPeriod): String = value.name

    @TypeConverter
    fun stringToBudgetPeriod(value: String): BudgetPeriod = BudgetPeriod.valueOf(value)

    @TypeConverter
    fun accountTypeToString(value: AccountType): String = value.name

    @TypeConverter
    fun stringToAccountType(value: String): AccountType = runCatching { AccountType.valueOf(value) }.getOrDefault(AccountType.OTHER)

    @TypeConverter
    fun transferKindToString(value: TransferKind): String = value.name

    @TypeConverter
    fun stringToTransferKind(value: String): TransferKind = TransferKind.valueOf(value)

    @TypeConverter
    fun frequencyToString(value: Frequency): String = value.name

    @TypeConverter
    fun stringToFrequency(value: String): Frequency = Frequency.valueOf(value)

    @TypeConverter
    fun debtDirectionToString(value: DebtDirection): String = value.name

    @TypeConverter
    fun stringToDebtDirection(value: String): DebtDirection = DebtDirection.valueOf(value)
}
