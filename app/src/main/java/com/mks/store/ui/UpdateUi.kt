package com.mks.store.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.security.Updater
import kotlinx.coroutines.launch

/** App-wide update state: filled once when the app opens. */
object UpdateState {
    var available by mutableStateOf<Updater.Update?>(null)
    var progress by mutableStateOf(-1) // -1 = not downloading
}

/** Card on Home when a newer version is on GitHub. One tap downloads; Android then asks "Update". */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val u = UpdateState.available ?: return
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloading = UpdateState.progress >= 0

    MkCard(modifier.fillMaxWidth(), color = mk.primaryBg, shape = RoundedCornerShape(24.dp)) {
        Text(t("புது version வந்திருக்கு", "A new version is ready"), color = mk.primary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(t("உங்க data அப்படியே இருக்கும்", "Your data stays as it is"), color = mk.sub, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        if (downloading) {
            LinearProgressIndicator(progress = { UpdateState.progress / 100f }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Text(t("Download ஆகுது… ${UpdateState.progress}%", "Downloading… ${UpdateState.progress}%"), color = mk.sub, fontSize = 14.sp)
        } else {
            PillButton(
                t("Update பண்ணு", "Update now"),
                icon = Icons.Filled.SystemUpdate,
                modifier = Modifier.fillMaxWidth(),
                height = 52.dp,
                fontSize = 16,
                onClick = {
                    if (!Updater.ensureInstallAllowed(ctx)) {
                        Toast.makeText(
                            ctx,
                            t("\"Allow\" on பண்ணிட்டு திரும்ப வந்து மறுபடி தட்டுங்க", "Turn on \"Allow\", come back and tap again"),
                            Toast.LENGTH_LONG
                        ).show()
                        return@PillButton
                    }
                    UpdateState.progress = 0
                    scope.launch {
                        try {
                            val apk = Updater.download(ctx, u) { UpdateState.progress = it }
                            UpdateState.progress = -1
                            Updater.install(ctx, apk)
                        } catch (e: Exception) {
                            UpdateState.progress = -1
                            Toast.makeText(ctx, t("Download ஆகல. Internet check பண்ணிட்டு மறுபடி தட்டுங்க", "Download failed. Check internet and try again"), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }
    }
}
