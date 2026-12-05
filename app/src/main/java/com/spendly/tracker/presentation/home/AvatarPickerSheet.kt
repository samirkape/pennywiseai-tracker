package com.spendly.tracker.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.AvatarHelper
import com.spendly.tracker.ui.preview.SpendlyThemePreviews
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.SpendlyTheme
import com.spendly.tracker.ui.theme.rememberBadgeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AvatarPickerSheet(
    visible: Boolean,
    currentUri: String?,
    userName: String,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    if (!visible) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        AvatarPickerContent(currentUri, userName, onSelect)
    }
}

@Composable
private fun AvatarPickerContent(currentUri: String?, userName: String, onSelect: (String?) -> Unit) {
    val selectedDrawable = currentUri?.let(AvatarHelper::resolveAvatarDrawable)
    val badgeColors = rememberBadgeColors(SpendlyBadgeTokens.system)
    val words = userName.trim().split(Regex("\\s+"))
    val initials = when {
        words.size > 1 -> "${words.first().first()}${words.last().first()}"
        else -> words.first().take(2).ifEmpty { "?" }
    }.uppercase()

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            text = stringResource(R.string.home_avatar_choose),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 64.dp),
            modifier = Modifier.weight(1f, fill = false).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item {
                AvatarOption(
                    label = stringResource(R.string.home_avatar_initials),
                    isSelected = selectedDrawable == null,
                    onClick = { onSelect(null) },
                ) {
                    Text(
                        initials,
                        color = badgeColors.second,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
            items(AvatarHelper.avatarDrawables.size - 1) { index ->
                val avatarIndex = index + 1
                val drawable = AvatarHelper.avatarDrawables[avatarIndex]
                AvatarOption(
                    label = stringResource(R.string.home_avatar_option, avatarIndex),
                    isSelected = selectedDrawable == drawable,
                    onClick = { onSelect("avatar://$avatarIndex") },
                ) {
                    Image(
                        painter = painterResource(drawable),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarOption(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val badgeColors = rememberBadgeColors(SpendlyBadgeTokens.system)
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) badgeColors.first else MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (isSelected) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                color = badgeColors.first,
                contentColor = badgeColors.second,
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.padding(4.dp).size(16.dp))
            }
        }
    }
}

internal enum class HomeAvatarPreviewCase { Initials, MissingName, UnresolvedAvatar, SelectedAvatar }

internal class HomeAvatarPreviewProvider : PreviewParameterProvider<HomeAvatarPreviewCase> {
    override val values = HomeAvatarPreviewCase.entries.asSequence()
}

@SpendlyThemePreviews
@Composable
private fun HomeAvatarPreview(@PreviewParameter(HomeAvatarPreviewProvider::class) state: HomeAvatarPreviewCase) {
    SpendlyTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            AvatarPickerContent(
                currentUri = when (state) {
                    HomeAvatarPreviewCase.UnresolvedAvatar -> "avatar://999"
                    HomeAvatarPreviewCase.SelectedAvatar -> "avatar://2"
                    else -> null
                },
                userName = if (state == HomeAvatarPreviewCase.MissingName) "" else "Sample Profile",
                onSelect = {},
            )
        }
    }
}
