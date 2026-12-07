package com.example.accounting.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.accounting.AppContainer
import com.example.accounting.ui.account.AccountViewModel
import com.example.accounting.ui.chart.ChartViewModel
import com.example.accounting.ui.components.TransactionEditorViewModel
import com.example.accounting.ui.home.HomeViewModel
import com.example.accounting.ui.recurring.RecurringExpenseViewModel
import com.example.accounting.ui.settings.SettingsViewModel

class AccountingViewModelFactory(
    private val appContainer: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) ->
            HomeViewModel(appContainer) as T
        modelClass.isAssignableFrom(ChartViewModel::class.java) ->
            ChartViewModel(appContainer) as T
        modelClass.isAssignableFrom(AccountViewModel::class.java) ->
            AccountViewModel(appContainer) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
            SettingsViewModel(appContainer) as T
        modelClass.isAssignableFrom(TransactionEditorViewModel::class.java) ->
            TransactionEditorViewModel(appContainer) as T
        modelClass.isAssignableFrom(RecurringExpenseViewModel::class.java) ->
            RecurringExpenseViewModel(appContainer) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
