package com.capybara.animes

import android.content.Context
import android.content.Intent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

private const val RELEASE = "https://github.com/chaoshubopensource/Capybara-Animes-TV/releases/download/cel/"

private suspend fun newest(): Int = withContext(Dispatchers.IO) {
    runCatching { URL(RELEASE + "version.txt").readText().trim().toInt() }.getOrDefault(0)
}

private suspend fun download(ctx: Context): File = withContext(Dispatchers.IO) {
    val file = File(ctx.cacheDir, "atualizacao.apk")
    URL(RELEASE + "CapybaraAnimes.apk").openStream().use { input -> file.outputStream().use { input.copyTo(it) } }
    file
}

/** avisa quando tem versão nova e instala por cima, sem desinstalar */
@Composable
fun UpdateCheck() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var found by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        @Suppress("DEPRECATION")
        val mine = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode
        val v = newest()
        if (v > mine) found = v
    }
    if (found == 0) return
    AlertDialog(
        onDismissRequest = { found = 0 },
        title = { Text("Tem atualização") },
        text = { Text(state.ifEmpty { "Saiu uma versão nova do Capybara Animes." }) },
        confirmButton = {
            TextButton(enabled = state != "Baixando...", onClick = {
                state = "Baixando..."
                scope.launch {
                    runCatching {
                        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", download(ctx))
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        state = "Toque em Atualizar pra abrir o instalador de novo."
                    }.onFailure { state = "Não deu pra baixar. Tente de novo." }
                }
            }) { Text("Atualizar", color = accent) }
        },
        dismissButton = { TextButton(onClick = { found = 0 }) { Text("Depois", color = Color.White) } }
    )
}
