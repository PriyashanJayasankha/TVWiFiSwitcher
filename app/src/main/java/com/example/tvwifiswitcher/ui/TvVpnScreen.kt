package com.example.tvwifiswitcher.ui

import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import com.example.tvwifiswitcher.R
import com.example.tvwifiswitcher.vpn.RouterVpnController
import com.example.tvwifiswitcher.vpn.VpnUiState
import com.example.tvwifiswitcher.wifi.WifiDisplayState

private val BgTop = Color(0xFF0A0F1A)
private val BgBottom = Color(0xFF111B2E)
private val PanelSurface = Color(0xFF151F30)
private val TileSurface = Color(0xFF1C293E)
private val TileFocusedSurface = Color(0xFF23344F)
private val PanelBorder = Color(0xFF283852)
private val TileBorder = Color(0xFF2D405D)

private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)
private val TextMuted = Color(0xFF64748B)

private val AccentCyan = Color(0xFF38BDF8)
private val AccentCyanDark = Color(0xFF062033)

private val GreenBg = Color(0xFF123826)
private val GreenFocusedBg = Color(0xFF174730)
private val GreenFg = Color(0xFF4ADE80)

private val RedBg = Color(0xFF3F181C)
private val RedFocusedBg = Color(0xFF522026)
private val RedFg = Color(0xFFF87171)

private val InfoFg = Color(0xFF7DD3FC)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvVpnScreen(
    wifiState: WifiDisplayState,
    vpnState: VpnUiState,
    hiddenWebView: WebView,
    onStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    val wifiCardFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        wifiCardFocusRequester.requestFocus()
    }

    val ambientGlow = when (vpnState) {
        is VpnUiState.Connected -> GreenFg.copy(alpha = 0.08f)
        is VpnUiState.Unavailable -> RedFg.copy(alpha = 0.06f)
        else -> AccentCyan.copy(alpha = 0.07f)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentCyan,
            onPrimary = AccentCyanDark,
            background = BgTop,
            onBackground = TextPrimary,
            surface = PanelSurface,
            onSurface = TextPrimary
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(BgTop, BgBottom)
                    )
                )
                .background(
                    Brush.radialGradient(
                        colors = listOf(ambientGlow, Color.Transparent),
                        radius = 900f
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            // Keep WebView attached (1dp, invisible, non-focusable) so router JS timers stay active
            AndroidView(
                factory = { hiddenWebView },
                modifier = Modifier
                    .size(1.dp)
                    .alpha(0f)
                    .focusProperties { canFocus = false }
            )

            Column(
                modifier = Modifier
                    .widthIn(min = 580.dp, max = 700.dp)
                    .background(PanelSurface, RoundedCornerShape(24.dp))
                    .border(1.dp, PanelBorder, RoundedCornerShape(24.dp))
                    .padding(horizontal = 36.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Header with Refresh IconButton
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "TV Network & VPN",
                            color = TextPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = RouterVpnController.ROUTER_URL.removePrefix("http://"),
                            color = TextMuted,
                            fontSize = 13.sp,
                            letterSpacing = 0.5.sp
                        )
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(46.dp),
                        shape = IconButtonDefaults.shape(shape = CircleShape),
                        border = IconButtonDefaults.border(
                            border = Border(
                                border = BorderStroke(1.dp, TileBorder),
                                shape = CircleShape
                            ),
                            focusedBorder = Border(
                                border = BorderStroke(2.5.dp, AccentCyan),
                                shape = CircleShape
                            )
                        ),
                        colors = IconButtonDefaults.colors(
                            containerColor = TileSurface,
                            contentColor = TextPrimary,
                            focusedContainerColor = AccentCyan,
                            focusedContentColor = AccentCyanDark
                        )
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_refresh),
                            contentDescription = "Refresh",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Interactive Status Cards (Wi-Fi Network + Router VPN)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val wifiSubtitle = if (wifiState.subtitle == "Connected") {
                        "Press to open Wi-Fi settings"
                    } else {
                        wifiState.subtitle
                    }

                    StatusActionCard(
                        title = "WI-FI NETWORK",
                        value = wifiState.networkName,
                        subtitle = wifiSubtitle,
                        dotColor = if (wifiState.isConnected) AccentCyan else RedFg,
                        showSpinner = false,
                        containerColor = TileSurface,
                        focusedContainerColor = TileFocusedSurface,
                        borderColor = TileBorder,
                        focusedBorderColor = AccentCyan,
                        onClick = onOpenWifiSettings,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(wifiCardFocusRequester)
                    )

                    val vpnTileStyle = when (vpnState) {
                        is VpnUiState.Checking -> VpnTileStyle(
                            value = "Checking...",
                            subtitle = "Contacting router",
                            dotColor = InfoFg,
                            showSpinner = true,
                            containerColor = TileSurface,
                            focusedContainerColor = TileFocusedSurface,
                            borderColor = TileBorder,
                            focusedBorderColor = AccentCyan,
                            onClick = {}
                        )
                        is VpnUiState.Unavailable -> VpnTileStyle(
                            value = "VPN server unavailable",
                            subtitle = "Router unreachable",
                            dotColor = RedFg,
                            showSpinner = false,
                            containerColor = RedBg,
                            focusedContainerColor = RedFocusedBg,
                            borderColor = RedFg.copy(alpha = 0.5f),
                            focusedBorderColor = TextPrimary,
                            onClick = onRefresh
                        )
                        is VpnUiState.Disconnected -> VpnTileStyle(
                            value = vpnState.statusText,
                            subtitle = "Press to connect",
                            dotColor = RedFg,
                            showSpinner = false,
                            containerColor = RedBg,
                            focusedContainerColor = RedFocusedBg,
                            borderColor = RedFg.copy(alpha = 0.5f),
                            focusedBorderColor = TextPrimary,
                            onClick = onStartVpn
                        )
                        is VpnUiState.Connected -> VpnTileStyle(
                            value = vpnState.statusText,
                            subtitle = "Press to disconnect",
                            dotColor = GreenFg,
                            showSpinner = false,
                            containerColor = GreenBg,
                            focusedContainerColor = GreenFocusedBg,
                            borderColor = GreenFg.copy(alpha = 0.5f),
                            focusedBorderColor = TextPrimary,
                            onClick = onStopVpn
                        )
                        is VpnUiState.Transitioning -> VpnTileStyle(
                            value = vpnState.statusText,
                            subtitle = "Updating state",
                            dotColor = InfoFg,
                            showSpinner = true,
                            containerColor = TileSurface,
                            focusedContainerColor = TileFocusedSurface,
                            borderColor = TileBorder,
                            focusedBorderColor = AccentCyan,
                            onClick = {}
                        )
                    }

                    StatusActionCard(
                        title = "ROUTER VPN",
                        value = vpnTileStyle.value,
                        subtitle = vpnTileStyle.subtitle,
                        dotColor = vpnTileStyle.dotColor,
                        showSpinner = vpnTileStyle.showSpinner,
                        containerColor = vpnTileStyle.containerColor,
                        focusedContainerColor = vpnTileStyle.focusedContainerColor,
                        borderColor = vpnTileStyle.borderColor,
                        focusedBorderColor = vpnTileStyle.focusedBorderColor,
                        onClick = vpnTileStyle.onClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun StatusActionCard(
    title: String,
    value: String,
    subtitle: String,
    dotColor: Color,
    showSpinner: Boolean,
    containerColor: Color,
    focusedContainerColor: Color,
    borderColor: Color,
    focusedBorderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = CardDefaults.shape(shape = RoundedCornerShape(16.dp)),
        scale = CardDefaults.scale(
            focusedScale = 1.03f,
            pressedScale = 0.99f
        ),
        colors = CardDefaults.colors(
            containerColor = containerColor,
            focusedContainerColor = focusedContainerColor
        ),
        border = CardDefaults.border(
            border = Border(
                border = BorderStroke(1.dp, borderColor),
                shape = RoundedCornerShape(16.dp)
            ),
            focusedBorder = Border(
                border = BorderStroke(2.5.dp, focusedBorderColor),
                shape = RoundedCornerShape(16.dp)
            )
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        color = dotColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(dotColor, CircleShape)
                    )
                }

                Text(
                    text = value,
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private data class VpnTileStyle(
    val value: String,
    val subtitle: String,
    val dotColor: Color,
    val showSpinner: Boolean,
    val containerColor: Color,
    val focusedContainerColor: Color,
    val borderColor: Color,
    val focusedBorderColor: Color,
    val onClick: () -> Unit
)
