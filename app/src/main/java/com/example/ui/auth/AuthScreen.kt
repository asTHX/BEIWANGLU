package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.components.AtelierDialog
import com.example.ui.components.AtelierPrimaryButton
import com.example.ui.components.atelierHorizonGlow
import com.example.ui.theme.CampusDepth
import com.example.ui.theme.CampusShapeTokens
import com.example.ui.theme.ChronoTypography
import com.example.ui.theme.EmphasizedTypography
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

const val GMS_UNAVAILABLE_MESSAGE =
    "当前设备未安装 Google Play 服务，无法云同步；数据已安全保存在本地，可使用离线 JSON 备份"

fun isGooglePlayServicesAvailable(context: Context): Boolean {
    val gmsResult = runCatching {
        val cls = Class.forName("com.google.android.gms.common.GoogleApiAvailability")
        val instance = cls.getMethod("getInstance").invoke(null)
        val statusCode = cls.getMethod("isGooglePlayServicesAvailable", Context::class.java)
            .invoke(instance, context) as Int
        statusCode == 0
    }.getOrNull()
    if (gmsResult != null) return gmsResult

    return runCatching {
        val pkgInfo = context.packageManager.getPackageInfo("com.google.android.gms", 0)
        pkgInfo.applicationInfo?.enabled != false
    }.getOrDefault(false)
}

private fun getGoogleWebClientId(context: Context): String? =
    context.getString(R.string.default_web_client_id).trim().takeIf { it.isNotEmpty() }

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = getGoogleWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }

    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(context, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (!isGooglePlayServicesAvailable(context)) {
        onAuthError(GMS_UNAVAILABLE_MESSAGE)
        return
    }
    val clientId = getGoogleWebClientId(context)
    if (clientId == null) {
        onAuthError("未配置 Google 登录服务；数据已安全保存在本地，可使用离线 JSON 备份")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val activity = context as? Activity
            val result = if (activity != null) {
                credentialManager.getCredential(activity, request)
            } else {
                credentialManager.getCredential(context, request)
            }
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                Firebase.auth.signInWithCredential(authCredential).await()
                onAuthSuccess()
            } else {
                onAuthError("凭证类型不匹配，请稍后重试")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: GetCredentialUnsupportedException) {
            Log.w("Auth", "Credential Manager unsupported (likely missing GMS)", e)
            onAuthError(GMS_UNAVAILABLE_MESSAGE)
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.w("Auth", "Credential provider missing (likely missing GMS)", e)
            onAuthError(GMS_UNAVAILABLE_MESSAGE)
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credential available", e)
            if (!isGooglePlayServicesAvailable(context)) {
                onAuthError(GMS_UNAVAILABLE_MESSAGE)
            } else {
                onAuthError("当前设备暂无可用的 Google 账号，请先在系统设置中登录 Google 账号，或使用离线 JSON 备份")
            }
        } catch (e: GetCredentialException) {
            Log.e("Auth", "Google Sign-In credential error", e)
            val msgLower = e.message.orEmpty().lowercase()
            if (!isGooglePlayServicesAvailable(context) ||
                msgLower.contains("provider") ||
                msgLower.contains("gms") ||
                msgLower.contains("play services") ||
                msgLower.contains("unavailable") ||
                msgLower.contains("not supported")
            ) {
                onAuthError(GMS_UNAVAILABLE_MESSAGE)
            } else {
                onAuthError("Google 登录暂时不可用，数据已安全保存在本地，可使用离线 JSON 备份")
            }
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            val msgLower = e.message.orEmpty().lowercase()
            if (!isGooglePlayServicesAvailable(context) ||
                msgLower.contains("gms") ||
                msgLower.contains("play services") ||
                msgLower.contains("provider")
            ) {
                onAuthError(GMS_UNAVAILABLE_MESSAGE)
            } else {
                onAuthError(e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Google 登录失败，数据已安全保存在本地")
            }
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    onSignOutComplete: () -> Unit,
    scope: CoroutineScope
) {
    Firebase.auth.signOut()
    scope.launch {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.e("Auth", "Failed to clear credential state", e)
        } finally {
            onSignOutComplete()
        }
    }
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .atelierHorizonGlow(intensity = 0.9f)
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CampusShapeTokens.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = CampusDepth.hairlineBorder(emphasis = true),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.School,
                            contentDescription = "学途备忘录图标",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "学途备忘录",
                    style = EmphasizedTypography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "专为大学生打造的 DDL 倒计时、教学周历排期、富文本图文笔记与多端离线云同步助手",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CampusShapeTokens.large,
                    color = CampusDepth.editorialCardContainer(),
                    border = CampusDepth.hairlineBorder(),
                    shadowElevation = CampusDepth.cardShadowElevation(isRaised = true)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        FeatureRow(
                            icon = Icons.Filled.AlarmOn,
                            title = "紧急 DDL 倒计时与防杀后台强提醒",
                            subtitle = "常驻通知栏看板 + 桌面小组件 + 系统精确闹钟联动"
                        )
                        FeatureRow(
                            icon = Icons.Filled.CalendarMonth,
                            title = "日 / 周 / 月三视图教学周历",
                            subtitle = "直观总览截止排期，点击任意日期格子直接新建或编辑"
                        )
                        FeatureRow(
                            icon = Icons.Filled.EditNote,
                            title = "富文本格式化与课堂图文混排",
                            subtitle = "支持加粗、斜体、下划线及插入课件板书图片"
                        )
                        FeatureRow(
                            icon = Icons.Filled.CloudSync,
                            title = "云端备份、多端实时同步与离线编辑",
                            subtitle = "无网环境下依然顺畅录入，联网后自动同步至云端"
                        )
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                if (isLoading) {
                    Surface(
                        shape = CampusShapeTokens.pill,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = CampusDepth.hairlineBorder(emphasis = true),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "正在连接 Google 账号...",
                                style = EmphasizedTypography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else {
                    AtelierPrimaryButton(
                        text = "Sign in with Google · 开启云同步备忘",
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("google_sign_in_button")
                    )
                }
            }
        }
    }

    errorMessage?.let { msg ->
        AtelierDialog(
            onDismissRequest = { errorMessage = null },
            title = "无法开启云同步",
            actions = {
                AtelierPrimaryButton(
                    text = "知道了",
                    onClick = { errorMessage = null },
                    modifier = Modifier.testTag("auth_error_dialog_confirm_btn")
                )
            }
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CampusShapeTokens.medium)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
