package com.ferrumindustries.navee.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ferrumindustries.navee.R
import com.ferrumindustries.navee.model.Screen
import com.ferrumindustries.navee.ui.theme.Ferrum

enum class Origin(val label: String) {
    RECEIVED("EMPFANGEN"),
    DERIVED("ABGELEITET"),
    UNKNOWN("UNBEKANNT"),
    SIMULATED("SIMULIERT"),
}

fun originColor(origin: Origin): Color = when (origin) {
    Origin.RECEIVED -> Ferrum.Green
    Origin.DERIVED -> Ferrum.Cyan
    Origin.UNKNOWN -> Ferrum.Metal
    Origin.SIMULATED -> Ferrum.Orange
}

@Composable
fun BrandMark(sizeDp: Int = 34) {
    Image(
        painter = painterResource(id = R.drawable.ic_launcher_foreground),
        contentDescription = null,
        modifier = Modifier.size(sizeDp.dp),
    )
}

@Composable
fun FerrumTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Ferrum.Surface, Ferrum.Background))),
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                TextButton(
                    onClick = onBack,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text("ZURÜCK", style = MaterialTheme.typography.labelSmall, color = Ferrum.Cyan)
                }
                Spacer(Modifier.width(10.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "FERRUM",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 4.sp),
                    color = Ferrum.Metal,
                )
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Ferrum.Text)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Ferrum.TextDim,
                    )
                }
            }
            BrandMark()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Ferrum.Cyan, Ferrum.CyanDim, Ferrum.Outline, Color.Transparent),
                    ),
                ),
        )
    }
}

/** One scrollable page with the FERRUM top bar. */
@Composable
fun FerrumPage(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Scaffold(
        containerColor = Ferrum.Background,
        topBar = { FerrumTopBar(title, subtitle, onBack) },
        bottomBar = { bottomBar?.invoke() },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun FerrumBottomBar(current: Screen, onSelect: (Screen) -> Unit) {
    val tabs = listOf(
        Screen.DASHBOARD to "ÜBERSICHT",
        Screen.SCAN to "SUCHEN",
        Screen.HISTORY to "VERLAUF",
        Screen.SETTINGS to "INFO",
    )
    Column(modifier = Modifier.background(Ferrum.Surface)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Ferrum.Outline),
        )
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            for ((screen, label) in tabs) {
                val selected = current == screen
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelect(screen) }
                        .padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            letterSpacing = 0.9.sp,
                        ),
                        color = if (selected) Ferrum.Cyan else Ferrum.Metal,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(2.dp)
                            .background(if (selected) Ferrum.Cyan else Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Ferrum.Surface)
            .border(1.dp, Ferrum.Outline, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                color = Ferrum.Metal,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun OriginBadge(origin: Origin) {
    val color = originColor(origin)
    Box(
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {
        Text(
            origin.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                letterSpacing = 0.7.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = color,
        )
    }
}

@Composable
fun DataRow(
    label: String,
    value: String?,
    origin: Origin = Origin.RECEIVED,
    demo: Boolean = false,
) {
    val effective = when {
        demo -> Origin.SIMULATED
        value == null -> Origin.UNKNOWN
        else -> origin
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                color = Ferrum.TextDim,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value ?: "Unbekannt",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                ),
                color = if (value == null) Ferrum.TextDim else Ferrum.Text,
            )
        }
        Spacer(Modifier.width(8.dp))
        OriginBadge(effective)
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
            color = color,
        )
    }
}

@Composable
fun SegmentedProgress(done: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (i in 0 until total) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i < done) Ferrum.Cyan else Ferrum.Outline),
            )
        }
    }
}

@Composable
fun PrimaryAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Ferrum.Cyan,
            contentColor = Color(0xFF00201F),
            disabledContainerColor = Ferrum.Outline,
            disabledContentColor = Ferrum.Metal,
        ),
        contentPadding = PaddingValues(vertical = 13.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
fun SecondaryAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ferrum.Cyan),
        border = androidx.compose.foundation.BorderStroke(1.dp, Ferrum.Cyan.copy(alpha = 0.55f)),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun DemoBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Ferrum.Orange.copy(alpha = 0.10f))
            .border(1.dp, Ferrum.Orange.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "SIMULIERT",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Ferrum.Orange,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            "Synthetische Testdaten. Kein Fahrzeug war verbunden.",
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.Text,
        )
    }
}

@Composable
fun NoteCard(text: String, color: Color = Ferrum.Metal, title: String? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.07f))
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
            .padding(12.dp),
    ) {
        if (title != null) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = color,
            )
            Spacer(Modifier.height(4.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = Ferrum.Text)
    }
}

@Composable
fun EmptyState(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BrandMark(48)
        Spacer(Modifier.height(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = Ferrum.TextDim,
            textAlign = TextAlign.Center,
        )
    }
}
