package io.github.expressivevulcan.ui.account

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The one avatar every screen uses. The picture at [picturePath] is decoded off the main thread and
 * the initials show until it is there, and for good when it is missing or can't be decoded.
 */
@Composable
fun AccountAvatar(
    initials: String,
    picturePath: String?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val style = when {
        size >= 80.dp -> MaterialTheme.typography.displaySmall
        size >= 44.dp -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.labelLarge
    }
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    val picture by produceState<ImageBitmap?>(null, picturePath, pixels) {
        // The old picture stays until the new one is decoded; a path that fails to decode ends in initials.
        value = picturePath?.let { withContext(Dispatchers.IO) { decodePicture(it, pixels) } }
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
    ) {
        val shown = picture
        if (shown == null) {
            Text(initials, style = style, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Null for a file that is gone or not a picture: a sign-out cut short can leave a path pointing at nothing. */
internal fun decodePicture(path: String, targetPixels: Int): ImageBitmap? {
    val file = File(path)
    if (!file.isFile) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPixels) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: RuntimeException) {
        null
    }
}
