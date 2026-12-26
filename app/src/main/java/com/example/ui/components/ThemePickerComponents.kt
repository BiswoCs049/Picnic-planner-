package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.isPicnicDarkTheme
import com.example.ui.theme.paletteFor
import com.example.ui.theme.typographySpecFor

/**
 * Responsive visual theme selector displaying all 16 distinct themes.
 * Uses 1 column on narrow screens (< 360.dp) and 2 columns on wider screens.
 * Each card previews that theme's own colors, 4-swatch strip, category badge,
 * description, and heading/body font pairing.
 */
@Composable
fun ThemePickerGrid(
    selectedTheme: AppTheme,
    onSelectTheme: (AppTheme) -> Unit,
    previewTheme: AppTheme? = null,
    onPreviewTheme: ((AppTheme) -> Unit)? = null,
    onResetDefault: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeHighlighted = previewTheme ?: selectedTheme
    val isDark = isPicnicDarkTheme()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (previewTheme != null && previewTheme != selectedTheme && onPreviewTheme != null) {
            val previewPalette = paletteFor(previewTheme)
            val previewScheme = if (isDark) previewPalette.darkScheme else previewPalette.lightScheme
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = previewScheme.primaryContainer,
                border = BorderStroke(1.dp, previewScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("theme_live_preview_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = previewScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Previewing: ${previewTheme.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = previewScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSelectTheme(previewTheme) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = previewScheme.primary,
                                contentColor = previewScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("theme_apply_preview_button")
                        ) {
                            Text("Apply Theme", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { onPreviewTheme(selectedTheme) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("theme_cancel_preview_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 340.dp) 2 else 1
            val rows = AppTheme.entries.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { theme ->
                            ThemePreviewCard(
                                theme = theme,
                                isSelected = selectedTheme == theme,
                                isPreviewing = activeHighlighted == theme && previewTheme != null && previewTheme != selectedTheme,
                                isDark = isDark,
                                onClick = {
                                    if (onPreviewTheme != null) {
                                        onPreviewTheme(theme)
                                    } else {
                                        onSelectTheme(theme)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size < columns) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (onResetDefault != null) {
            OutlinedButton(
                onClick = onResetDefault,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("theme_reset_default_button")
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Reset to Default Theme (${AppTheme.DEFAULT.label})",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewCard(
    theme: AppTheme,
    isSelected: Boolean,
    isPreviewing: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = paletteFor(theme)
    val scheme = if (isDark) palette.darkScheme else palette.lightScheme
    val typo = typographySpecFor(theme)
    val cornerRadius = (16f * palette.cornerRadiusScale.coerceIn(0.6f, 1.3f)).dp
    val cardShape = RoundedCornerShape(cornerRadius)
    val cardGradient = if (isDark) palette.darkBgGradient else palette.lightBgGradient

    Surface(
        shape = cardShape,
        color = scheme.surface,
        border = BorderStroke(
            width = when {
                isSelected -> 2.5.dp
                isPreviewing -> 2.dp
                else -> palette.borderWidthDp.dp
            },
            color = when {
                isSelected -> scheme.primary
                isPreviewing -> palette.swatchSecondary
                else -> scheme.outline
            }
        ),
        modifier = modifier
            .heightIn(min = 148.dp)
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag("theme_option_${theme.id}")
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(cardGradient))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = scheme.primaryContainer
                ) {
                    Text(
                        text = theme.category,
                        fontFamily = typo.uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = scheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                if (isSelected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "${theme.label} theme selected",
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Theme title in its OWN heading font
            Text(
                text = theme.label,
                fontFamily = typo.headingFont,
                fontWeight = typo.headingWeight,
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                letterSpacing = typo.headingLetterSpacing,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Short description in its OWN body font
            Text(
                text = theme.subtitle,
                fontFamily = typo.bodyFont,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Font pairing preview pill
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = scheme.surface.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, scheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Aa",
                        fontFamily = typo.headingFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = scheme.primary
                    )
                    Text(
                        text = if (typo.headingFontName == typo.bodyFontName) {
                            typo.headingFontName
                        } else {
                            "${typo.headingFontName} / ${typo.bodyFontName}"
                        },
                        fontFamily = typo.bodyFont,
                        fontSize = 9.5.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 4-color swatch strip matching the reference cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                palette.swatches.forEach { swatchColor ->
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    )
                }
            }
        }
    }
}

/**
 * Compact horizontal pill row for quick theme switching on Sign-In / Auth screens.
 */
@Composable
fun CompactThemeChipRow(
    selectedTheme: AppTheme,
    onSelectTheme: (AppTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AppTheme.entries.forEach { theme ->
            val palette = paletteFor(theme)
            val typo = typographySpecFor(theme)
            val isSelected = selectedTheme == theme
            FilterChip(
                selected = isSelected,
                onClick = { onSelectTheme(theme) },
                label = {
                    Text(
                        text = theme.label,
                        fontFamily = typo.uiFont,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(palette.swatchPrimary, palette.swatchSecondary)
                                )
                            )
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    selectedBorderColor = palette.swatchPrimary,
                    borderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("auth_theme_chip_${theme.id}")
            )
        }
    }
}
