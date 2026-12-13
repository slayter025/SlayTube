package com.slaytercitytv.slaytube.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links
import java.net.URLEncoder

/** strony na skróty w przeglądarce (wersje mobilne, lżejsze na telefonie) */
private val shortcuts = listOf(
    "YouTube" to "https://m.youtube.com/",
    "CDA" to "https://www.cda.pl/",
    "TVP VOD" to "https://vod.tvp.pl/",
    "Vimeo" to "https://vimeo.com/",
    "SoundCloud" to "https://m.soundcloud.com/",
    "Dailymotion" to "https://www.dailymotion.com/",
    "Twitch" to "https://m.twitch.tv/",
)

/** link -> ten link, a zwykły tekst -> wyszukiwanie w internecie */
fun addressFor(input: String): String? {
    val t = input.trim()
    if (t.isEmpty()) return null
    return if (Links.looksLikeUrl(t) || (!t.contains(' ') && Regex("""^[\w-]+(\.[\w-]+)+$""").matches(t))) {
        if (t.startsWith("http", true)) t else "https://$t"
    } else {
        "https://duckduckgo.com/?q=" + URLEncoder.encode(t, "UTF-8")
    }
}

/** "Przejdź do strony": wpisanie adresu albo jedna z popularnych stron */
@Composable
fun GoToDialog(current: String, onGo: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val go = { addressFor(text)?.let(onGo) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Language, null) },
        title = { Text(L.s(R.string.goto_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(current.removePrefix("https://").take(60), maxLines = 1) },
                    label = { Text(L.s(R.string.goto_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { go() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text(L.s(R.string.goto_popular), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    shortcuts.forEach { (name, url) ->
                        Text(
                            name,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable { onGo(url) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { go() }, enabled = text.isNotBlank()) { Text(L.s(R.string.goto_go)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.cancel)) } },
    )
}
