package org.nicknero.fobulous.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nicknero.fobulous.Barcodes
import org.nicknero.fobulous.Brand
import org.nicknero.fobulous.Brands
import org.nicknero.fobulous.CodeType
import org.nicknero.fobulous.R
import org.nicknero.fobulous.logoBitmap

/** Brand colors. Teal family, on a near-black wallet. */
object Fob {
    val Ink = Color(0xFF0B0F14)        // page background
    val Surface = Color(0xFF1F2937)    // buttons, fields
    val Mint = Color(0xFF5EEAD4)       // accent: wordmark, primary buttons
    val OnMint = Color(0xFF042F2E)
    val Teal = Color(0xFF0F766E)       // icon background
    val Text = Color(0xFFF3F4F6)
    val Muted = Color(0xFF9CA3AF)
}

private val Heavy = FontWeight.ExtraBold

private val FobType = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = Heavy, letterSpacing = (-1).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = Heavy, letterSpacing = (-0.75).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = Heavy, letterSpacing = (-0.5).sp),
        titleLarge = t.titleLarge.copy(fontWeight = Heavy, letterSpacing = (-0.5).sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun FobTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Fob.Mint, onPrimary = Fob.OnMint,
        secondary = Fob.Mint, onSecondary = Fob.OnMint,
        primaryContainer = Fob.Teal, onPrimaryContainer = Color.White,
        secondaryContainer = Color(0xFF134E4A), onSecondaryContainer = Color(0xFFCCFBF1),
        background = Fob.Ink, onBackground = Fob.Text,
        surface = Fob.Ink, onSurface = Fob.Text,
        surfaceVariant = Fob.Surface, onSurfaceVariant = Fob.Muted,
        surfaceContainer = Color(0xFF111827), surfaceContainerHigh = Fob.Surface,
        surfaceContainerHighest = Color(0xFF273244), surfaceContainerLow = Color(0xFF0F141B),
        outline = Color(0xFF4B5563), outlineVariant = Color(0xFF374151),
    )
    MaterialTheme(colorScheme = scheme, typography = FobType, content = content)
}

/** The logo lockup: fob tag icon plus the lowercase "fobulous" wordmark. */
@Composable
fun Wordmark(size: Dp = 30.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_fob_mark), contentDescription = null, modifier = Modifier.size(size + 6.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "fobulous",
            style = TextStyle(
                fontFamily = FontFamily.SansSerif, fontWeight = Heavy,
                fontSize = (size.value).sp, letterSpacing = (-0.06 * size.value).sp, color = Fob.Mint,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Fob.Ink),
    )
}

/** Turns **bold** markers into bold text. Used for control names in help and release notes. */
fun bold(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, part ->
        if (i % 2 == 1) {
            pushStyle(SpanStyle(fontWeight = FontWeight.Bold)); append(part); pop()
        } else append(part)
    }
}

/** Last four characters, for the card face. The full number is only on the card screen. */
fun masked(number: String): String = if (number.length <= 4) number else "•••• " + number.takeLast(4)

/**
 * The barcode on a white panel. Always black on white so scanners can read it.
 * Shows [onError] text when the number can't be drawn as [type].
 */
@Composable
fun BarcodeView(number: String, type: CodeType, modifier: Modifier = Modifier, onError: String = "Can't draw this code") {
    val bmp = remember(number, type) { if (number.isBlank()) null else Barcodes.bitmap(number, type) }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (bmp == null) {
            Text(onError, color = Color(0xFF7F1D1D), textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
        } else {
            val ratio = when {
                !type.twoD -> 2.4f
                type == CodeType.PDF_417 -> bmp.width.toFloat() / bmp.height
                else -> 1f
            }
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "${type.label} barcode for $number",
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxWidth(if (type.twoD && type != CodeType.PDF_417) 0.75f else 1f)
                    .aspectRatio(ratio),
            )
        }
    }
}

/** The logo a card shows, if any: the user's own picture or the known store's. */
@Composable
fun rememberCardLogo(card: org.nicknero.fobulous.Card): android.graphics.Bitmap? {
    val context = LocalContext.current
    return remember(card.id, card.brandKey, card.noLogo, card.customLogo, card.logoVersion) { card.logoBitmap(context) }
}

/** White rounded chip holding a logo, so any logo reads on any card color. */
@Composable
fun LogoChip(bmp: android.graphics.Bitmap, height: Dp = 34.dp, description: String = "Logo") {
    Box(
        Modifier
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bmp.asImageBitmap(), contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(height - 10.dp)
                .aspectRatio(bmp.width.toFloat() / bmp.height),
        )
    }
}

/** A card in the wallet: color, logo, name, a small fact, and the last four of the number. */
@Composable
fun CardFace(
    name: String,
    color: Long,
    modifier: Modifier = Modifier,
    logo: android.graphics.Bitmap? = null,
    meta: String? = null,
    number: String? = null,
    compact: Boolean = false,
) {
    Box(
        modifier
            .aspectRatio(1.586f)
            .clip(RoundedCornerShape(if (compact) 12.dp else 18.dp))
            .background(Color(color))
            .padding(horizontal = if (compact) 12.dp else 20.dp, vertical = if (compact) 10.dp else 18.dp),
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (logo != null) LogoChip(logo, if (compact) 24.dp else 34.dp, "$name logo")
                Text(
                    name.ifBlank { "Card name" },
                    color = Color.White,
                    style = if (compact) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    else MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (meta != null && !compact) {
                    Text(meta, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (number != null && !compact) {
                Text(
                    masked(number), color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyLarge.copy(letterSpacing = 2.sp),
                )
            }
        }
    }
}
