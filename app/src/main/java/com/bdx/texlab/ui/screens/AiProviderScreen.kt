package com.bdx.texlab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.bdx.texlab.data.AiProviderInfo
import com.bdx.texlab.data.MembershipLevel
import kotlinx.coroutines.launch

/**
 * Lets a Max member answer "Ask AI" on their own Gemini, OpenAI or Grok key instead of the lab's.
 *
 * The key goes to the proxy, which holds it and calls the provider; it is never returned to the
 * app, and only its last four characters can be seen here again. Basic and Pro members can open the
 * screen but cannot save a key, and the proxy refuses one from them anyway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiProviderScreen(
    level: MembershipLevel?,
    onLoad: suspend () -> AiProviderInfo,
    onSave: suspend (provider: String, model: String, apiKey: String) -> AiProviderInfo,
    onRemove: suspend () -> AiProviderInfo,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf<AiProviderInfo?>(null) }
    var provider by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun adopt(next: AiProviderInfo) {
        info = next
        provider = next.initialProvider
        model = next.configured?.model.orEmpty()
    }

    LaunchedEffect(Unit) {
        loading = true
        runCatching { onLoad() }
            .onSuccess { adopt(it) }
            .onFailure { error = it.message ?: "The AI provider settings could not be loaded." }
        loading = false
    }

    fun save() {
        val chosen = provider.ifBlank { info?.initialProvider.orEmpty() }
        val key = apiKey.trim()
        if (chosen.isBlank()) {
            error = "Choose a provider first."
            return
        }
        if (key.length < 8) {
            error = "Paste the API key from your provider's console first."
            return
        }
        error = null
        notice = null
        saving = true
        scope.launch {
            try {
                adopt(onSave(chosen, model.trim(), key))
                apiKey = ""
                notice = "Verified and saved. Ask AI now answers on your own key."
            } catch (failure: Exception) {
                error = failure.message ?: "The key could not be saved."
            } finally {
                saving = false
            }
        }
    }

    fun remove() {
        error = null
        notice = null
        saving = true
        scope.launch {
            try {
                adopt(onRemove())
                apiKey = ""
                notice = "Removed. Ask AI answers on the lab's own key again."
            } catch (failure: Exception) {
                error = failure.message ?: "The key could not be removed."
            } finally {
                saving = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI provider") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Answer Ask AI with your own key",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Ask AI answers questions about a method. By default the lab's Gemini key " +
                    "does that; on Max you can paste your own Gemini, OpenAI or Grok key and the " +
                    "proxy will use that instead. Gemini can also read the method's attached PDF; " +
                    "OpenAI and Grok answer from the method's recorded details.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (level != MembershipLevel.MAX) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Your own AI key is a Max feature. You are on " +
                            "${level?.label ?: "Basic"}, so Ask AI keeps using the lab's key.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (loading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Loading…", style = MaterialTheme.typography.bodySmall)
                }
            }

            val current = info
            current?.configured?.let { configured ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("In use now", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = "${current.labelFor(configured.provider)} · ${configured.model}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Key ending ${configured.keyPreview}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            info?.let { loaded ->
                if (!loaded.options.isEmpty()) {
                    Text("Provider", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        loaded.options.forEach { option ->
                            FilterChip(
                                selected = option.id == provider,
                                onClick = {
                                    provider = option.id
                                    model = if (loaded.configured?.provider == option.id) {
                                        loaded.configured.model
                                    } else {
                                        option.modelHint
                                    }
                                },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    val selected = loaded.option(provider)
                    if (selected != null) {
                        Text(
                            text = if (selected.readsPdf) {
                                "This provider also reads the method's PDF."
                            } else {
                                "This provider answers from the recorded details only."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = model,
                    onValueChange = { if (it.length <= 120) model = it },
                    label = { Text("Model (optional)") },
                    placeholder = { Text(loaded.option(provider)?.modelHint ?: "provider default") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { if (it.length <= 300) apiKey = it },
                    label = { Text("API key") },
                    placeholder = { Text("Paste the key from your provider") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Button(
                    onClick = { save() },
                    enabled = !saving && loaded.canSet && apiKey.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Text("Checking key…", modifier = Modifier.padding(start = 10.dp))
                    } else {
                        Text(if (loaded.configured == null) "Save key" else "Replace key")
                    }
                }

                if (loaded.configured != null) {
                    OutlinedButton(
                        onClick = { remove() },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Remove saved key")
                    }
                }
            }

            error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            notice?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "The key is checked with the provider before it is saved, so a mistyped key " +
                    "is caught here rather than in a chat. It is then kept on the lab server so Ask " +
                    "AI can use it; it is never shown again in the app, and deleting it here deletes " +
                    "it there. Your questions still count against the daily Ask AI allowance.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
