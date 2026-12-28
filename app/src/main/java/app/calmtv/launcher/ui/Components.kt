package app.calmtv.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import android.view.SoundEffectConstants
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * D-pad friendly click: OK/Enter clicks on release, holding OK (or pressing Menu) is a long press.
 * A key-up only counts if the key-down happened on the same element, so the release that follows a
 * long press never clicks the first item of the menu that just opened.
 */
fun Modifier.tvClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
): Modifier = composed {
    val view = LocalView.current
    val click by rememberUpdatedState {
        view.playSoundEffect(SoundEffectConstants.CLICK) // system click sound (if enabled in Android settings)
        onClick()
    }
    val long by rememberUpdatedState(onLongClick)
    val press = remember { BooleanArray(2) } // [0] = down seen here, [1] = long press fired
    this
        .onFocusChanged { onFocusChange(it.isFocused) }
        .onKeyEvent { ev ->
            val select = ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter
            when {
                ev.key == Key.Menu && ev.type == KeyEventType.KeyUp && long != null -> {
                    long?.invoke(); true
                }
                !select -> false
                ev.type == KeyEventType.KeyDown -> {
                    val repeat = ev.nativeKeyEvent.repeatCount
                    if (repeat == 0) {
                        press[0] = true; press[1] = false
                    } else if (repeat == 1 && press[0] && long != null) {
                        press[1] = true
                        long?.invoke()
                    }
                    true
                }
                ev.type == KeyEventType.KeyUp -> {
                    val shouldClick = press[0] && !press[1]
                    press[0] = false; press[1] = false
                    if (shouldClick) click()
                    true
                }
                else -> false
            }
        }
        .focusProperties { canFocus = enabled }
        .focusable()
        .pointerInput(Unit) {
            detectTapGestures(onTap = { click() }, onLongPress = { long?.invoke() })
        }
}

/**
 * While a tile is being moved, the arrow keys move it (instead of moving focus) and OK or Back ends the move.
 * Key-ups are swallowed too, so the OK that ends a move doesn't also open the app.
 */
fun Modifier.moveKeys(active: Boolean, onMove: (Int, Int) -> Unit, onDone: () -> Unit): Modifier =
    if (!active) this else this.onPreviewKeyEvent { ev ->
        val handled = when (ev.key) {
            Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown,
            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> true
            else -> false
        }
        if (handled && ev.type == KeyEventType.KeyDown) {
            when (ev.key) {
                Key.DirectionLeft -> onMove(-1, 0)
                Key.DirectionRight -> onMove(1, 0)
                Key.DirectionUp -> onMove(0, -1)
                Key.DirectionDown -> onMove(0, 1)
                else -> onDone()
            }
        }
        handled
    }

/** Focus ring: thickness and the gap between ring and card. */
val RingWidth = 4.dp
val RingGap = 3.dp

/** A focusable surface that grows and gets a ring when focused. */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(12.dp),
    background: Color = LocalPalette.current.surface,
    focusedBackground: Color? = null,
    focusRequester: FocusRequester? = null,
    focusScale: Float = 1.06f,
    onFocusChange: (Boolean) -> Unit = {},
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val p = LocalPalette.current
    val animate = LocalAnimations.current
    var focused by remember { mutableStateOf(false) }
    val ringColor = p.ring
    val bgColor = p.bg
    val target = if (focused && animate) focusScale else 1f
    val scale by animateFloatAsState(target, animationSpec = tween(if (animate) 140 else 0), label = "focusScale")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawWithContent {
                drawContent()
                if (focused) {
                    // Ring outside the card with a gap in the page colour, so it shows on any card colour.
                    val ring = RingWidth.toPx()
                    val gap = RingGap.toPx()
                    val gapOutline = shape.createOutline(
                        Size(size.width + gap * 2, size.height + gap * 2), layoutDirection, this,
                    )
                    translate(-gap / 2, -gap / 2) {
                        drawOutline(gapOutline, color = bgColor, style = Stroke(gap))
                    }
                    val inset = gap + ring / 2
                    val ringOutline = shape.createOutline(
                        Size(size.width + inset * 2, size.height + inset * 2), layoutDirection, this,
                    )
                    translate(-inset, -inset) {
                        drawOutline(ringOutline, color = ringColor, style = Stroke(ring))
                    }
                }
            }
            .then(if (focused) Modifier.shadow(if (p.isLight) 8.dp else 14.dp, shape) else Modifier)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .tvClickable(onClick, onLongClick, enabled = LocalFocusEnabled.current) { focused = it; onFocusChange(it) }
            .clip(shape)
            .background(if (focused && focusedBackground != null) focusedBackground else background, shape),
    ) {
        content(focused)
    }
}

@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = LocalPalette.current.text,
    maxLines: Int = 1,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(fontFamily = when(LocalPersonal.current.style) {
            1 -> androidx.compose.ui.text.font.FontFamily.Serif
            2 -> androidx.compose.ui.text.font.FontFamily.Monospace
            else -> androidx.compose.ui.text.font.FontFamily.SansSerif
        },color = color, fontSize = size, fontWeight = weight, letterSpacing = letterSpacing),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Txt(
        text.uppercase(),
        modifier,
        size = 11.sp,
        weight = FontWeight.SemiBold,
        color = LocalPalette.current.muted,
        letterSpacing = 1.2.sp,
    )
}

/** App icon in a circle, or the first letter of its name when there is no icon. */
@Composable
fun AppMark(label: String, icon: ImageBitmap?, size: Dp) {
    val p = LocalPalette.current
    Box(
        Modifier.size(size).clip(CircleShape).background(p.surface2),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.fillMaxSize().padding(size / 8), contentScale = ContentScale.Fit)
        } else {
            Txt(label.take(1).uppercase(), size = (size.value * 0.42f).sp, weight = FontWeight.Bold)
        }
    }
}

/** Rounded button with an optional drawn icon, used in the top bar and dialogs. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusRequester: FocusRequester? = null,
    icon: (@Composable (Color) -> Unit)? = null,
) {
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(36.dp).widthIn(min = 72.dp),
        shape = RoundedCornerShape(18.dp),
        background = if (selected) p.accent else p.surface,
        focusRequester = focusRequester,
        focusScale = 1.05f,
    ) { _ ->
        val fg = if (selected) p.onAccent else p.text
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            icon?.invoke(fg)
            Txt(text, size = 13.sp, weight = FontWeight.Medium, color = fg)
        }
    }
}

/** Two or more mutually exclusive options. */
@Composable
fun Segmented(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.background(p.bg, RoundedCornerShape(10.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selectedIndex
            FocusCard(
                onClick = { onSelect(i) },
                modifier = Modifier.height(32.dp).widthIn(min = 92.dp),
                shape = RoundedCornerShape(8.dp),
                background = if (sel) p.accent else Color.Transparent,
                focusScale = 1.04f,
            ) { _ ->
                Txt(
                    label,
                    Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                    size = 13.sp,
                    weight = FontWeight.Medium,
                    color = if (sel) p.onAccent else p.muted,
                )
            }
        }
    }
}

// ---- tiny drawn icons (no icon library) ----------------------------------------------------

@Composable
fun GearIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2
        val stroke = r * 0.22f
        drawCircle(color, radius = r * 0.62f, style = Stroke(stroke))
        drawCircle(color, radius = r * 0.22f, style = Stroke(stroke * 0.8f))
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val dx = Math.cos(a).toFloat()
            val dy = Math.sin(a).toFloat()
            drawLine(
                color,
                Offset(c.x + dx * r * 0.62f, c.y + dy * r * 0.62f),
                Offset(c.x + dx * r * 0.98f, c.y + dy * r * 0.98f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun PaletteIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(color, radius = r * 0.88f, style = Stroke(r * 0.18f))
        drawCircle(color, radius = r * 0.15f, center = Offset(center.x - r * 0.38f, center.y - r * 0.1f))
        drawCircle(color, radius = r * 0.15f, center = Offset(center.x, center.y - r * 0.45f))
        drawCircle(color, radius = r * 0.15f, center = Offset(center.x + r * 0.38f, center.y - r * 0.1f))
    }
}

@Composable
fun PlusIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.minDimension
        val s = w * 0.12f
        drawLine(color, Offset(w / 2, w * 0.15f), Offset(w / 2, w * 0.85f), s, StrokeCap.Round)
        drawLine(color, Offset(w * 0.15f, w / 2), Offset(w * 0.85f, w / 2), s, StrokeCap.Round)
    }
}

@Composable
fun GridIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.minDimension
        val d = w * 0.12f
        for (x in 0..2) for (y in 0..2) {
            drawCircle(color, radius = d, center = Offset(w * (0.2f + 0.3f * x), w * (0.2f + 0.3f * y)))
        }
    }
}
