package app.iduanju.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.iduanju.IdjApp
import app.iduanju.data.WatchProgress
import app.iduanju.ui.LocalNavigate
import app.iduanju.ui.components.*
import app.iduanju.ui.home.rootBottomInset
import app.iduanju.ui.theme.IdjDarkColors
import app.iduanju.ui.theme.IdjThemeColors
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

import app.iduanju.ui.Routes
import app.iduanju.ui.library.FavoriteManageCell

private class FavoriteItem(val sid: String, val title: String, val cover: String)

/**
 * iOS ProfileView: 我的 · 片源插件账号 · 继续观看 · 我的收藏 (long-press delete + 管理), then one core group —
 * (我的收藏 / 片源管理 / 插件 / 功能管理).
 *
 * 除「片源插件账号管理」「我的收藏」「片源管理」「插件」以外的入口（观看历史、剧星榜、小说、漫画、
 * 音乐与音源设置、内容过滤词表、下载管理、WebDAV、导出/恢复备份、外观、更新维护、开源许可）
 * 全部搬到 [FeatureManagementScreen]，由 [onOpenFeatureManagement] 打开。
 */
@Composable
fun ProfileScreen(onOpenDetail: (String) -> Unit = {}, onOpenFeatureManagement: () -> Unit = {}) {
    val c = IdjThemeColors
    val ia = IdjApp.instance
    val lib = ia.library
    val go = LocalNavigate.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var loginPluginId by remember { mutableStateOf<String?>(null) }
    var confirmLogoutPlugin by remember { mutableStateOf<Pair<String, String>?>(null) }
    // Most rows sit far above the footer that shows the outcome, so it is also announced as a toast.
    val notify: (String) -> Unit = { message = it; GlassToast.show(it, long = true) }

    val loginPlugins by remember {
        derivedStateOf {
            val adult = ia.cms.adultUnlocked
            // Music plugin logins live inside 「听歌 / 音乐与音源设置」, not stacked on the Profile header.
            ia.plugins.visible(adult).filter { it.type != "music" && ia.plugins.manifest(it.id)?.login == true }
        }
    }
    LaunchedEffect(loginPlugins.map { it.id }) {
        for (p in loginPlugins) {
            if (ia.pluginAccounts.isLoggedIn(p.id)) {
                ia.pluginAccounts.refreshProfile(p.id, pullAfter = false)
            }
        }
    }

    val watching by remember { derivedStateOf { lib.continueWatching.take(10) } }
    val favorites by remember {
        derivedStateOf { lib.favorites.entries.sortedByDescending { it.value.third }.take(6).map { FavoriteItem(it.key, it.value.first, it.value.second) } }
    }
    val ver = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    val metrics = LocalLayoutMetrics.current
    val cols = metrics.posterCols

    val favoritesBlock: @Composable (Int) -> Unit = { favCols ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("我的收藏", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                Text(
                    if (lib.favorites.isEmpty()) "全部 0" else "管理 · 全部 ${lib.favorites.size}",
                    color = c.secondary,
                    fontSize = 14.sp,
                    modifier = Modifier.pressClick { go("library/favorites") },
                )
            }
            if (favorites.isEmpty()) Text("在详情页或播放页点 ♥ 收藏 · 长按卡片可移出", color = c.secondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 16.dp))
            else Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                favorites.chunked(favCols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { f ->
                            FavoriteManageCell(
                                title = f.title,
                                cover = f.cover,
                                modifier = Modifier.weight(1f),
                                onOpenDetail = { onOpenDetail(f.sid) },
                                onPlay = {
                                    val ep = lib.progress(f.sid)?.episodeNumber ?: 1
                                    go(Routes.player(f.sid, ep))
                                },
                                onRemove = {
                                    lib.removeFavorite(f.sid)
                                    notify("已移出收藏")
                                },
                            )
                        }
                        repeat(favCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    val favoritesGroupBlock: @Composable () -> Unit = {
        GroupItem {
            LinkRow("我的收藏", ProfileIcons.heart, trailing = "${lib.favorites.size}") { go("library/favorites") }
        }
    }

    val manageGroupBlock: @Composable () -> Unit = {
        GroupItem {
            val adult = ia.cms.adultUnlocked
            val n = ia.plugins.plugins.count { !it.adult || adult } + if (ia.settings.enableCMS) ia.cms.sites.count { !it.adult || adult } else 0
            LinkRow("片源管理", ProfileIcons.sources, trailing = if (n > 0) "$n 个片源" else "插件驱动") { go("sources") }
            RowDivider()
            LinkRow("插件", ProfileIcons.plugin, trailing = n.takeIf { it > 0 }?.let { "$it 个" }) { go("plugins") }
            RowDivider()
            LinkRow("功能管理", ProfileIcons.add, sub = "观看历史、剧星榜、音乐、备份、外观与更新等全部功能") { onOpenFeatureManagement() }
        }
    }

    val footerBlock: @Composable () -> Unit = {
        Text(
            message ?: "所有数据由本机直连上游，观看记录和收藏只保存在本机。\ni短剧 $ver",
            color = if (message != null) c.accent else c.secondary,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }

    if (metrics.tier == SizeTier.Expanded) {
        Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 1240.dp).fillMaxSize().padding(top = 12.dp)) {
                Text(
                    "我的",
                    color = c.text,
                    fontWeight = FontWeight.Black,
                    fontSize = 32.sp,
                    modifier = Modifier.padding(horizontal = metrics.pagePadding).padding(bottom = 14.dp).semantics { heading() },
                )
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LazyColumn(
                        Modifier.weight(0.42f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = rootBottomInset() + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (loginPlugins.isNotEmpty()) item("account", "account") {
                            PluginAccountsBlock(
                                plugins = loginPlugins,
                                onLogin = { loginPluginId = it },
                                onSync = { pid ->
                                    scope.launch {
                                        ia.pluginAccounts.syncAccount(pid, force = true)
                                        notify(ia.pluginAccounts.lastSyncNote[pid] ?: "同步完成")
                                    }
                                },
                                onLogout = { pid, name -> confirmLogoutPlugin = pid to name },
                            )
                        }
                        if (watching.isNotEmpty()) item("watching", "shelf") {
                            ContinueShelf(watching, onOpenDetail, { go("library/history") }) { lib.removeProgress(it) }
                        }
                        item("favorites", "header") { favoritesBlock(3) }
                        item("favoritesLink", "group") { favoritesGroupBlock() }
                    }
                    LazyColumn(
                        Modifier.weight(0.58f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = rootBottomInset() + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        item("manage", "group") { manageGroupBlock() }
                        item("footer", "footer") { footerBlock() }
                    }
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize().background(c.bg).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = if (metrics.tier == SizeTier.Medium) 740.dp else androidx.compose.ui.unit.Dp.Unspecified).fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = rootBottomInset() + 12.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item("title", "title") {
                    Text("我的", color = c.text, fontWeight = FontWeight.Black, fontSize = 32.sp, modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
                }
                if (loginPlugins.isNotEmpty()) item("account", "account") {
                    PluginAccountsBlock(
                        plugins = loginPlugins,
                        onLogin = { loginPluginId = it },
                        onSync = { pid ->
                            scope.launch {
                                ia.pluginAccounts.syncAccount(pid, force = true)
                                notify(ia.pluginAccounts.lastSyncNote[pid] ?: "同步完成")
                            }
                        },
                        onLogout = { pid, name -> confirmLogoutPlugin = pid to name },
                    )
                }
                if (watching.isNotEmpty()) item("watching", "shelf") { ContinueShelf(watching, onOpenDetail, { go("library/history") }) { lib.removeProgress(it) } }
                item("favorites", "header") { favoritesBlock(cols) }
                item("favoritesLink", "group") { favoritesGroupBlock() }
                item("manage", "group") { manageGroupBlock() }
                item("footer", "footer") { footerBlock() }
            }
        }
    }

    loginPluginId?.let { pid ->
        PluginLoginDialog(
            pluginId = pid,
            onDismiss = { loginPluginId = null },
            onLoggedIn = { name ->
                notify("已登录：$name")
                if (ia.plugins.manifest(pid)?.type == app.iduanju.core.plugin.PluginType.music) {
                    scope.launch { ia.musicStore.syncCloudPlaylists() }
                }
            },
        )
    }

    confirmLogoutPlugin?.let { (pid, pname) ->
        GlassConfirm(
            onDismissRequest = { confirmLogoutPlugin = null },
            title = "退出「$pname」账号？",
            message = "退出后将停止该插件的云端历史与收藏同步，本地记录不受影响。",
            confirmText = "退出",
            destructive = true,
            onConfirm = {
                confirmLogoutPlugin = null
                scope.launch {
                    ia.pluginAccounts.logout(pid)
                    notify("已退出「$pname」账号")
                }
            },
        )
    }
}

/** [Group] with the page gutter. */
@Composable
private fun GroupItem(title: String? = null, rows: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.padding(horizontal = 16.dp)) { Group(title, rows = rows) }

/** Generic account cards for every installed enabled plugin with `permissions.login: true`. */
@Composable
private fun PluginAccountsBlock(
    plugins: List<app.iduanju.plugin.PluginStore.Installed>,
    onLogin: (String) -> Unit,
    onSync: (String) -> Unit,
    onLogout: (String, String) -> Unit,
) {
    val c = IdjThemeColors
    val accounts = IdjApp.instance.pluginAccounts
    var expanded by remember { mutableStateOf(false) }
    val showList = plugins.size <= 1 || expanded
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (plugins.size > 1) {
            val logged = plugins.count { accounts.profile(it.id) != null }
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().dsCard(18.dp)
                    .rowClick(onClick = { expanded = !expanded }).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconWell(Icons.Outlined.QrCodeScanner, 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("片源插件账号", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (logged > 0) "已登录 $logged/${plugins.size} 个，点击${if (expanded) "收起" else "展开管理"}"
                        else "可登录 ${plugins.size} 个片源插件账号，点击${if (expanded) "收起" else "展开"}",
                        color = c.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassButton(if (expanded) "收起" else "管理", tone = ButtonTone.Glass, size = ButtonSize.Small) { expanded = !expanded }
            }
        }
        if (showList) plugins.forEach { plugin ->
            val pid = plugin.id
            val prof = accounts.profile(pid)
            val syncNote = accounts.lastSyncNote[pid]
            val isSyncing = pid in accounts.syncing
            val supportsQr = accounts.supportsQrLogin(pid)
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().dsCard(18.dp)
                    .then(if (prof == null) Modifier.rowClick(onClick = { onLogin(pid) }) else Modifier).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (prof == null) IconWell(Icons.Outlined.QrCodeScanner, 44.dp)
                else Box(Modifier.size(44.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
                    if (prof.avatarUrl.isNotEmpty()) AsyncImage(prof.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text(prof.nickname.take(1), color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(prof?.nickname ?: "${plugin.name} 登录", color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (prof != null) Tag(plugin.name)
                    }
                    Text(
                        if (prof == null) (if (supportsQr) "扫码连接账号，同步观看进度与收藏" else "登录插件账号，同步云端记录")
                        else (syncNote ?: prof.subtitle.ifEmpty { "已连接，观看进度与收藏自动同步" }),
                        color = c.secondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (prof == null) {
                    GlassButton(if (supportsQr) "去扫码" else "去登录", size = ButtonSize.Small, onClick = { onLogin(pid) })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassButton(if (isSyncing) "同步中" else "同步", tone = ButtonTone.Glass, size = ButtonSize.Small, enabled = !isSyncing) { onSync(pid) }
                        GlassButton("退出", tone = ButtonTone.Glass, size = ButtonSize.Small) { onLogout(pid, plugin.name) }
                    }
                }
            }
        }
    }
}

/** iOS `ContinueRow`: 112×150 covers with the resume label and progress on the poster; long press deletes the record. */
@Composable
private fun ContinueShelf(list: List<WatchProgress>, onOpen: (String) -> Unit, onAll: () -> Unit, onRemove: (String) -> Unit) {
    val c = IdjThemeColors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("继续观看", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
            Text("全部", color = c.secondary, fontSize = 15.sp, modifier = Modifier.pressClick(onClick = onAll))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.seriesId }, contentType = { "watching" }) { p -> ContinueCover(p, onOpen, onRemove, Modifier.animateItem()) }
        }
    }
}

private val CoverScrim = Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(0.7f))

@Composable
private fun ContinueCover(p: WatchProgress, onOpen: (String) -> Unit, onRemove: (String) -> Unit, modifier: Modifier) {
    val c = IdjThemeColors
    var menu by remember { mutableStateOf(false) }
    Box(modifier.width(112.dp)) {
        Column(Modifier.pressLongClick(label = "${p.title}，${p.resumeLabel}", longLabel = "删除观看记录", onLongClick = { menu = true }) { onOpen(p.seriesId) },
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(112.dp, 150.dp).clip(PosterShape).background(c.glass)) {
                AsyncImage(p.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(CoverScrim))
                Column(Modifier.align(Alignment.BottomCenter).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(p.resumeLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    GlassProgressBar({ p.fraction }, height = 3.dp, colors = IdjDarkColors)
                }
            }
            Text(p.title, color = c.text, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GlassMenu(menu, { menu = false }) {
            GlassMenuItem("删除观看记录", icon = Icons.Outlined.Delete, destructive = true) { menu = false; onRemove(p.seriesId) }
        }
    }
}

/** Plain library cell: 3:4 cover + one title line. */
@Composable
internal fun CoverCell(title: String, cover: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = IdjThemeColors
    Column(modifier.pressClick(0.97f, label = title, onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(PosterShape).background(c.glass)) {
            AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Text(title, color = c.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
