package com.ninonime.app.ui.screens

import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.ShareCard
import com.ninonime.app.data.ChatShare
import com.ninonime.app.ui.common.Paper
import com.ninonime.app.data.BubbleFeat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.MentionNames
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.Social
import com.ninonime.app.data.StickerConfig
import com.ninonime.app.data.Style
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Warna tag #anime di teks chat (biru muda, beda dari @sebutan yang emas). */
internal val TagBlue = Color(0xFF6FD0FF)

internal val MENTION_RE = ChatFlow.MENTION

/**
 * Isi pesan dengan @sebutan (emas, tebal) dan #judul anime (biru, bisa diketuk → Info anime).
 * Rentang yang bertumpuk dilewati; tag hanya yang dikirim bersama pesan (server sudah memastikan judulnya ada di teks).
 */
internal fun chatText(body: String, tags: List<AnimeTag>, me: String?, paper: Boolean = false, onTag: (AnimeTag) -> Unit): AnnotatedString {
    class Span(val start: Int, val end: Int, val tag: AnimeTag?, val self: Boolean, val shown: String? = null)
    val spans = ArrayList<Span>()
    for (t in tags) {
        val needle = "#" + t.title
        var i = body.indexOf(needle)
        while (i >= 0) { spans += Span(i, i + needle.length, t, false); i = body.indexOf(needle, i + needle.length) }
    }
    for (m in MENTION_RE.findAll(body)) {
        val u = m.groupValues[1].lowercase()
        // "@username" tampil sebagai "@Nama Tampilan" bila namanya sudah dimuat (MentionNames); isi pesan tetap "@username"
        spans += Span(m.range.first, m.range.last + 1, null, me != null && (u == me || u.trimEnd('.') == me),
            MentionNames.shown(m.groupValues[1])?.let { "@$it" })
    }
    spans.sortBy { it.start }
    return buildAnnotatedString {
        var at = 0
        for (s in spans) {
            if (s.start < at) continue
            append(body.substring(at, s.start))
            val part = body.substring(s.start, s.end)
            if (s.tag != null) {
                val tag = s.tag
                withLink(LinkAnnotation.Clickable("anime:${tag.id}", TextLinkStyles(SpanStyle(color = if (paper) Paper.TAG else TagBlue, fontWeight = FontWeight.SemiBold))) { onTag(tag) }) {
                    append(part)
                }
            } else withStyle(SpanStyle(color = if (paper) Paper.NAME else Nn.Gold, fontWeight = FontWeight.Bold, background = if (s.self) Nn.Gold.copy(alpha = 0.16f) else Color.Unspecified)) {
                append(s.shown ?: part)
            }
            at = s.end
        }
        if (at < body.length) append(body.substring(at))
    }
}

internal fun mentions(body: String, me: String?): Boolean = ChatFlow.mentions(body, me)

/** Lencana rank kecil seperti Ninokuu (.rk-b.sm): huruf kapital, garis & latar tipis berwarna rank. */
@Composable
internal fun RankBadge(l: LevelInfo) {
    val shape = RoundedCornerShape(7.dp)
    Text(
        l.rank.uppercase(), fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp, color = l.color, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(shape).background(l.color.copy(alpha = 0.14f)).border(1.dp, l.color.copy(alpha = 0.6f), shape).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** Pil peran: DEV (merah-ungu) / MOD (hijau), sama dengan Ninokuu. */
@Composable
internal fun RolePill(role: String) {
    val (label, a, b) = when (role) {
        "developer" -> Triple("DEV", Color(0xFFE0242B), Color(0xFF7B3FF2))
        "moderator" -> Triple("MOD", Color(0xFF1E9E6A), Color(0xFF127048))
        else -> return
    }
    Text(
        label, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, color = Color.White, maxLines = 1, softWrap = false,
        modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(Brush.linearGradient(listOf(a, b))).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** Centang biru akun terverifikasi. */
@Composable
internal fun VerifiedDot(sz: Int = 13) {
    Box(Modifier.size(sz.dp).clip(CircleShape).background(Color(0xFF3B82F6)), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get("check", 3.2f), "Terverifikasi", tint = Color.White, modifier = Modifier.size((sz - 4).dp))
    }
}

/** Kepala pesan: nama · centang · DEV/MOD · rank · Lv. N. */
@Composable
internal fun ChatHead(m: ChatMsg, onName: () -> Unit, modifier: Modifier = Modifier) {
    val l = m.level
    val tier = Frames.tierOf(l.lv)
    // milik sendiri mengikuti kostumisasi (Akun → Tampilan chat), pesan orang lain mengikuti rank mereka
    val lbIdx = if (m.mine) Style.labelOr(tier) else m.sLabel.takeIf { it in 0 until Sov.COUNT } ?: tier
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        NameText(
            if (m.mine) "Kamu" else m.name, lookOf("name", m.username, m.mine), 12.5f, if (m.mine) Nn.Tx else l.color,
            Modifier.weight(1f, fill = false).clickable(enabled = !m.mine && m.username.isNotEmpty(), onClick = onName),
        )
        if (m.verified) VerifiedDot()
        RolePill(m.role)
        if (com.ninonime.app.data.Testers.has(m.username)) com.ninonime.app.ui.common.TesterPill()
        // daftar chat/diskusi: cukup emblem rank (tanpa pil/teks); diam supaya scroll ringan, kecuali Dragon Emperor (jarang)
        // emblem + level menyatu dalam satu bingkai rank v3; diam supaya scroll ringan, kecuali Dragon Emperor (jarang)
        val ci = (if (lbIdx < RankTier.ALL.size) lbIdx else tier).coerceIn(0, RankTier.ALL.size - 1)
        RankFrame(ci, "Lv. ${l.lv}", height = 32.dp, animate = ci == RankTier.ALL.size - 1 && LocalFxOn.current.value, emblem = true)
    }
}

/** Foto profil dengan cincin warna rank. */
@Composable
internal fun RankAvatar(name: String, url: String, l: LevelInfo, sz: Int = 32) {
    Box(Modifier.size(sz.dp).clip(CircleShape).border(1.6.dp, l.color.copy(alpha = 0.85f), CircleShape).padding(2.dp)) {
        Avatar(name, url, sz - 4)
    }
}

/** Lebar total avatar chat termasuk ruang bingkai, dipakai juga sebagai pengisi di pesan beruntun. */
internal fun chatAvatarSlot(l: LevelInfo, sz: Int = CHAT_AV, frame: String = "rank", cosmetic: com.ninonime.app.data.CosmeticItem? = null): androidx.compose.ui.unit.Dp =
    sz.dp + (if (cosmetic != null) cosmeticMargin(cosmetic, sz) else frameMargin(frame, Frames.tierOf(l.lv), sz.dp)) * 2

/** Ruang tepi untuk bingkai kosmetik v2 (bingkai = avatar × scale; sebagian boleh menumpang tepi seperti bingkai lama). */
private fun cosmeticMargin(c: com.ninonime.app.data.CosmeticItem, sz: Int): androidx.compose.ui.unit.Dp = (sz.dp * (c.scale - 1f) / 2f).coerceAtLeast(0.dp) * .6f

/** Bingkai kosmetik v2 pengirim pesan (null = belum dimuat / tidak memasang → bingkai lama). */
@Composable
internal fun chatCosmetic(m: ChatMsg): com.ninonime.app.data.CosmeticItem? = m.cf?.let { com.ninonime.app.data.Cosmetics.itemCache[it] }?.takeIf { it.type == com.ninonime.app.data.Cosmetics.FRAME }

/** Ukuran avatar chat publik (dp). */
internal const val CHAT_AV = 42

/** Avatar chat publik: foto profil + bingkai beranimasi. [frame] = "rank" (ikut rank) atau id bingkai pilihan pemilik (hanya pesan sendiri, server belum membawa pilihan orang lain). */
@Composable
internal fun ChatAvatar(name: String, url: String, l: LevelInfo, sz: Int = CHAT_AV, frame: String = "rank", cosmetic: com.ninonime.app.data.CosmeticItem? = null) {
    if (cosmetic != null) {
        // bingkai kosmetik v2 (sama dengan profil & peringkat)
        Box(Modifier.padding(cosmeticMargin(cosmetic, sz)), contentAlignment = Alignment.Center) {
            CosmeticAvatar(name, url, frame, 0L, "", cosmetic, sz.dp, animated = LocalFxOn.current.value)
        }
        return
    }
    val tier = Frames.tierOf(l.lv)
    Box(Modifier.padding(frameMargin(frame, tier, sz.dp)).size(sz.dp).frameRing(frame, l.color, tier), contentAlignment = Alignment.Center) {
        Box(Modifier.size((sz - 9).dp).clip(CircleShape)) { Avatar(name, url, sz - 9) }
    }
}

/** Kutipan pesan yang dibalas (di dalam bubble). Ketuk → lompat ke pesan aslinya. */
@Composable
internal fun ChatQuote(m: ChatMsg, paper: Boolean = false, onTap: () -> Unit) {
    if (m.replyTo == null) return
    val gone = m.replyName == null
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(if (paper) Paper.QUOTE else Color(0x14FFFFFF)).clickable(enabled = !gone, onClick = onTap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(38.dp).background(Nn.Gold.copy(alpha = 0.85f)))
        Column(Modifier.weight(1f, fill = false).padding(horizontal = 9.dp, vertical = 5.dp)) {
            Text(if (gone) "Pesan" else m.replyName.orEmpty(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    gone -> "Pesan yang dibalas sudah dihapus"
                    m.replySticker != null -> GiphyRules.label(m.replySticker)
                    m.replyPhoto != null -> m.replyBody?.takeIf { it.isNotBlank() } ?: "Foto"
                    else -> m.replyBody.orEmpty()
                },
                fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (m.replySticker != null) StickerThumb(m.replySticker, 32, Modifier.padding(end = 6.dp))
        else if (m.replyPhoto != null) AsyncImage(
            StickerConfig.url(m.replyPhoto), null, contentScale = ContentScale.Crop,
            modifier = Modifier.padding(end = 6.dp).size(32.dp).clip(RoundedCornerShape(6.dp)),
        )
    }
}

/** Bilah "Membalas …" di atas kolom tulis. */
@Composable
internal fun ChatReplyBar(m: ChatMsg, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(44.dp).background(Nn.Gold))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text(if (m.mine) "Membalas dirimu sendiri" else "Membalas ${m.name}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when { m.sticker != null -> GiphyRules.label(m.sticker); m.photo != null && m.body.isBlank() -> "Foto"; else -> m.body },
                fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (m.sticker != null) StickerThumb(m.sticker, 36)
        else if (m.photo != null) AsyncImage(m.photo.url, null, contentScale = ContentScale.Crop, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)))
        Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("x", 2.2f), "Batal membalas", tint = Nn.Mu, modifier = Modifier.size(15.dp))
        }
    }
}

/** Gambar stiker di chat dan komentar. Bila berkasnya sudah dihapus pembuatnya, tampil kotak keterangan. GIF GIPHY memakai bentuk aslinya ([ratio]) dan sisi terpanjangnya lebih besar. */
@Composable
internal fun StickerImage(key: String, sz: Int, modifier: Modifier = Modifier, ratio: Float = 1f) {
    var failed by remember(key) { mutableStateOf(false) }
    val gif = GiphyRules.isGif(key); val long = if (!gif || ratio == 1f) sz.toFloat() else sz * 1.35f
    Box(modifier.size(if (gif && ratio < 1f) (long * ratio).dp else long.dp, if (gif && ratio > 1f) (long / ratio).dp else long.dp), contentAlignment = Alignment.Center) {
        if (failed) Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(if (gif) "GIF tidak\ntersedia" else "Stiker\ndihapus", fontSize = 11.sp, color = Nn.Mu, lineHeight = 14.sp) }
        else if (gif) GiphyImage(key, Modifier.fillMaxSize()) { failed = true }
        else AsyncImage(StickerConfig.url(key), "Stiker", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, onError = { failed = true })
    }
}

/**
 * Satu pesan. Geser ke kanan (seperti WhatsApp) → balas: bubble ikut bergeser, ikon balas muncul, HP bergetar sekali saat
 * melewati batas. Ketuk teks → aksi (Balas / Salin / Hapus). Ketuk stiker → lembar opsi stiker, tekan lama → aksi.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatBubble(
    m: ChatMsg, head: Boolean, me: String?, picked: Boolean, flash: Boolean,
    onTap: () -> Unit, onSticker: () -> Unit, onPhoto: () -> Unit, onReply: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit,
    onQuote: () -> Unit, onName: () -> Unit, onTag: (AnimeTag) -> Unit, onShare: (ChatShare, Boolean) -> Unit = { _, _ -> },
) {
    val mine = m.mine
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val limit = with(LocalDensity.current) { 64.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    val reply by rememberUpdatedState(onReply)
    val hit = mentions(m.body, me) && !mine
    LaunchedEffect(m.body) { MentionNames.ensure(MENTION_RE.findAll(m.body).map { it.groupValues[1] }.toList()) }

    // sorotan singkat saat dilompati (dari notifikasi / kutipan balasan)
    val glow = remember { Animatable(0f) }
    LaunchedEffect(flash) { if (flash) { glow.snapTo(1f); glow.animateTo(0f, tween(1600)) } }

    Box(
        Modifier.fillMaxWidth()
            .background(Nn.Gold.copy(alpha = 0.14f * glow.value))
            .pointerInput(m.id) {
                var drag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { drag = dx.value },
                    onDragEnd = {
                        if (armed) reply()
                        armed = false
                        scope.launch { dx.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
                    },
                    onDragCancel = { armed = false; scope.launch { dx.animateTo(0f) } },
                ) { change, amount ->
                    // hanya ke kanan; lewat batas terasa "berat" (elastis)
                    val next = (drag + amount * if (drag > limit) 0.35f else 1f).coerceIn(0f, limit * 1.6f)
                    if (next != drag) change.consume()
                    drag = next
                    scope.launch { dx.snapTo(next) }
                    val now = next >= limit
                    if (now && !armed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    armed = now
                }
            },
    ) {
        // ikon balas di kiri, muncul seiring geseran
        val p = (dx.value / limit).coerceIn(0f, 1f)
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(30.dp)
                .graphicsLayer { alpha = p; scaleX = 0.6f + 0.4f * p; scaleY = 0.6f + 0.4f * p }
                .clip(CircleShape).background(if (armed) Nn.Gold else Nn.S2),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get("reply", 2.2f), null, tint = if (armed) Color(0xFF1A1200) else Nn.Tx, modifier = Modifier.size(15.dp)) }

        Row(
            Modifier.fillMaxWidth().offset { IntOffset(dx.value.roundToInt(), 0) }.padding(horizontal = 12.dp).padding(top = if (head) 16.dp else 7.dp),
            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top,
        ) {
            if (!mine) {
                val cos = chatCosmetic(m)
                if (head) Box(Modifier.openAuthor("chat", m.id)) { ChatAvatar(m.name, m.avatar, m.level, frame = m.frame, cosmetic = cos) } else Spacer(Modifier.width(chatAvatarSlot(m.level, frame = m.frame, cosmetic = cos)))
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f, fill = false), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                if (head) ChatHead(m, onName, Modifier.padding(horizontal = 4.dp).padding(bottom = 4.dp))
                if (m.sticker != null) {
                    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (m.replyTo != null) Box(Modifier.widthIn(max = 240.dp)) { ChatQuote(m, onTap = onQuote) }
                        StickerImage(m.sticker, 132, Modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = onSticker, onLongClick = onTap), m.stickerRatio)
                        Text(clock(m.at), fontSize = 10.sp, color = Nn.Mu, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                } else {
                    val tier = if (mine) Style.chatOr(Frames.tierOf(m.level.lv)) else m.sChat.takeIf { it in 0 until BubbleFeat.COUNT } ?: Frames.tierOf(m.level.lv)
                    val paper = BubbleFeat.of(tier)?.paper == true
                    val emph = when { picked -> Nn.Gold.copy(alpha = 0.7f); hit -> Nn.Gold.copy(alpha = 0.55f); else -> null }
                    Column(
                        Modifier.widthIn(max = 290.dp).padding(vertical = if (Sov.supported) 6.dp else 0.dp)
                            .chatFrame(tier, emph).clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onTap).padding(if (m.photo != null) 4.dp else 0.dp)
                            .padding(horizontal = if (m.photo != null) 0.dp else 12.dp, vertical = if (m.photo != null) 0.dp else 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ChatQuote(m, paper, onQuote)
                        m.photo?.let { p -> PhotoBox(p, 270.dp, onPhoto) }
                        if (m.text.isNotBlank()) Text(
                            chatText(m.text, m.tags, me, paper, onTag), fontSize = 14.sp, lineHeight = 20.sp, color = if (paper) Paper.INK else Nn.Tx,
                            modifier = Modifier.padding(horizontal = if (m.photo != null) 8.dp else 0.dp),
                        )
                        m.share?.let { s -> ShareCard(s, paper, { url, title, mod -> CoverImage(url, title, mod) }, Modifier.padding(horizontal = if (m.photo != null) 4.dp else 0.dp).fillMaxWidth(), { onShare(s, true) }) { onShare(s, false) } }
                        Text(
                            clock(m.at), fontSize = 10.sp, color = if (paper) Paper.MUTE else if (BubbleFeat.of(tier) != null) Nn.Soft else Nn.Mu,
                            modifier = Modifier.align(Alignment.End).padding(end = if (m.photo != null) 8.dp else 0.dp, bottom = if (m.photo != null) 4.dp else 0.dp),
                        )
                    }
                }
                AnimatedVisibility(picked, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ChatAction("reply", "Balas", Nn.Tx, onReply)
                        if (m.text.isNotBlank() || m.share != null) ChatAction("copy", "Salin", Nn.Tx, onCopy)
                        if (mine) ChatAction("trash", "Hapus", Nn.RedT, onDelete)
                    }
                }
            }
            if (mine) {
                Spacer(Modifier.width(8.dp))
                val cos = chatCosmetic(m)
                if (head) ChatAvatar(m.name, m.avatar.ifEmpty { Social.myAvatar }, m.level, frame = com.ninonime.app.data.Wallet.frame, cosmetic = cos) else Spacer(Modifier.width(chatAvatarSlot(m.level, frame = com.ninonime.app.data.Wallet.frame, cosmetic = cos)))
            }
        }
    }
}

@Composable
private fun ChatAction(icon: String, label: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

/** Pemisah hari ("Hari ini", "Kemarin", "28 November 2026"). */
@Composable
internal fun DayChip(label: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(
            label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
            modifier = Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/** Garis "N pesan belum dibaca" sebelum pesan baru pertama. */
@Composable
internal fun UnreadDivider(n: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Nn.Gold.copy(alpha = 0.35f)))
        Text(
            if (n > 0) "$n pesan belum dibaca" else "Pesan baru", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nn.Gold,
            modifier = Modifier.padding(horizontal = 10.dp).clip(CircleShape).background(Nn.Gold.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Box(Modifier.weight(1f).height(1.dp).background(Nn.Gold.copy(alpha = 0.35f)))
    }
}
