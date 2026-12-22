package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Rule
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.BuildConfig
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.AiUiState
import com.example.ui.AppRoute
import com.example.ui.theme.MouseLabSpacing

@Composable
fun AiAssistantLauncher(
    aiState: AiUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusy = aiState is AiUiState.Loading || aiState is AiUiState.Streaming
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
        shadowElevation = 6.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("ai_launcher_btn")
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = if (isBusy) "解析中…" else "AI 助手",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantPanel(
    sizeTier: WindowSizeTier,
    currentRoute: AppRoute,
    selectedZone: String,
    prompt: String,
    onPromptChange: (String) -> Unit,
    aiState: AiUiState,
    onSubmitDeepSeek: (String) -> Unit,
    onSubmitGemini: () -> Unit,
    onSubmitRuleEngine: () -> Unit,
    onOpenTemplates: () -> Unit,
    onDismissError: () -> Unit,
    onDismiss: () -> Unit
) {
    if (sizeTier == WindowSizeTier.Compact) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.testTag("ai_panel_mobile_sheet")
        ) {
            AiAssistantPanelBody(
                currentRoute = currentRoute,
                selectedZone = selectedZone,
                prompt = prompt,
                onPromptChange = onPromptChange,
                aiState = aiState,
                onSubmitDeepSeek = onSubmitDeepSeek,
                onSubmitGemini = onSubmitGemini,
                onSubmitRuleEngine = onSubmitRuleEngine,
                onOpenTemplates = onOpenTemplates,
                onDismissError = onDismissError,
                onDismiss = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = MouseLabSpacing.lg)
                    .padding(bottom = MouseLabSpacing.lg)
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(onClick = onDismiss)
                .safeDrawingPadding()
                .padding(MouseLabSpacing.xl),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .width(400.dp)
                    .clickable(enabled = false) {}
                    .testTag("ai_panel_side_panel")
            ) {
                AiAssistantPanelBody(
                    currentRoute = currentRoute,
                    selectedZone = selectedZone,
                    prompt = prompt,
                    onPromptChange = onPromptChange,
                    aiState = aiState,
                    onSubmitDeepSeek = onSubmitDeepSeek,
                    onSubmitGemini = onSubmitGemini,
                    onSubmitRuleEngine = onSubmitRuleEngine,
                    onOpenTemplates = onOpenTemplates,
                    onDismissError = onDismissError,
                    onDismiss = onDismiss,
                    modifier = Modifier.padding(MouseLabSpacing.lg)
                )
            }
        }
    }
}

fun contextSamplePromptForRoute(route: AppRoute): String = when (route) {
    AppRoute.BOARD -> "D2的全部小鼠换到D4笼"
    AppRoute.LITTERS, AppRoute.WEANING -> "E2新增8只幼鼠，窝号L242"
    AppRoute.GENOTYPING -> "ErbB4-flox F/F、Villin-Cre +/- 的小鼠为 544、560"
    else -> "B6 笼新增一只雄鼠"
}

@Composable
private fun AiAssistantPanelBody(
    currentRoute: AppRoute,
    selectedZone: String,
    prompt: String,
    onPromptChange: (String) -> Unit,
    aiState: AiUiState,
    onSubmitDeepSeek: (String) -> Unit,
    onSubmitGemini: () -> Unit,
    onSubmitRuleEngine: () -> Unit,
    onOpenTemplates: () -> Unit,
    onDismissError: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showKey by remember { mutableStateOf(false) }
    val isBusy = aiState is AiUiState.Loading || aiState is AiUiState.Streaming
    val contextSamplePrompt = contextSamplePromptForRoute(currentRoute)
    if (showKey && !BuildConfig.OFFLINE_ONLY) {
        var key by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showKey = false },
            title = { Text("DeepSeek · 单次授权") },
            text = {
                Column {
                    Text("将发送当前指令至 DeepSeek，可能产生费用。不会附加本地鼠库。请勿输入敏感数据。密钥不保存。")
                    OutlinedTextField(key, { key = it }, singleLine = true,
                        label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                }
            },
            confirmButton = {
                Button(enabled = key.isNotBlank() && !isBusy && prompt.isNotBlank(), onClick = {
                    onSubmitDeepSeek(key.trim())
                    key = ""
                    showKey = false
                }) { Text("发送并解析") }
            },
            dismissButton = { TextButton({ showKey = false }) { Text("取消") } }
        )
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI 科研助手",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "上下文：${currentRoute.title} · $selectedZone",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("ai_panel_close_btn")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭 AI 科研助手")
            }
        }

        OutlinedTextField(
            value = prompt,
            onValueChange = onPromptChange,
            placeholder = {
                Text(
                    text = "输入小鼠操作或查询指令……",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            minLines = 3,
            maxLines = 5,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 112.dp)
                .testTag("ai_prompt_input")
        )

        if (aiState is AiUiState.Streaming) {
            Text(
                text = "Gemini AI 正在流式解析科研指令（已接收 ${aiState.charsCount} 字符）…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (aiState is AiUiState.Error) {
            MouseLabSurfaceCard(
                level = SurfaceCardLevel.Outlined,
                contentPadding = PaddingValues(MouseLabSpacing.sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text(
                        text = "${aiState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭错误提示")
                    }
                }
                Spacer(Modifier.heightIn(min = MouseLabSpacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)) {
                    if (aiState.message.startsWith("Gemini") && BuildConfig.GEMINI_ENABLED) OutlinedButton(
                        onClick = onSubmitGemini,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重试 Gemini")
                    }
                    Button(
                        onClick = onSubmitRuleEngine,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("fallback_rule_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Rule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("本地规则引擎")
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)) {
            Text(
                text = "示例提示",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                onClick = { onPromptChange(contextSamplePrompt) },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = contextSamplePrompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!BuildConfig.OFFLINE_ONLY) {
            Text("可选在线解析 · 发送当前指令到所选服务", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)) {
                if (BuildConfig.GEMINI_ENABLED) OutlinedButton(onSubmitGemini, enabled = !isBusy && prompt.isNotBlank()) { Text("Gemini") }
                OutlinedButton({ showKey = true }, enabled = !isBusy && prompt.isNotBlank()) { Text("DeepSeek") }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MouseLabSpacing.sm)
        ) {
            MouseLabTextButton(
                text = "指令模板",
                onClick = onOpenTemplates,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_templates_button")
            )
            MouseLabPrimaryButton(
                text = if (isBusy) "解析中…" else "离线解析",
                onClick = onSubmitRuleEngine,
                enabled = prompt.isNotBlank() && !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_submit_button")
            )
        }
    }
}
