package com.shamoil.hamarakhata.ui.screens

import androidx.navigation.NavHostController
import com.shamoil.hamarakhata.data.LedgerRef

object Routes {
    const val HOME = "home"
    const val MONEY = "money"
    const val WATER = "water"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val LEDGER = "ledger/{type}/{id}"
    const val ADD = "add/{type}/{id}?edit={edit}"
    const val EXPENSE = "expense/{type}/{id}/{eid}"
    const val SETTLE = "settle/{type}/{id}?from={from}&to={to}&amount={amount}"
    const val GROUP_EDIT = "groupEdit?id={id}"
    const val BUYOUT = "buyout/{groupId}"
    const val EXCUSE = "excuse"

    val tabs = listOf(HOME, MONEY, WATER, INSIGHTS)
}

/** Typed helpers so screens never build route strings by hand. */
class Nav(val controller: NavHostController) {
    fun go(route: String) {
        if (route in Routes.tabs) {
            controller.navigate(route) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else controller.navigate(route)
    }

    fun back() { controller.popBackStack() }
    fun ledger(ref: LedgerRef) = go("ledger/${ref.routeType}/${ref.routeId}")
    fun addExpense(ref: LedgerRef, editId: String? = null) = go("add/${ref.routeType}/${ref.routeId}" + (editId?.let { "?edit=$it" } ?: ""))
    fun expense(ref: LedgerRef, id: String) = go("expense/${ref.routeType}/${ref.routeId}/$id")
    fun settle(ref: LedgerRef, from: String? = null, to: String? = null, amount: Long? = null) =
        go("settle/${ref.routeType}/${ref.routeId}?from=${from ?: ""}&to=${to ?: ""}&amount=${amount ?: 0}")
    fun groupEdit(id: String? = null) = go("groupEdit" + (id?.let { "?id=$it" } ?: ""))
    fun buyout(groupId: String) = go("buyout/$groupId")
    fun excuse() = go(Routes.EXCUSE)
}

fun refOf(type: String, id: String, flatId: String): LedgerRef = when (type) {
    "group" -> LedgerRef.Group(flatId, id)
    "pair" -> LedgerRef.Pair(flatId, id)
    else -> LedgerRef.Personal(id)
}
