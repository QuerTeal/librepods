package me.kavishdevar.librepods.presentation.components

import me.kavishdevar.librepods.presentation.theme.AppleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.Wallpapers.GREEN_DOMINATED_EXAMPLE
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.kavishdevar.librepods.presentation.theme.DesignSystem
import me.kavishdevar.librepods.presentation.theme.LibrePodsTheme
import me.kavishdevar.librepods.presentation.theme.LocalDesignSystem
import me.kavishdevar.librepods.presentation.theme.sectionHeader
import me.kavishdevar.librepods.presentation.theme.LocalOneUI
import me.kavishdevar.librepods.presentation.theme.AppleColors
import me.kavishdevar.librepods.presentation.theme.AppleMetrics
import me.kavishdevar.librepods.presentation.theme.AppleText

@Composable
fun StyledList(
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    content: @Composable StyledListScope.() -> Unit
) {
    val scope = StyledListScope()
    scope.content()

    if (LocalOneUI.current) {
        Column(modifier = modifier) {
            title?.let { OneUICategoryHeader(it) }
            OneUICard {
                scope.items.forEachIndexed { index, item -> item(index, scope.items.size) }
            }
            description?.let { OneUIFooter(it) }
        }
        return
    }

    val m3eEnabled = LocalDesignSystem.current == DesignSystem.Material

    Column (modifier = modifier) {
        title?.let {
            if (!m3eEnabled) {
                AppleSectionHeader(it)
                return@let
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(top = 4.dp, bottom = 12.dp)
            ) {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmallEmphasized
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (m3eEnabled) Color.Transparent else MaterialTheme.colorScheme.surface, if (m3eEnabled) RoundedCornerShape(24.dp) else AppleShape(AppleMetrics.CardRadius))
                .clip(if (m3eEnabled) RoundedCornerShape(24.dp) else AppleShape(AppleMetrics.CardRadius))
        ) {
            if (m3eEnabled && description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(0.8f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            scope.items.forEachIndexed { index, item ->
                item(index, scope.items.size)
            }
            Spacer(modifier = Modifier.height(if(m3eEnabled) 4.dp else 0.dp))
        }
    }
    if (!m3eEnabled && description != null) AppleFooter(description)
}

/** iOS 27 grouped-list header: 17 pt semibold gray, aligned with the row text. */
@Composable
internal fun AppleSectionHeader(text: String, modifier: Modifier = Modifier, cardGap: Dp = AppleMetrics.HeaderGap) {
    Text(
        text = text,
        color = AppleColors.secondaryLabel(),
        style = AppleText.sectionHeader,
        modifier = modifier
            .padding(horizontal = AppleMetrics.ContentInset)
            .padding(top = 4.dp, bottom = cardGap)
    )
}

/** iOS 27 grouped-list footer: 13 pt gray under the card. */
@Composable
internal fun AppleFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = AppleColors.secondaryLabel(),
        style = AppleText.footer,
        modifier = modifier
            .padding(horizontal = AppleMetrics.ContentInset)
            .padding(top = AppleMetrics.FooterGap, bottom = 4.dp)
    )
}

/**
 * The space between two sections. The Apple design leaves iOS 27's, which depends on what meets
 * ([AppleMetrics.sectionGap]); the other designs leave [other], or nothing when it is zero, so a
 * spaced column keeps its own spacing.
 */
@Composable
fun SectionSpacer(afterFooter: Boolean = false, beforeHeader: Boolean = false, other: Dp = 0.dp) {
    val height = if (LocalDesignSystem.current == DesignSystem.Apple) AppleMetrics.sectionGap(afterFooter, beforeHeader) else other
    if (height > 0.dp) Spacer(modifier = Modifier.height(height))
}

/** The space above a page's first section: iOS 27's in the Apple design ([AppleMetrics.pageTopGap]). */
@Composable
fun PageTopSpacer(beforeHeader: Boolean = false) {
    if (LocalDesignSystem.current == DesignSystem.Apple) Spacer(modifier = Modifier.height(AppleMetrics.pageTopGap(beforeHeader)))
}

/** A section title in the active look, for sections that aren't a [StyledList]. */
@Composable
fun StyledSectionHeader(text: String, modifier: Modifier = Modifier) {
    if (LocalOneUI.current) {
        Box(modifier = modifier) { OneUICategoryHeader(text) }
        return
    }
    val m3eEnabled = LocalDesignSystem.current == DesignSystem.Material
    if (!m3eEnabled) {
        AppleSectionHeader(text, modifier)
        return
    }
    Text(
        text = text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmallEmphasized,
        modifier = modifier
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = if (m3eEnabled) 12.dp else 8.dp)
    )
}

class StyledListScope {
    internal val items =
        mutableListOf<@Composable (Int, Int) -> Unit>()

    fun item(
        content: @Composable (index: Int, count: Int) -> Unit
    ) {
        items += content
    }
}

@Preview(showBackground = true, wallpaper = GREEN_DOMINATED_EXAMPLE, uiMode = UI_MODE_NIGHT_YES)
@Composable
fun StyledListDemo() {
    LibrePodsTheme(
        m3eEnabled = true
    ) {
        val backgroundC = MaterialTheme.colorScheme.background
        StyledScaffold(
            title = "${backgroundC.red}, ${backgroundC.green}, ${backgroundC.blue}"
        ) {
            Column (
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Spacer(modifier = Modifier.height(56.dp))
                StyledList(
                    title = "hello"
                ) {
                    for (i in 0..2) {
                        StyledListItem(
                            name = i.toString(),
                            onClick = {}
                        )
                    }
                    val checked = remember { mutableStateOf(false) }
                    StyledToggle(
                        label = "Test",
                        description = "Lorem ipsum dolor sit amet, consectetur adipiscing elit mollit anim id est laborum.",
                        checked = checked.value,
                        onCheckedChange = { checked.value = it },
                    )
                }
            }
        }
    }
}
