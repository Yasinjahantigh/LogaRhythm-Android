package com.yasinjahantigh.logarhythm.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.ai.AiProvider

/**
 * AI_DATA category content for [SettingsScreen].
 * Call this inside a LazyColumn `item { }` block.
 */
@Composable
fun SettingsAiSection(
    viewModel: SettingsViewModel,
    aiSettings: com.yasinjahantigh.logarhythm.data.ai.AiSettings?,
    showAiDialog: Boolean,
    setShowAiDialog: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroup(title = stringResource(R.string.settings_category_ai)) {
            SettingsActionItem(
                title = stringResource(R.string.settings_ai_title),
                subtitle = if (aiSettings?.hasKey == true) {
                    stringResource(
                        R.string.settings_ai_configured,
                        stringResource(
                            if (aiSettings.provider == AiProvider.GEMINI) {
                                R.string.settings_ai_provider_gemini
                            } else {
                                R.string.settings_ai_provider_openai
                            }
                        )
                    )
                } else {
                    stringResource(R.string.settings_ai_not_configured)
                },
                icon = Icons.Filled.AutoAwesome,
                onClick = {
                    viewModel.resetAiTestState()
                    setShowAiDialog(true)
                },
                testTag = "settings_ai_item"
            )
        }
    }
}
