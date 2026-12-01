package com.shamoil.fairsplit.ui.components

import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.shamoil.fairsplit.R
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Money
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shamoil.fairsplit.data.Member
import com.shamoil.fairsplit.domain.Money
import com.shamoil.fairsplit.ui.theme.LocalStatus
import com.shamoil.fairsplit.ui.theme.Space

/** Every screen sits in this: top bar with optional back button, snackbar, optional FAB. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    /** A form's main action, pinned to the bottom above the keyboard, with its error above it. */
    action: FormAction? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        floatingActionButton = floatingActionButton,
        bottomBar = { if (action != null) StickyActionBar(action) else bottomBar() },
        containerColor = MaterialTheme.colorScheme.background,
        // safeDrawing includes the keyboard, so form content shrinks above it and the focused
        // field scrolls into view instead of hiding behind the keyboard.
        contentWindowInsets = WindowInsets.safeDrawing,
        content = content,
    )
}

/** Soft card: 24dp corners, no outline, tone instead of lines. Squashes slightly when tapped. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    /** A thin glowing edge (Dusk's ledger colours); transparent draws none. */
    edge: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.cardColors(containerColor = container)
    val border = if (edge == Color.Transparent) null else androidx.compose.foundation.BorderStroke(1.dp, edge)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Card(
            onClick = onClick, modifier = modifier.fillMaxWidth().pressScale(interaction), shape = MaterialTheme.shapes.medium,
            colors = colors, interactionSource = interaction, border = border,
        ) { Column(Modifier.padding(Space.lg), content = content) }
    } else {
        Card(modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, colors = colors, border = border) {
            Column(Modifier.padding(Space.lg), content = content)
        }
    }
}

/** The big gradient card at the top of a screen: the one number or action that matters most. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val s = LocalStatus.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxWidth()
            .pressScale(interaction)
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(listOf(s.heroStart, s.heroEnd)))
            .let { if (onClick != null) it.clickable(interaction, LocalIndication.current, onClick = onClick) else it },
    ) {
        // Two soft circles for depth, like the references' decorative shapes.
        Box(Modifier.size(160.dp).align(Alignment.TopEnd).offset(x = 48.dp, y = (-56).dp).clip(CircleShape).background(s.onHero.copy(alpha = 0.08f)))
        Box(Modifier.size(96.dp).align(Alignment.BottomEnd).offset(x = (-40).dp, y = 40.dp).clip(CircleShape).background(s.onHero.copy(alpha = 0.06f)))
        CompositionLocalProvider(LocalContentColor provides s.onHero) {
            Column(Modifier.padding(Space.xl), content = content)
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier.padding(top = Space.sm, bottom = Space.xs),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Caption(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
    textAlign: TextAlign? = null,
    /** 1 for a short caption beside other things: it then ends in "…" instead of wrapping. */
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text, modifier = modifier, style = style, color = color, textAlign = textAlign,
        maxLines = maxLines, overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

@Composable
fun Avatar(member: Member?, size: Dp = 32.dp) {
    val colors = LocalStatus.current.members
    val (bg, fg) = colors[(member?.colorIndex ?: 0).mod(colors.size)]
    val photo = member?.photo.orEmpty()
    val bmp = remember(photo) { if (photo.isEmpty()) null else com.shamoil.fairsplit.media.ImageSanitizer.decodeAvatar(photo) }
    if (bmp != null) {
        Image(
            bmp.asImageBitmap(), member?.name, Modifier.size(size).clip(CircleShape).background(bg),
            contentScale = ContentScale.Crop,
        )
        return
    }
    // A virtual person (not on FairSplit) gets a dashed ring and a lighter fill, so they're never
    // mistaken for someone with the app.
    val virtual = member?.virtual == true
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (virtual) bg.copy(alpha = 0.45f) else bg)
            .then(
                if (!virtual) Modifier else Modifier.drawBehind {
                    val w = size.toPx() * 0.06f
                    drawCircle(
                        color = fg, radius = this.size.minDimension / 2 - w / 2,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = w,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(w * 2.2f, w * 1.6f)),
                        ),
                    )
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            member?.initials ?: "?", color = fg, fontWeight = FontWeight.Medium,
            fontSize = (size.value * 0.38f).sp,
        )
    }
}

/** The small tag that marks a virtual person (someone not on FairSplit) next to their name. */
@Composable
fun VirtualTag(modifier: Modifier = Modifier) {
    Pill("Virtual", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant, modifier)
}

/** The smallest a label is shrunk to before it's cut short with "…". */
val MIN_FIT_TEXT = 10.sp

/**
 * A label that must stay whole on one line: buttons, tabs, tiles, amounts, names. If it doesn't
 * fit, it shrinks (down to [MIN_FIT_TEXT]) and only then ends in "…". It never splits a word or a
 * number across lines, which plain Text does when a single word is wider than its space.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
) {
    val max = if (style.fontSize.isSp) style.fontSize else LocalTextStyle.current.fontSize.takeIf { it.isSp } ?: 14.sp
    Text(
        text, modifier = modifier, style = style, color = color, textAlign = textAlign,
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        autoSize = if (max > MIN_FIT_TEXT) androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MIN_FIT_TEXT, maxFontSize = max) else null,
    )
}

/** Positive green, negative red, zero muted. */
@Composable
fun MoneyText(
    paisa: Long,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
    colored: Boolean = false,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    animate: Boolean = false,
    plainColor: Color = LocalContentColor.current,
) {
    val s = LocalStatus.current
    val shown = if (animate) animatedPaisa(paisa) else paisa
    val color = when {
        !colored -> plainColor
        paisa > 0 -> s.positive
        paisa < 0 -> s.negative
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    // An amount is never split across lines: it shrinks to fit its space instead.
    FitText(Money.format(shown, signed), modifier = modifier, style = style, color = color)
}

/** Small rounded tag, e.g. "Accepted", "Away". */
@Composable
fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Text(
        text, modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = Space.md, vertical = Space.xs),
        color = fg, style = MaterialTheme.typography.labelSmall,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun Row2(left: @Composable RowScope.() -> Unit, right: @Composable RowScope.() -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = left)
        Row(verticalAlignment = Alignment.CenterVertically, content = right)
    }
}

/** Avatar + name on the left, anything on the right. */
@Composable
fun MemberRow(
    member: Member?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(member)
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(member?.name ?: "Someone", Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (member?.virtual == true) { Spacer(Modifier.width(Space.xs)); VirtualTag() }
            }
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (textColor == MaterialTheme.colorScheme.onSurface) MaterialTheme.colorScheme.onSurfaceVariant else textColor,
            )
        }
        trailing()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberPicker(
    members: List<Member>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        members.forEach { m ->
            FilterChip(
                selected = m.uid in selected,
                onClick = { onToggle(m.uid) },
                label = { Text(m.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Avatar(m, 22.dp) },
                shape = CircleShape,
                border = null,
                colors = softChipColors(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                shape = CircleShape, border = null, colors = softChipColors(),
            )
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Caption(body)
        action()
    }
}

@Composable
fun Loading(text: String = "Loading your home…") {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppLogo(Modifier.bob(), size = 72.dp)
        VSpace(Space.lg)
        CircularProgressIndicator()
        VSpace(Space.md)
        Caption(text)
    }
}

@Composable
fun ErrorText(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

/** Horizontal bar for a value in -max..max, centred at zero (backlog chart). */
@Composable
fun CenteredBar(value: Double, max: Double, modifier: Modifier = Modifier) {
    val s = LocalStatus.current
    val target = if (max <= 0) 0f else (kotlin.math.abs(value) / max).toFloat().coerceIn(0f, 1f)
    val frac by animateFloatAsState(target, tween(Motion.LONG, easing = FastOutSlowInEasing), label = "bar")
    Row(modifier.height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            if (value < 0) Box(Modifier.fillMaxWidth(frac).fillMaxSize().clip(CircleShape).background(s.positive))
        }
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            if (value > 0) Box(Modifier.fillMaxWidth(frac).fillMaxSize().clip(CircleShape).background(s.negative))
        }
    }
}

/** Plain left-aligned bar for a share of a maximum (insights). */
@Composable
fun ShareBar(frac: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(Motion.LONG, easing = FastOutSlowInEasing), label = "share")
    Box(modifier.height(10.dp).fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(f).height(10.dp).clip(CircleShape).background(color))
    }
}

fun groupIcon(name: String): ImageVector = when (name) {
    "kitchen" -> Icons.Filled.Kitchen
    "trip" -> Icons.Filled.FlightTakeoff
    "food" -> Icons.Filled.Restaurant
    "party" -> Icons.Filled.Celebration
    "bolt" -> Icons.Filled.Bolt
    "cart" -> Icons.Filled.LocalGroceryStore
    "star" -> Icons.Filled.Star
    "money" -> Icons.Filled.AttachMoney
    else -> Icons.Filled.Home
}

@Composable
fun IconBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.small,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Box(
        modifier.size(size).clip(shape).background(container),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.55f)) }
}

@Composable
fun VSpace(h: Dp = Space.sm) = Spacer(Modifier.height(h))

/** A row of avatars followed by their names, e.g. the next pair for water duty. */
@Composable
fun PeopleLine(people: List<Member?>, names: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        people.forEach { Avatar(it); Spacer(Modifier.width(Space.xs)) }
        Spacer(Modifier.width(Space.sm))
        Text(names, Modifier.weight(1f, fill = false), color = color, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The invite code, drawn the same way on every screen that shows it. */
@Composable
fun InviteCode(code: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    FitText(code, style = MaterialTheme.typography.headlineSmall, color = color)
}

/** Icon, a Space.xs gap, then text: for buttons and inline labels. */
@Composable
fun IconText(
    icon: ImageVector,
    text: String,
    color: Color = androidx.compose.material3.LocalContentColor.current,
    style: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
) {
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(Space.xs))
    FitText(text, color = color, style = style)
}


@Composable
fun softChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor = MaterialTheme.colorScheme.onSurface,
    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
)

/** Filled, rounded text field with no outline. Same parameters the screens used before. */
@Composable
fun SoftField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    suffix: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    singleLine: Boolean = false,
    minLines: Int = 1,
    textStyle: androidx.compose.ui.text.TextStyle = LocalTextStyle.current,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    readOnly: Boolean = false,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
) {
    TextField(
        value, onValueChange, modifier = modifier,
        label = label, placeholder = placeholder, suffix = suffix, prefix = prefix, singleLine = singleLine, minLines = minLines,
        textStyle = textStyle, keyboardOptions = keyboardOptions, readOnly = readOnly, interactionSource = interactionSource,
        shape = MaterialTheme.shapes.small,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container,
            unfocusedContainerColor = container,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
    )
}

/** The three kinds of ledger, each with its own colour, icon and plain meaning, used everywhere. */
enum class LedgerKind(val title: String, val meaning: String, val icon: ImageVector) {
    GROUP("Groups", "Shared costs, split between group members", Icons.Filled.Groups),
    PAIR("1-on-1", "Just between you and one person", Icons.Filled.Handshake),
    MINE("Personal", "Private. Only you can see it", Icons.Filled.Lock),
}

@Composable
fun LedgerKind.colors(): Pair<Color, Color> = when (this) {
    LedgerKind.GROUP -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    LedgerKind.PAIR -> LocalStatus.current.pairBg to LocalStatus.current.pairFg
    LedgerKind.MINE -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
}

/** The glowing edge a ledger kind's tiles get in Dusk (none in light mode). */
@Composable
fun LedgerKind.edge(): Color {
    val s = LocalStatus.current
    if (!s.vivid) return Color.Transparent
    return when (this) {
        LedgerKind.GROUP -> s.groupEdge
        LedgerKind.PAIR -> s.pairEdge
        LedgerKind.MINE -> s.mineEdge
    }
}

/**
 * Colours for a category's icon: in Dusk each category wears one of the jewel tones (the same one
 * every time); in light mode the calm default.
 */
@Composable
fun categoryColors(name: String): Pair<Color, Color> {
    val s = LocalStatus.current
    if (!s.vivid) return MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.primary
    return s.members[(name.hashCode() and 0x7fffffff) % s.members.size]
}

/** Small coloured tag naming the kind of ledger, e.g. on top of a ledger screen. */
@Composable
fun LedgerTag(kind: LedgerKind, text: String = kind.title, onKindColour: Boolean = false) {
    val (kbg, kfg) = kind.colors()
    // On a card that already wears the kind's colour, invert so the tag still stands out.
    val bg = if (onKindColour) kfg else kbg
    val fg = if (onKindColour) kbg else kfg
    Row(
        Modifier.clip(CircleShape).background(bg).padding(horizontal = Space.md, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) { IconText(kind.icon, text, color = fg, style = MaterialTheme.typography.labelMedium) }
}

/** Icon for a category. Accepts an icon key ("cart") or a built-in category name ("Groceries"). */
fun categoryIcon(keyOrName: String): ImageVector {
    val key = com.shamoil.fairsplit.data.DEFAULT_CATEGORIES.firstOrNull { it.name == keyOrName }?.icon
        ?: com.shamoil.fairsplit.data.DEFAULT_INCOME_CATEGORIES.firstOrNull { it.name == keyOrName }?.icon
        ?: keyOrName
    return when (key) {
        "home" -> Icons.Filled.Home
        "bolt" -> Icons.Filled.Bolt
        "fire" -> Icons.Filled.LocalFireDepartment
        "wifi" -> Icons.Filled.Wifi
        "cart" -> Icons.Filled.LocalGroceryStore
        "food" -> Icons.Filled.Restaurant
        "water" -> Icons.Filled.WaterDrop
        "build" -> Icons.Filled.Build
        "chair" -> Icons.Filled.Chair
        "car" -> Icons.Filled.DirectionsCar
        "health" -> Icons.Filled.LocalHospital
        "shirt" -> Icons.Filled.Checkroom
        "fun" -> Icons.Filled.SportsEsports
        "gift" -> Icons.Filled.CardGiftcard
        "travel" -> Icons.Filled.FlightTakeoff
        "phone" -> Icons.Filled.PhoneAndroid
        "edu" -> Icons.Filled.School
        "pet" -> Icons.Filled.Pets
        "salary" -> Icons.Filled.Payments
        "laptop" -> Icons.Filled.Laptop
        "invest" -> Icons.Filled.TrendingUp
        "cash" -> Icons.Filled.Money
        "bank" -> Icons.Filled.AccountBalance
        "savings" -> Icons.Filled.Savings
        else -> Icons.Filled.MoreHoriz
    }
}


/** The main action of a form. */
data class FormAction(val label: String, val error: String? = null, val enabled: Boolean = true, val onClick: () -> Unit)

@Composable
private fun StickyActionBar(action: FormAction) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = Space.lg, vertical = Space.sm),
        ) {
            ErrorText(action.error)
            Button(onClick = action.onClick, enabled = action.enabled, modifier = Modifier.fillMaxWidth()) { FitText(action.label) }
        }
    }
}

/** An icon that floats gently above a title, used for the water cards. */
@Composable
fun FloatingTitle(icon: ImageVector, title: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(32.dp).bob(), tint = color)
        Spacer(Modifier.width(Space.md))
        Text(title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


/** The app's logo (same drawing as the launcher icon), as a circle. */
@Composable
fun AppLogo(modifier: Modifier = Modifier, size: Dp = 112.dp) {
    Box(modifier.size(size).clip(CircleShape)) {
        Image(painterResource(R.drawable.ic_launcher_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // The launcher art keeps to a small safe zone; scale it up to fill the circle in the app.
        Image(
            painterResource(R.drawable.ic_launcher_fg), "FairSplit logo",
            Modifier.fillMaxSize().graphicsLayer { scaleX = 1.35f; scaleY = 1.35f },
        )
    }
}


/**
 * Amount entry with a built-in calculator. Tapping the field opens FairSplit's own number
 * keyboard from the bottom of the screen (Android doesn't let apps add keys to the phone's
 * keyboard), with + − × ÷ and brackets beside the digits and the live result on top:
 * type 250+130×2 and see "= Rs 510". Done turns a sum into its result.
 */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    big: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val taps = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    LaunchedEffect(taps) {
        taps.interactions.collect { if (it is androidx.compose.foundation.interaction.PressInteraction.Release) {
            keyboard?.hide(); focus.clearFocus(); open = true
        } }
    }
    Column(modifier) {
        SoftField(
            value, {},
            readOnly = true,
            interactionSource = taps,
            label = label?.let { { Text(it) } },
            placeholder = if (big) { { Text("0", style = MaterialTheme.typography.displayMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) } } else null,
            singleLine = true,
            container = if (big) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh,
            textStyle = if (big) MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center) else LocalTextStyle.current,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!open && com.shamoil.fairsplit.domain.Calc.isExpression(value)) CalcResult(value, big)
    }
    if (open) CalcKeyboard(value, onValueChange, label ?: "Amount") { open = false }
}

@Composable
private fun CalcResult(value: String, centered: Boolean) {
    val result = com.shamoil.fairsplit.domain.Calc.toPaisa(value)
    Text(
        if (result != null) "= ${Money.format(result)}" else "Finish the sum",
        style = MaterialTheme.typography.titleSmall,
        color = if (result != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
    )
}

/** The number keyboard: digits, operators and brackets, opened from the bottom like a keyboard. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalcKeyboard(value: String, onValueChange: (String) -> Unit, title: String, onClose: () -> Unit) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val calc = com.shamoil.fairsplit.domain.Calc
    // Plain lambdas, not local functions: Android lint crashes on references to local functions.
    val type: (String) -> Unit = { k ->
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        onValueChange(
            when (k) {
                "⌫" -> value.dropLast(1)
                "C" -> ""
                else -> value + k
            }.take(calc.MAX_LENGTH)
        )
    }
    val done: () -> Unit = {
        // A finished sum becomes its result, so the field shows the plain amount.
        if (calc.isExpression(value)) calc.toPaisa(value)?.let { onValueChange(Money.toInput(it)) }
        onClose()
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = done,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.12f),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.md)) {
            Caption(title)
            Text(
                value.ifEmpty { "0" },
                style = MaterialTheme.typography.headlineMedium,
                color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.fillMaxWidth().height(24.dp)) {
                if (calc.isExpression(value)) CalcResult(value, centered = false)
            }
            VSpace(Space.sm)
            val rows = listOf(
                listOf("7", "8", "9", "÷"),
                listOf("4", "5", "6", "×"),
                listOf("1", "2", "3", "−"),
                listOf(".", "0", "⌫", "+"),
            )
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    row.forEach { k -> CalcKey(k, Modifier.weight(1f), operator = k in "÷×−+", onClick = { type(k) }) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                CalcKey("(", Modifier.weight(1f), operator = true) { type("(") }
                CalcKey(")", Modifier.weight(1f), operator = true) { type(")") }
                CalcKey("C", Modifier.weight(1f), operator = true) { type("C") }
                Box(
                    Modifier.weight(1f).height(52.dp).clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primary).clickable(onClick = done),
                    contentAlignment = Alignment.Center,
                ) { FitText("Done", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary) }
            }
            VSpace(Space.sm)
        }
    }
}

@Composable
private fun CalcKey(label: String, modifier: Modifier, operator: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(52.dp).clip(MaterialTheme.shapes.small)
            .background(if (operator) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClickLabel = when (label) { "⌫" -> "Delete"; "C" -> "Clear"; "÷" -> "Divide"; "×" -> "Multiply"; "−" -> "Minus"; "+" -> "Plus"; else -> null }, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FitText(
            label,
            style = MaterialTheme.typography.titleLarge,
            color = if (operator) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * When something happened: Today, Yesterday, or any earlier day from a calendar. A labelled row,
 * on every form that records money, so the date is easy to see and change (also when editing).
 * Picking a day keeps the time of day, so entries on the same day stay in order. Future days
 * can't be picked.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun DateField(date: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var picking by remember { mutableStateOf(false) }
    val today = DateMath.startOfDay(System.currentTimeMillis())
    val day = DateMath.startOfDay(date)
    val isToday = day == today
    val isYesterday = day == DateMath.addDays(today, -1)
    Column(modifier) {
        Text("Date", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            FilterChip(
                selected = isToday, onClick = { onChange(DateMath.onDay(System.currentTimeMillis(), date)) },
                label = { Text("Today", maxLines = 1) }, shape = CircleShape, border = null, colors = softChipColors(),
            )
            FilterChip(
                selected = isYesterday, onClick = { onChange(DateMath.onDay(DateMath.addDays(today, -1), date)) },
                label = { Text("Yesterday", maxLines = 1) }, shape = CircleShape, border = null, colors = softChipColors(),
            )
            FilterChip(
                selected = !isToday && !isYesterday, onClick = { picking = true },
                label = { Text(if (!isToday && !isYesterday) DateMath.long(date) else "Pick a date", maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp)) },
                shape = CircleShape, border = null, colors = softChipColors(),
            )
        }
    }
    if (picking) {
        val state = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = DateMath.toUtcMidnight(date),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= DateMath.toUtcMidnight(System.currentTimeMillis())
            },
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(DateMath.onDay(DateMath.fromUtcMidnight(it), date)) }
                    picking = false
                }) { FitText("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { FitText("Cancel") } },
        ) { androidx.compose.material3.DatePicker(state) }
    }
}

/** Day arithmetic in the phone's time zone (the date picker itself works in UTC). */
object DateMath {
    private fun cal(t: Long) = java.util.Calendar.getInstance().apply { timeInMillis = t }

    fun startOfDay(t: Long): Long = cal(t).apply {
        set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addDays(t: Long, days: Int): Long = cal(t).apply { add(java.util.Calendar.DAY_OF_MONTH, days) }.timeInMillis

    /** The calendar day of [day], at the time of day of [timeFrom]. */
    fun onDay(day: Long, timeFrom: Long): Long {
        val d = cal(day); val t = cal(timeFrom)
        d.set(java.util.Calendar.HOUR_OF_DAY, t.get(java.util.Calendar.HOUR_OF_DAY))
        d.set(java.util.Calendar.MINUTE, t.get(java.util.Calendar.MINUTE))
        d.set(java.util.Calendar.SECOND, t.get(java.util.Calendar.SECOND))
        d.set(java.util.Calendar.MILLISECOND, 0)
        return d.timeInMillis
    }

    /** The picker's value for the local calendar day of [t]. */
    fun toUtcMidnight(t: Long): Long {
        val c = cal(t)
        return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear(); set(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    /** The local start of the day the picker selected. */
    fun fromUtcMidnight(utc: Long): Long {
        val u = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
        return java.util.Calendar.getInstance().apply {
            clear(); set(u.get(java.util.Calendar.YEAR), u.get(java.util.Calendar.MONTH), u.get(java.util.Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun long(t: Long): String = java.text.SimpleDateFormat("EEE d MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(t))
}
