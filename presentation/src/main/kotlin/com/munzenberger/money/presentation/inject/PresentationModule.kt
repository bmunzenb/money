package com.munzenberger.money.presentation.inject

import com.munzenberger.money.core.account.CreateAccountUseCase
import com.munzenberger.money.core.account.GetAccountBalancesUseCase
import com.munzenberger.money.core.account.GetAccountGroupsUseCase
import com.munzenberger.money.core.account.GetAccountUseCase
import com.munzenberger.money.core.account.UpdateAccountUseCase
import com.munzenberger.money.core.category.CreateCategoryUseCase
import com.munzenberger.money.core.category.GetCategoriesUseCase
import com.munzenberger.money.core.category.GetCategoryGroupsUseCase
import com.munzenberger.money.core.category.GetCategoryPathUseCase
import com.munzenberger.money.core.category.GetCategoryUseCase
import com.munzenberger.money.core.category.UpdateCategoryUseCase
import com.munzenberger.money.core.demo.PopulateDemoDataUseCase
import com.munzenberger.money.core.payee.CreatePayeeUseCase
import com.munzenberger.money.core.payee.GetPayeeUseCase
import com.munzenberger.money.core.payee.GetPayeesUseCase
import com.munzenberger.money.core.payee.UpdatePayeeUseCase
import com.munzenberger.money.core.reconcile.GetCurrentStatementUseCase
import com.munzenberger.money.core.reconcile.GetReconciliationEntriesUseCase
import com.munzenberger.money.core.reconcile.StartReconciliationUseCase
import com.munzenberger.money.core.register.GetAccountRegisterUseCase
import com.munzenberger.money.core.register.GetCategoryRegisterUseCase
import com.munzenberger.money.core.register.GetPayeeRegisterUseCase
import com.munzenberger.money.core.transaction.CreateTransactionUseCase
import com.munzenberger.money.core.transaction.DeleteTransactionUseCase
import com.munzenberger.money.core.transaction.GetTransactionUseCase
import com.munzenberger.money.core.transaction.GetTransferEntryUseCase
import com.munzenberger.money.core.transaction.UpdateTransactionUseCase
import com.munzenberger.money.core.transaction.UpdateTransferUseCase
import com.munzenberger.money.presentation.AppViewModel
import com.munzenberger.money.presentation.accounts.AccountSettingsViewModel
import com.munzenberger.money.presentation.accounts.AccountListViewModel
import com.munzenberger.money.presentation.categories.CategoryListViewModel
import com.munzenberger.money.presentation.categories.CategoryRegisterViewModel
import com.munzenberger.money.presentation.categories.CategorySettingsViewModel
import com.munzenberger.money.presentation.database.MoneyRepositoryController
import com.munzenberger.money.presentation.menu.AppMenuBarViewModel
import com.munzenberger.money.presentation.navigation.Navigator
import com.munzenberger.money.presentation.payees.PayeeRegisterViewModel
import com.munzenberger.money.presentation.payees.PayeeListViewModel
import com.munzenberger.money.presentation.payees.PayeeSettingsViewModel
import com.munzenberger.money.presentation.preferences.UserPreferences
import com.munzenberger.money.presentation.rail.AppNavigationRailViewModel
import com.munzenberger.money.presentation.reconcile.BalanceAccountViewModel
import com.munzenberger.money.presentation.reconcile.ReconcileAccountViewModel
import com.munzenberger.money.presentation.register.AccountRegisterViewModel
import com.munzenberger.money.presentation.toolbar.AppToolbarViewModel
import com.munzenberger.money.presentation.transactions.TransactionDetailsViewModel
import com.munzenberger.money.presentation.transactions.TransferDetailsViewModel
import com.munzenberger.money.presentation.welcome.WelcomeViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val presentationModule = module {
    // The app module supplies the MoneyRepositoryConnectorFactory for its data implementation.
    single { MoneyRepositoryController(get(), get()) }
    single { Navigator() }
    single { UserPreferences() }

    factory { CreateAccountUseCase() }
    factory { GetAccountRegisterUseCase() }
    factory { GetAccountBalancesUseCase() }
    factory { GetAccountGroupsUseCase() }
    factory { GetAccountUseCase() }
    factory { GetCurrentStatementUseCase() }
    factory { GetReconciliationEntriesUseCase() }
    factory { StartReconciliationUseCase() }
    factory { UpdateAccountUseCase() }
    factory { CreateTransactionUseCase() }
    factory { DeleteTransactionUseCase() }
    factory { UpdateTransactionUseCase() }
    factory { UpdateTransferUseCase() }
    factory { GetTransactionUseCase() }
    factory { GetTransferEntryUseCase() }
    factory { CreateCategoryUseCase() }
    factory { GetCategoriesUseCase() }
    factory { GetCategoryGroupsUseCase() }
    factory { GetCategoryUseCase() }
    factory { GetCategoryPathUseCase() }
    factory { GetCategoryRegisterUseCase() }
    factory { UpdateCategoryUseCase() }
    factory { CreatePayeeUseCase() }
    factory { GetPayeeUseCase() }
    factory { GetPayeeRegisterUseCase() }
    factory { GetPayeesUseCase() }
    factory { UpdatePayeeUseCase() }
    factory { PopulateDemoDataUseCase() }

    viewModel { AppViewModel(get(), get()) }
    viewModel { WelcomeViewModel(get()) }
    viewModel { AccountListViewModel(get(), get(), get(), get(), get()) }
    viewModel { params -> AccountSettingsViewModel(params.get(), get(), get(), get(), get(), get()) }
    viewModel { CategoryListViewModel(get(), get(), get(), get()) }
    viewModel { params -> CategorySettingsViewModel(params.get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { params -> CategoryRegisterViewModel(params.get(), get(), get(), get(), get(), get()) }
    viewModel { PayeeListViewModel(get(), get(), get()) }
    viewModel { params -> PayeeSettingsViewModel(params.get(), get(), get(), get(), get(), get()) }
    viewModel { params -> PayeeRegisterViewModel(params.get(), get(), get(), get(), get()) }
    viewModel { AppNavigationRailViewModel(get()) }
    viewModel { AppToolbarViewModel(get()) }
    viewModel { AppMenuBarViewModel(get()) }
    viewModel { params -> AccountRegisterViewModel(params.get(), get(), get(), get(), get(), get()) }
    viewModel { params -> BalanceAccountViewModel(params.get(), get(), get(), get(), get(), get()) }
    viewModel { params -> ReconcileAccountViewModel(params.get()) }
    viewModel { params -> TransactionDetailsViewModel(params.get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { params -> TransferDetailsViewModel(params.get(), get(), get(), get(), get()) }
}
