package com.mks.store.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.security.Updater

/** App-wide update state: filled once when the app opens. */
object UpdateState {
    var available by mutableStateOf<Updater.Update?>(null)
}

/** Card on Home when a newer version is on GitHub. One tap downloads; Android then asks "Update". */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val u = UpdateState.available ?: return
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current

    MkCard(modifier.fillMaxWidth(), color = mk.primaryBg, shape = RoundedCornerShape(24.dp)) {
        Text(t("புது version வந்திருக்கு", "A new version is ready"), color = mk.primary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            t("தட்டினா download ஆகும். அப்புறம் download ஆன file-ஐ தட்டி \"Update\" பண்ணுங்க. Data அப்படியே இருக்கும்.",
                "Tap to download, then open the file and tap \"Update\". Your data stays."),
            color = mk.sub, fontSize = 14.sp
        )
        Spacer(Modifier.height(10.dp))
        PillButton(
            t("Update download பண்ணு", "Download update"),
            icon = Icons.Filled.SystemUpdate,
            modifier = Modifier.fillMaxWidth(),
            height = 52.dp,
            fontSize = 16,
            onClick = {
                if (!Updater.openDownload(ctx, u)) {
                    Toast.makeText(ctx, t("Browser திறக்க முடியல", "Could not open the browser"), Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}
