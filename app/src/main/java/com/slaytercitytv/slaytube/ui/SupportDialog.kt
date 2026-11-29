package com.slaytercitytv.slaytube.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.gradient
import com.slaytercitytv.slaytube.util.L

/** Futurystyczne okienko z prośbą o wsparcie: kryształ w wirującym pierścieniu, neonowa ramka, poświata. */
@Composable
fun SupportDialog(onSupport: () -> Unit, onLater: () -> Unit) {
    val total = remember { SupportPrompt.totalDownloads }
    val anim = rememberInfiniteTransition(label = "support")
    val spin by anim.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin")
    val pulse by anim.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "pulse")
    val shape = RoundedCornerShape(30.dp)

    Dialog(onDismissRequest = onLater) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF1B1433), Color(0xFF0C0A16))))
                .drawBehind {
                    // Poświata za kryształem
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Brand.Violet.copy(alpha = pulse), Color.Transparent),
                            center = Offset(size.width / 2, 92.dp.toPx()),
                            radius = size.width * 0.55f,
                        ),
                        radius = size.width * 0.55f,
                        center = Offset(size.width / 2, 92.dp.toPx()),
                    )
                    // Delikatna siatka linii, klimat interfejsu z przyszłości
                    val step = 22.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(Color.White.copy(alpha = 0.025f), Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                }
                .border(
                    1.5.dp,
                    Brush.linearGradient(listOf(Brand.Pink, Brand.Violet, Brand.Cyan, Brand.Pink)),
                    shape,
                )
        ) {
            Column(
                Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Kryształ w wirującym pierścieniu
                Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .rotate(spin)
                            .drawBehind {
                                drawCircle(
                                    Brush.sweepGradient(listOf(Brand.Pink, Color.Transparent, Brand.Cyan, Color.Transparent, Brand.Violet, Brand.Pink)),
                                    style = Stroke(width = 3.dp.toPx()),
                                    radius = size.minDimension / 2 - 2.dp.toPx(),
                                )
                            }
                    )
                    Box(
                        Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                    ) {
                        Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize())
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    L.s(R.string.support_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = Brand.Cyan,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (total > 0) L.q(R.plurals.support_title_count, total) else L.s(R.string.support_title),
                    style = MaterialTheme.typography.headlineSmall.gradient(),
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    L.s(R.string.support_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(22.dp))
                GradientButton(
                    text = L.s(R.string.support_button),
                    subtitle = "buycoffee.to/slayter",
                    icon = Icons.Rounded.Coffee,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onSupport,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onLater) {
                    Text(L.s(R.string.support_later), color = Color.White.copy(alpha = 0.6f))
                }
            }
        }
    }
}
