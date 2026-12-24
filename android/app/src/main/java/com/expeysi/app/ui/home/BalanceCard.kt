package com.expeysi.app.ui.home

import com.expeysi.app.data.ledger.AccountSummary

/**
 * Чистая логика видимой части карточки баланса: фильтр по выбранной валюте,
 * итог по тем же счетам и свёрнутый/развёрнутый список.
 */
object BalanceCard {

    const val COLLAPSED_LIMIT = 3

    /** Счета выбранной валюты в порядке каталога; порядок не пересортировывается. */
    fun accountsForCurrency(accounts: List<AccountSummary>, currency: String): List<AccountSummary> =
        accounts.filter { it.currency == currency }

    /** Итог карточки — сумма балансов тех же отфильтрованных счетов, без конвертации. */
    fun totalMinor(accounts: List<AccountSummary>, currency: String): Long =
        accountsForCurrency(accounts, currency).sumOf { it.balanceMinor }

    fun visibleCount(total: Int, expanded: Boolean): Int =
        if (expanded || total <= COLLAPSED_LIMIT) total else COLLAPSED_LIMIT

    /** Сколько счетов скрыто строкой «Ещё N»; null — строки нет. */
    fun moreCount(total: Int, expanded: Boolean): Int? =
        if (!expanded && total > COLLAPSED_LIMIT) total - COLLAPSED_LIMIT else null

    fun showLess(total: Int, expanded: Boolean): Boolean = expanded && total > COLLAPSED_LIMIT

    /** «Добавить счёт» показывается после счетов (и в развёрнутом списке перед «Свернуть»). */
    fun showAdd(total: Int, expanded: Boolean, canAdd: Boolean): Boolean =
        canAdd && (expanded || total <= COLLAPSED_LIMIT)
}
