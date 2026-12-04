package io.github.expressivevulcan.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.BuildConfig
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GroupRow
import io.github.expressivevulcan.ui.components.RowGroup
import io.github.expressivevulcan.ui.components.RowIcon
import io.github.expressivevulcan.ui.components.RowPosition
import io.github.expressivevulcan.ui.components.SectionLabel
import io.github.expressivevulcan.ui.components.SubPageScaffold
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.theme.AppFont
import io.github.expressivevulcan.ui.theme.appFontFamily

private const val PROJECT_URL = "https://github.com/k25jura/Caldera"

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val resources = LocalContext.current.resources
    val links = LocalUriHandler.current
    val licences = remember(resources) {
        resources.openRawResource(R.raw.font_license).bufferedReader().use { it.readText() }
    }

    SubPageScaffold(stringResource(R.string.about_title), onBack, modifier) {
        LazyColumn(contentPadding = pageContentPadding(), modifier = Modifier.fillMaxSize()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                ) {
                    Wordmark(Modifier.padding(bottom = 8.dp))
                    Text(
                        text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.about_unofficial),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item {
                RowGroup {
                    GroupRow(
                        position = RowPosition.First,
                        title = stringResource(R.string.about_source),
                        subtitle = "k25jura/Caldera",
                        leading = { RowIcon(R.drawable.ic_info) },
                        onClick = { links.openUri(PROJECT_URL) },
                    )
                    GroupRow(
                        position = RowPosition.Middle,
                        title = stringResource(R.string.about_release_notes),
                        leading = { RowIcon(R.drawable.ic_assignment) },
                        onClick = { links.openUri("$PROJECT_URL/releases") },
                    )
                    GroupRow(
                        position = RowPosition.Middle,
                        title = stringResource(R.string.about_report_issue),
                        leading = { RowIcon(R.drawable.ic_help) },
                        onClick = { links.openUri("$PROJECT_URL/issues/new/choose") },
                    )
                    GroupRow(
                        position = RowPosition.Last,
                        title = stringResource(R.string.about_qr_privacy),
                        subtitle = stringResource(R.string.about_qr_privacy_detail),
                        leading = { RowIcon(R.drawable.ic_smartphone) },
                        onClick = { links.openUri("https://developers.google.com/ml-kit/terms") },
                    )
                }
            }
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 16.dp),
                ) {
                    val creatorLogo = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
                        R.drawable.creator_logo_light
                    } else {
                        R.drawable.creator_logo_dark
                    }
                    Image(
                        painter = painterResource(creatorLogo),
                        contentDescription = null,
                        modifier = Modifier.width(120.dp),
                    )
                    Text(
                        text = stringResource(R.string.about_copyright),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item { SectionLabel(stringResource(R.string.about_licences)) }
            item {
                Text(
                    text = licences,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

/**
 * The volcano and "caldera" as vulcan-full-logo.svg lays them out, in the theme's primary. The ratios are
 * of the volcano's art square: the word is Google Sans Flex at 0.534 of it, its baseline 0.763 down and
 * 0.109 to the right. Drawn rather than an image so it follows the colour setting and the font.
 */
@Composable
private fun Wordmark(modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val name = stringResource(R.string.app_name)
    val density = LocalDensity.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(height * 0.109f),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = name },
    ) {
        Icon(
            painterResource(R.drawable.logo_mark),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(height).alignBy { (it.measuredHeight * 0.763f).toInt() },
        )
        Text(
            text = "caldera",
            color = MaterialTheme.colorScheme.primary,
            fontFamily = appFontFamily(AppFont.Latin),
            fontWeight = FontWeight.Normal,
            fontSize = with(density) { (height * 0.534f).toSp() },
            letterSpacing = (-0.01).em,
            modifier = Modifier.alignBy(FirstBaseline),
        )
    }
}
