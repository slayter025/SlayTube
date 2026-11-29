package com.slaytercitytv.slaytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.ui.components.AppLogo
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.LocalLightTheme
import com.slaytercitytv.slaytube.ui.theme.gradient
import com.slaytercitytv.slaytube.util.L

data class NavDest(val label: String, val icon: ImageVector, val badge: Int = 0, val badgeColor: Color = Brand.Red)

/** Wysuwane menu boczne w stylu aplikacji: logo z poświatą, pozycje z gradientowym wskaźnikiem. */
@Composable
fun SlayDrawer(
    dests: List<NavDest>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onSupport: () -> Unit,
) {
    val engine by Engine.state.collectAsStateWithLifecycle()
    val light = LocalLightTheme.current
    ModalDrawerSheet(
        modifier = Modifier.width(300.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        drawerShape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp),
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Brand.Violet.copy(alpha = if (light) 0.16f else 0.28f), Color.Transparent),
                            center = Offset(size.width * 0.2f, 60.dp.toPx()),
                            radius = size.width * 0.9f,
                        ),
                        radius = size.width * 0.9f,
                        center = Offset(size.width * 0.2f, 60.dp.toPx()),
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Nagłówek
            Row(
                Modifier.padding(start = 22.dp, end = 16.dp, top = 22.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppLogo(size = 56.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        "SlayTube",
                        style = MaterialTheme.typography.headlineSmall.gradient(),
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        when (val st = engine) {
                            is Engine.State.Ready -> L.s(R.string.engine_version, st.version ?: "?")
                            Engine.State.Updating -> L.s(R.string.engine_updating_short)
                            is Engine.State.Error -> L.s(R.string.engine_error_short)
                            Engine.State.Initializing -> L.s(R.string.engine_starting)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                Modifier
                    .padding(horizontal = 22.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Brand.horizontal)
            )
            Text(
                L.s(R.string.menu_title).uppercase(),
                Modifier.padding(start = 26.dp, top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )

            dests.forEachIndexed { i, d ->
                DrawerItem(d, selected == i) { onSelect(i) }
            }

            Spacer(Modifier.weight(1f))
            HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onSupport)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Brand.Amber, Color(0xFFFF7A45)))),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Coffee, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(L.s(R.string.support_button), style = MaterialTheme.typography.titleSmall)
                    Text("buycoffee.to/slayter", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DrawerItem(d: NavDest, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (selected) Modifier
                    .background(
                        Brush.horizontalGradient(
                            listOf(Brand.Red.copy(alpha = 0.20f), Brand.Violet.copy(alpha = 0.12f), Color.Transparent)
                        )
                    )
                    .border(1.dp, Brush.horizontalGradient(listOf(Brand.Pink.copy(alpha = 0.5f), Color.Transparent)), shape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) Brand.gradient else Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHigh))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                d.icon, null,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            d.label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (d.badge > 0) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(d.badgeColor)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(if (d.badge > 99) "99+" else "${d.badge}", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Górny pasek w trybie menu bocznego: przycisk menu, logo i nazwa aktualnej sekcji. */
@Composable
fun SlayTopBar(badge: Int, onMenu: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .height(58.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        IconButton(onClick = onMenu) {
            if (badge > 0) {
                BadgedBox(badge = { Badge(containerColor = Brand.Red) { Text(if (badge > 99) "99+" else "$badge") } }) {
                    Icon(Icons.Rounded.Menu, L.s(R.string.cd_menu))
                }
            } else {
                Icon(Icons.Rounded.Menu, L.s(R.string.cd_menu))
            }
        }
        Spacer(Modifier.width(4.dp))
        AppLogo(size = 32.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            "SlayTube",
            style = MaterialTheme.typography.titleLarge.gradient(),
            fontWeight = FontWeight.Black,
        )
    }
}
