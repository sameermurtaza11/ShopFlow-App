package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.LocalAppStrings

data class LanguageOption(
    val code: String,
    val label: String,
    val badge: String,
    val directionNote: String,
    val testTag: String
)

val BizoraLanguageOptions = listOf(
    LanguageOption(
        code = "en",
        label = "English",
        badge = "EN",
        directionNote = "LTR",
        testTag = "lang_option_en"
    ),
    LanguageOption(
        code = "ur",
        label = "اردو",
        badge = "اردو",
        directionNote = "RTL",
        testTag = "lang_option_ur"
    ),
    LanguageOption(
        code = "ro_ur",
        label = "Roman Urdu + English",
        badge = "RO",
        directionNote = "LTR",
        testTag = "lang_option_ro_ur"
    )
)

/**
 * Shared quick language dropdown used in both Onboarding and Main Dashboard.
 * Always displays all three curated languages with a checkmark next to the active selection.
 */
@Composable
fun LanguageDropdownButton(
    currentCode: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    showIcon: Boolean = true,
    testTag: String = "quick_language_button"
) {
    val s = LocalAppStrings.current
    var expanded by remember { mutableStateOf(false) }
    val active = BizoraLanguageOptions.firstOrNull { it.code == currentCode } ?: BizoraLanguageOptions.first()

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = containerColor,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable { expanded = true }
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (showIcon) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = s.selectLanguage,
                        tint = contentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = active.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("language_dropdown_menu")
        ) {
            BizoraLanguageOptions.forEach { option ->
                val isSelected = option.code == active.code
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = option.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = option.directionNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelect(option.code)
                    },
                    modifier = Modifier.testTag(option.testTag)
                )
            }
        }
    }
}

/**
 * Shared full-width selectable language list used inside Settings and Onboarding shop creation.
 */
@Composable
fun LanguageSelectorList(
    currentCode: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BizoraLanguageOptions.forEach { option ->
            val selected = currentCode == option.code
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { onSelect(option.code) }
                    .testTag("lang_${option.code}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (option.directionNote == "RTL") "Right-to-Left (RTL)" else "Left-to-Right (LTR)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
