package com.munzenberger.money.desktop.navigation

import com.munzenberger.money.desktop.accounts.AccountSettingsScreen
import com.munzenberger.money.desktop.accounts.AccountListScreen
import com.munzenberger.money.desktop.categories.CategoryRegisterScreen
import com.munzenberger.money.desktop.categories.CategoryListScreen
import com.munzenberger.money.desktop.categories.CategorySettingsScreen
import com.munzenberger.money.desktop.payees.PayeeRegisterScreen
import com.munzenberger.money.desktop.payees.PayeeListScreen
import com.munzenberger.money.desktop.payees.PayeeSettingsScreen
import com.munzenberger.money.desktop.reconcile.BalanceAccountScreen
import com.munzenberger.money.desktop.reconcile.ReconcileAccountScreen
import com.munzenberger.money.desktop.register.AccountRegisterScreen
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.desktop.theme.Spacing
import com.munzenberger.money.desktop.transactions.TransactionDetailsScreen
import com.munzenberger.money.desktop.transactions.TransactionSplitScreen
import com.munzenberger.money.desktop.transactions.TransferDetailsScreen
import com.munzenberger.money.desktop.welcome.WelcomeScreen
import com.munzenberger.money.presentation.navigation.Route
import javafx.geometry.Insets
import javafx.scene.Parent
import javafx.scene.control.Label
import javafx.scene.layout.StackPane

// Exhaustive, so adding a Route fails to compile until it's mapped to a screen here, shown in the content pane or in
// a dialog.
val navigationRouter: (route: Route, scope: ScreenScope) -> Destination = { route, scope ->
    when (route) {
        Route.Welcome -> Destination.Screen(WelcomeScreen(scope))
        Route.AccountList -> Destination.Screen(AccountListScreen(scope))
        is Route.NewAccount -> AccountSettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("new_account_title"), screen::onCloseRequest)
        }
        is Route.AccountSettings -> AccountSettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("account_settings_title"), screen::onCloseRequest)
        }
        is Route.AccountRegister -> Destination.Screen(AccountRegisterScreen(scope, route))
        is Route.BalanceAccount -> BalanceAccountScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("balance_account_title"), screen::onCloseRequest)
        }
        is Route.ReconcileAccount -> Destination.Screen(ReconcileAccountScreen(scope, route))
        is Route.NewTransaction -> TransactionDetailsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("new_transaction_title"), screen::onCloseRequest)
        }
        is Route.TransactionDetails -> TransactionDetailsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("transaction_details_title"), screen::onCloseRequest)
        }
        is Route.TransactionSplit -> TransactionSplitScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("transaction_split_title"), screen::onCloseRequest)
        }
        is Route.TransferDetails -> TransferDetailsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("transfer_details_title"), screen::onCloseRequest)
        }
        Route.CategoryList -> Destination.Screen(CategoryListScreen(scope))
        is Route.NewCategory -> CategorySettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("new_category_title"), screen::onCloseRequest)
        }
        is Route.CategorySettings -> CategorySettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("category_settings_title"), screen::onCloseRequest)
        }
        is Route.CategoryRegister -> Destination.Screen(CategoryRegisterScreen(scope, route))
        Route.PayeeList -> Destination.Screen(PayeeListScreen(scope))
        is Route.NewPayee -> PayeeSettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("new_payee_title"), screen::onCloseRequest)
        }
        is Route.PayeeSettings -> PayeeSettingsScreen(scope, route).let { screen ->
            Destination.Dialog(screen, strings.getString("payee_settings_title"), screen::onCloseRequest)
        }
        is Route.PayeeRegister -> Destination.Screen(PayeeRegisterScreen(scope, route))
        Route.Portfolio -> Destination.Screen(placeholderScreen(route))
        Route.Schedule -> Destination.Screen(placeholderScreen(route))
    }
}

// Stands in for a route's screen until it has one, showing the route so it's clear where navigation went.
private fun placeholderScreen(route: Route): Parent = StackPane(Label(route.toString())).apply {
    padding = Insets(Spacing.SCREEN_PADDING)
}
