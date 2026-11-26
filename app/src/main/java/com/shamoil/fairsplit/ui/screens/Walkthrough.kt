package com.shamoil.fairsplit.ui.screens

import com.shamoil.fairsplit.ui.components.FitText
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.shamoil.fairsplit.data.Flat
import com.shamoil.fairsplit.ui.components.AppCard
import com.shamoil.fairsplit.ui.components.Caption
import com.shamoil.fairsplit.ui.components.AppLogo
import com.shamoil.fairsplit.ui.components.IconBadge
import com.shamoil.fairsplit.ui.components.IconText
import com.shamoil.fairsplit.ui.components.InviteCode
import com.shamoil.fairsplit.ui.components.bob
import com.shamoil.fairsplit.ui.components.Motion
import com.shamoil.fairsplit.ui.components.VSpace
import com.shamoil.fairsplit.ui.theme.Space
import kotlinx.coroutines.launch

private data class TourPage(val icon: ImageVector, val title: String, val body: String, val points: List<String>)

private val pages = listOf(
    TourPage(
        Icons.Filled.MenuBook, "Welcome to FairSplit",
        "Shared money, chores and your own budget, in one place. For flats, families, couples and trips.",
        listOf("Everyone sees the same numbers", "Works offline and catches up when you're back online"),
    ),
    TourPage(
        Icons.AutoMirrored.Filled.ReceiptLong, "Split any expense",
        "Add a bill once and the app works out who owes what.",
        listOf(
            "Groups for shared costs, like Rent or Kitchen",
            "1-on-1 ledgers for anything between two people",
            "A personal ledger for your own spending, only you see it",
            "Split equally, by amount, by %, by shares or item by item",
        ),
    ),
    TourPage(
        Icons.Filled.Handshake, "Settle up simply",
        "The app suggests the fewest payments that clear everyone's balance.",
        listOf("Tap Record on a suggested payment", "The person who received it confirms, then it counts"),
    ),
    TourPage(
        Icons.Filled.Checklist, "Fair duties",
        "Set up the chores you share, like trash or dishes. Each one keeps its own fair rotation.",
        listOf(
            "FairSplit shows who's up next for each duty",
            "When it's done, tap Mark done and pick who did it",
            "Being away still counts. For long trips, request an excuse",
        ),
    ),
    TourPage(
        Icons.Filled.Wallet, "Buy out a duty",
        "In groups that allow it, pay in advance and someone else covers your turn.",
        listOf("Whoever covers is paid from the duty fund", "You still get the credit", "Unused slots carry forward"),
    ),
    TourPage(
        Icons.Filled.PhotoCamera, "Photos and voice notes",
        "Attach a receipt or record a quick voice note to any expense, payment or duty.",
        listOf(
            "They stay on your phones, not in the cloud",
            "They copy over Bluetooth or Wi-Fi when you're near each other with the app open",
        ),
    ),
    TourPage(
        Icons.Filled.GroupAdd, "Invite your people",
        "Share your home's invite code. Once they join, everything is shared.",
        emptyList(),
    ),
)

fun shareInvite(context: Context, flat: Flat) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join \"${flat.name}\" on FairSplit to share expenses and chores. Invite code: ${flat.inviteCode}\nGet the app: https://github.com/SE-Muhammad-Shamoil/fairsplit-releases/releases/latest/download/fairsplit.apk")
    }
    context.startActivity(Intent.createChooser(send, "Share invite code"))
}

/** A short swipeable tour, shown once after joining or creating a flat. Replayable from Settings. */
@Composable
fun WalkthroughScreen(flat: Flat, onDone: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages.lastIndex

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(Space.lg)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (!last) TextButton(onClick = onDone) { FitText("Skip") }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (i == 0) AppLogo(Modifier.bob(Motion.FLOAT_LARGE)) else IconBadge(p.icon, size = 112.dp, shape = CircleShape, modifier = Modifier.bob(Motion.FLOAT_LARGE))
                VSpace(Space.xl)
                Text(p.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                VSpace()
                Caption(p.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                if (p.points.isNotEmpty()) {
                    VSpace(Space.lg)
                    AppCard {
                        p.points.forEach { point ->
                            Row(Modifier.padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(Space.sm))
                                Text(point, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (i == pages.lastIndex) {
                    VSpace(Space.lg)
                    Caption("Your invite code")
                    InviteCode(flat.inviteCode)
                    VSpace()
                    FilledTonalButton(onClick = { shareInvite(context, flat) }) { IconText(Icons.Filled.Share, "Share invite code") }
                    VSpace()
                    Caption("You can find it later in Settings.")
                }
            }
        }
        VSpace()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                val selected = i == pager.currentPage
                val w by animateDpAsState(if (selected) 20.dp else 8.dp, label = "dot")
                val c by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, label = "dotColor",
                )
                Box(Modifier.padding(horizontal = Space.xs).height(8.dp).width(w).clip(CircleShape).background(c))
            }
        }
        VSpace(Space.lg)
        Button(
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth(),
        ) { FitText(if (last) "Get started" else "Next") }
    }
}
