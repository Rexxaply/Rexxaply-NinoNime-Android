package com.ninonime.app.ui.auth

import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ninonime.app.R
import com.ninonime.app.data.Account
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.Shaker
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EMAIL_RE = Regex("^(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*\\.[A-Za-z]{2,}$")
private fun validEmail(v: String) = v.length <= 254 && !v.startsWith(".") && !v.contains(".@") && EMAIL_RE.matches(v)
private val COMMON = Regex("^(password|passw0rd|12345678|123456789|1234567890|qwertyui|qwerty123|iloveyou|abc12345|11111111)", RegexOption.IGNORE_CASE)

/** Kekuatan password: 1 lemah, 2 sedang, 3 kuat (sama dengan versi web). */
fun strength(p: String): Int {
    if (p.length < 8 || COMMON.containsMatchIn(p) || Regex("^(.)\\1+$").matches(p)) return 1
    var sc = 0
    if (p.length >= 12) sc++
    if (p.any { it.isLowerCase() } && p.any { it.isUpperCase() }) sc++
    if (p.any { it.isDigit() }) sc++
    if (p.any { !it.isLetterOrDigit() }) sc++
    return if (sc >= 3 && p.length >= 10) 3 else if (sc >= 1) 2 else 1
}

/**
 * Halaman masuk / daftar / lupa password. Masuk di sisi depan kartu, Daftar di sisi belakang: kartu berbalik
 * dengan pegas (bisa dibalik lagi di tengah jalan). Lupa password berganti di sisi depan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen() {
    var up by rememberSaveable { mutableStateOf(false) }          // sisi Daftar
    var forgot by rememberSaveable { mutableStateOf(false) }
    var loginEmail by rememberSaveable { mutableStateOf("") }
    // sama dengan versi web: respons 0,58 dtk, sedikit memantul (zeta 0,9); tinggi kartu berpegas 0,4 dtk tanpa memantul
    val angle by animateFloatAsState(if (up) 180f else 0f, spring(dampingRatio = .9f, stiffness = 117f), label = "flip")
    val density = androidx.compose.ui.platform.LocalDensity.current
    var natF by remember { mutableStateOf(0f) }   // tinggi alami sisi Masuk/Lupa (px, termasuk padding)
    var natB by remember { mutableStateOf(0f) }   // tinggi alami sisi Daftar
    // keyboard terbuka: logo mengecil, teks "Masuk dulu…" memudar, kartu naik (hanya transform, seperti web .kb-compact)
    val imeOpen = WindowInsets.isImeVisible
    val kbT by animateFloatAsState(if (imeOpen) 1f else 0f, tween(300, easing = CubicBezierEasing(.23f, 1f, .32f, 1f)), label = "kb")
    val hF = remember { Animatable(0f) }; val hB = remember { Animatable(0f) }
    LaunchedEffect(natF) { if (natF > 0f) { if (hF.value == 0f) hF.snapTo(natF) else hF.animateTo(natF, spring(1f, 247f)) } }
    LaunchedEffect(natB) { if (natB > 0f) { if (hB.value == 0f) hB.snapTo(natB) else hB.animateTo(natB, spring(1f, 247f)) } }

    var showTerms by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
    AuthBackdrop()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Image(
            painterResource(R.drawable.logo), "NinoNime",
            Modifier.height(48.dp).graphicsLayer {
                transformOrigin = TransformOrigin(.5f, 0f)
                val sc = 1f - .28f * kbT; scaleX = sc; scaleY = sc
                translationY = -14f * density.density * kbT
            },
        )
        Text("Masuk dulu untuk membuka NinoNime.", style = MaterialTheme.typography.bodyMedium, color = Nn.Mu,
            modifier = Modifier.padding(top = 12.dp, bottom = 22.dp).graphicsLayer { alpha = 1f - kbT; translationY = -24f * density.density * kbT })

        val prog = (angle / 180f).coerceIn(0f, 1f)
        val dip = kotlin.math.sin(prog * Math.PI).toFloat()          // 0 di ujung, 1 di tengah balikan
        val ready = hF.value > 0f && hB.value > 0f
        val shape = RoundedCornerShape(26.dp)
        Box(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .then(if (ready) Modifier.height(with(density) { (hF.value + (hB.value - hF.value) * prog).toDp() }) else Modifier)
                .graphicsLayer {
                    alpha = if (ready) 1f else 0f
                    rotationY = -angle; cameraDistance = 8f * density.density     // jarak kamera ≈ perspective 1200px di web
                    val s = 1f - .035f * dip; scaleX = s; scaleY = s
                    translationY = -62f * density.density * kbT
                },
        ) {
            // kedua sisi selalu ada (isian & status tidak hilang saat berbalik); yang membelakangi disembunyikan dan tidak menerima sentuhan
            AuthFace(visible = angle <= 90f, flipped = false, onNatural = { natF = it }) {
                AnimatedContent(forgot, transitionSpec = { (fadeIn(tween(120)) togetherWith fadeOut(tween(70))) using SizeTransform(clip = false) { _, _ -> snap() } }, label = "fg") { f ->
                    if (f) ForgotPane(loginEmail, onBack = { forgot = false })
                    else LoginPane(loginEmail, { loginEmail = it }, onRegister = { up = true })
                }
            }
            AuthFace(visible = angle > 90f, flipped = true, onNatural = { natB = it }) {
                RegisterPane(onLogin = { up = false }, onSent = { email -> loginEmail = email; up = false })
            }
            // kilau saat berbalik (seperti web: .gloss)
            Box(
                Modifier.matchParentSize().clip(shape)
                    .graphicsLayer { alpha = dip * .55f }
                    .background(Brush.linearGradient(listOf(Color.White.copy(alpha = .10f), Color.Transparent))),
            )
        }
        if (!up && !forgot) {
            Text(
                "Lupa password?", color = Nn.Gold, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.graphicsLayer { translationY = -62f * density.density * kbT }.padding(top = 18.dp).clip(RoundedCornerShape(10.dp)).clickable { forgot = true }.padding(8.dp),
            )
        }
        Spacer(Modifier.height(72.dp))      // ruang untuk teks persetujuan di dasar layar
    }
    // persetujuan di paling bawah layar; memudar saat keyboard terbuka supaya tidak menutupi form
    Text(
        buildAnnotatedString {
            append("Dengan melanjutkan, kamu menyetujui ")
            withLink(LinkAnnotation.Clickable("terms", TextLinkStyles(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold))) { showTerms = true }) { append("Ketentuan Layanan") }
            append(" & ")
            withLink(LinkAnnotation.Clickable("privacy", TextLinkStyles(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold))) { showTerms = true }) { append("Kebijakan Privasi") }
        },
        style = MaterialTheme.typography.bodySmall.copy(textAlign = TextAlign.Center, color = Nn.Mu),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 28.dp).padding(bottom = 14.dp).graphicsLayer { alpha = 1f - kbT },
    )
    }
    if (showTerms) TermsDialog { showTerms = false }
}

/** Satu sisi kartu. Tingginya mengikuti wadah (berpegas), isinya diukur apa adanya lalu dilaporkan lewat [onNatural]. */
@Composable
private fun AuthFace(visible: Boolean, flipped: Boolean, onNatural: (Float) -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier
            .fillMaxSize()
            // sisi yang tampak selalu di atas; sisi tersembunyi di bawahnya dan menelan sentuhan yang lolos
            .zIndex(if (visible) 1f else 0f)
            .graphicsLayer { alpha = if (visible) 1f else 0f; if (flipped) rotationY = 180f }
            .then(if (visible) Modifier else Modifier.clearAndSetSemantics { }.pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
            })
            .clip(shape)
            .background(Nn.S1.copy(alpha = .80f))          // kartu kaca gelap translusen: kolase poster samar di baliknya
            .border(1.dp, Color.White.copy(alpha = .10f), shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .onSizeChanged { onNatural(it.height.toFloat()) }
                .padding(20.dp),
        ) { content() }
    }
}

@Composable
private fun ErrText(msg: String?) {
    if (!msg.isNullOrEmpty()) Text(msg, color = Nn.RedT, style = MaterialTheme.typography.bodySmall.copy(color = Nn.RedT), modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun LoginPane(email: String, onEmail: (String) -> Unit, onRegister: () -> Unit) {
    var pw by rememberSaveable { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val ctx = LocalContext.current
    var gBusy by remember { mutableStateOf(false) }
    val google = {
        if (!busy && !gBusy) {
            err = null; gBusy = true; focus.clearFocus()
            scope.launch {
                try { Account.signInWithGoogle(ctx) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: ApiError) { err = e.message } catch (e: Exception) { err = "Gagal masuk dengan Google. Coba lagi." }
                gBusy = false
            }
        }
    }
    val submit = {
        err = when {
            email.isBlank() -> "Isi username atau email."
            pw.isEmpty() -> "Isi password."
            else -> null
        }
        if (err == null && !busy) {
            busy = true; focus.clearFocus()
            scope.launch {
                try { Account.signIn(email, pw); com.ninonime.app.ui.common.NnToast.show("Berhasil masuk") }
                catch (e: ApiError) { err = e.message } catch (e: Exception) { err = e.message ?: "Gagal masuk." }
                busy = false
            }
        }
    }
    Column {
        Text("Masuk ke NinoNime", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        NnField("Username atau email", email, { onEmail(it); err = null }, placeholder = "username atau nama@email.com",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false))
        Spacer(Modifier.height(14.dp))
        NnField("Password", pw, { pw = it; err = null }, placeholder = "Minimal 8 karakter", password = true,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { submit() }))
        ErrText(err)
        Spacer(Modifier.height(18.dp))
        NnButton("Masuk", { submit() }, busy = busy, enabled = !gBusy)
        Spacer(Modifier.height(16.dp))
        OrDivider("Atau masuk dengan")
        Spacer(Modifier.height(16.dp))
        GoogleButton("Masuk dengan Google", { google() }, busy = gBusy, enabled = !busy)
        Spacer(Modifier.height(14.dp))
        NnButton("Tidak memiliki akun? Daftar", onRegister, primary = false)
    }
}

@Composable
private fun ForgotPane(initial: String, onBack: () -> Unit) {
    var email by rememberSaveable { mutableStateOf(if (initial.contains('@')) initial else "") }
    var msg by remember { mutableStateOf("Kami kirim tautan untuk membuat password baru.") }
    var kind by remember { mutableStateOf(0) }   // 0 biasa, 1 berhasil, -1 salah
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val send = {
        if (!validEmail(email.trim())) { msg = "Format email belum benar. Contoh: nama@email.com"; kind = -1 }
        else if (!busy) {
            busy = true
            scope.launch {
                try { Supa.recover(email); msg = "Jika email itu terdaftar, tautan reset sudah dikirim. Cek kotak masuk dan folder spam."; kind = 1 }
                catch (e: Exception) { msg = e.message ?: "Gagal mengirim."; kind = -1 }
                busy = false
            }
        }
    }
    Column {
        Text("Lupa password?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        NnField("Email", email, { email = it; if (kind == -1) kind = 0 }, placeholder = "nama@email.com",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
            actions = KeyboardActions(onSend = { send() }),
            hint = msg, hintColor = when (kind) { 1 -> Nn.Ok; -1 -> Nn.RedT; else -> Nn.Mu })
        Spacer(Modifier.height(18.dp))
        NnButton("Kirim tautan reset", { send() }, busy = busy)
        Spacer(Modifier.height(10.dp))
        NnButton("Kembali ke Masuk", onBack, primary = false)
    }
}

@Composable
private fun RegisterPane(onLogin: () -> Unit, onSent: (String) -> Unit) {
    var user by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var pw by rememberSaveable { mutableStateOf("") }
    var agree by rememberSaveable { mutableStateOf(false) }
    var uHint by remember { mutableStateOf<Pair<String, Int>?>(null) }   // teks, 1 ok / -1 salah / 0 tunggu
    var uOk by remember { mutableStateOf<Boolean?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var terms by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf<String?>(null) }
    val shaker = remember { Shaker() }
    val scope = rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    // username diperiksa ke server 0,45 dtk setelah berhenti mengetik
    LaunchedEffect(user) {
        val v = user.trim().lowercase(); uOk = null
        if (v.isEmpty()) { uHint = null; return@LaunchedEffect }
        if (!Account.USER_RE.matches(v)) { uHint = "3–20 karakter: huruf kecil, angka, titik, garis bawah; diawali huruf." to -1; uOk = false; return@LaunchedEffect }
        uHint = "Memeriksa…" to 0
        delay(450)
        try { val (free, e) = Account.usernameFree(v); uOk = free; uHint = (if (free) "Username tersedia" else e ?: "Username sudah dipakai") to (if (free) 1 else -1) }
        catch (e: Exception) { uHint = "Tidak bisa memeriksa sekarang. Dicek lagi saat mendaftar." to 0 }
    }
    val s = if (pw.isEmpty()) 0 else strength(pw)

    val submit = {
        val u = user.trim().lowercase(); val em = email.trim()
        err = when {
            !Account.USER_RE.matches(u) -> "Username belum benar: 3–20 karakter, huruf kecil/angka/titik/garis bawah, diawali huruf."
            uOk == false -> "Username sudah dipakai atau tidak valid."
            !validEmail(em) -> "Format email belum benar. Contoh: nama@email.com"
            pw.length < 8 -> "Password minimal 8 karakter."
            !agree -> { scope.launch { shaker.shake() }; "Centang persetujuan Ketentuan & Privasi terlebih dahulu." }
            else -> null
        }
        if (err == null && !busy) {
            busy = true
            scope.launch {
                try {
                    Account.reserveUsername(u, em)
                    val confirm = Supa.signUp(em, pw, u)
                    if (confirm) sent = em else Account.afterSignIn()
                } catch (e: Exception) { err = e.message ?: "Gagal mendaftar." }
                busy = false
            }
        }
    }
    Column {
        Text("Daftar akun NinoNime", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        NnField("Username", user, { user = Account.cleanUsername(it); err = null }, placeholder = "contoh: nino_fan",
            keyboard = KeyboardOptions(imeAction = ImeAction.Next, capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            hint = uHint?.first, hintColor = when (uHint?.second) { 1 -> Nn.Ok; -1 -> Nn.RedT; else -> Nn.Mu })
        Spacer(Modifier.height(14.dp))
        NnField("Email", email, { email = it; err = null }, placeholder = "nama@email.com",
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            hint = if (email.isNotBlank() && !validEmail(email.trim())) "Format email belum benar. Contoh: nama@email.com" else null, hintColor = Nn.RedT)
        Spacer(Modifier.height(14.dp))
        NnField("Password", pw, { pw = it; err = null }, placeholder = "Minimal 8 karakter", password = true,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
        // meter kekuatan password
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val col = when (s) { 1 -> Nn.RedT; 2 -> Color(0xFFFFA36B); 3 -> Nn.Ok; else -> Nn.Line }
            repeat(3) { i -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < s) col else Nn.Line)) }
        }
        Text(
            when (s) { 0 -> "Kekuatan password"; 1 -> "Password lemah" + if (pw.length < 8) " (minimal 8 karakter)" else ""; 2 -> "Password sedang"; else -> "Password kuat" },
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.graphicsLayer { translationX = shaker.x.value * density }
                .clip(RoundedCornerShape(12.dp)).clickable { agree = !agree; err = null }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
                    .background(if (agree) Nn.Red else Color.Transparent)
                    .border(1.5.dp, if (agree) Nn.Red else Nn.Mu, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center,
            ) { if (agree) Icon(NnIcons.get("check", 3f), null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.size(10.dp))
            Text("Saya menyetujui ", style = MaterialTheme.typography.bodyMedium)
            Text("Ketentuan & Privasi", style = MaterialTheme.typography.bodyMedium, color = Nn.Gold, modifier = Modifier.clickable { terms = true })
        }
        ErrText(err)
        Spacer(Modifier.height(18.dp))
        NnButton("Daftar", { submit() }, busy = busy)
        Spacer(Modifier.height(10.dp))
        NnButton("Sudah punya akun? Masuk", onLogin, primary = false)
    }
    if (terms) TermsDialog { terms = false }
    sent?.let { em ->
        LaunchedEffect(em) {
            com.ninonime.app.ui.common.NnToast.show("Email konfirmasi dikirim ke $em. Cek kotak masuk atau spam, lalu kembali dan masuk.")
            sent = null; onSent(em); user = ""; email = ""; pw = ""; agree = false
        }
    }
}

@Composable
fun TermsDialog(onClose: () -> Unit) {
    NnAlert(
        onDismissRequest = onClose, containerColor = Nn.S2,
        title = { Text("Ketentuan & Privasi", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val sec = @Composable { h: String, items: List<String> ->
                    Text(h, style = MaterialTheme.typography.titleSmall, color = Nn.Gold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    items.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, color = Nn.Soft, modifier = Modifier.padding(bottom = 4.dp)) }
                }
                sec("Penggunaan", listOf("NinoNime hanya untuk pengguna yang diundang pemiliknya.", "NinoNime tidak menyediakan atau menautkan sumber bajakan. Tombol tonton hanya mengarah ke layanan resmi."))
                sec("Akun & keypass", listOf("Keypass bersifat pribadi: jangan dibagikan atau dijual.", "Pemilik dapat mencabut keypass bila ada penyalahgunaan."))
                sec("Data & privasi", listOf("Email, username, dan data akunmu disimpan di server untuk login dan akses.", "Password disimpan terenkripsi, bukan teks asli.", "Daftar favorit hanya disimpan di perangkatmu."))
            }
        },
        confirmButton = { NnTextButton(onClose) { Text("Tutup") } },
    )
}
