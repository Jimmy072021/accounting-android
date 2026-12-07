package com.example.accounting

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.accounting.ui.navigation.AccountingApp
import com.example.accounting.ui.theme.AccountingTheme

class MainActivity : ComponentActivity() {

    private var openAddTransactionTrigger by mutableIntStateOf(0)
    private var openStocksTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeQuickIntents(intent)

        val appContainer = (application as AccountingApplication).container
        applyScreenPrivacyFlag(appContainer.screenPrivacyEnabled.value)

        setContent {
            val selectedTheme by appContainer.selectedTheme.collectAsStateWithLifecycle()
            val screenPrivacyEnabled by appContainer.screenPrivacyEnabled.collectAsStateWithLifecycle()

            LaunchedEffect(screenPrivacyEnabled) {
                applyScreenPrivacyFlag(screenPrivacyEnabled)
            }

            AccountingTheme(theme = selectedTheme) {
                AccountingApp(
                    appContainer = appContainer,
                    openAddTransactionTrigger = openAddTransactionTrigger,
                    openStocksTrigger = openStocksTrigger
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeQuickIntents(intent)
    }

    private fun applyScreenPrivacyFlag(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun consumeQuickIntents(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_ADD_TRANSACTION, false) == true) {
            intent.removeExtra(EXTRA_OPEN_ADD_TRANSACTION)
            openAddTransactionTrigger += 1
        }
        if (intent?.getBooleanExtra(EXTRA_OPEN_STOCKS, false) == true) {
            intent.removeExtra(EXTRA_OPEN_STOCKS)
            openStocksTrigger += 1
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TRANSACTION = "com.example.accounting.extra.OPEN_ADD_TRANSACTION"
        const val EXTRA_OPEN_STOCKS = "com.example.accounting.extra.OPEN_STOCKS"
    }
}
