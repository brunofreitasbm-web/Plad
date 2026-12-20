package com.plad.app.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Login Google com o escopo `drive.file` (só os arquivos que o Plad cria).
 * O token de acesso dura cerca de 1 h e fica guardado criptografado; quando vence, pede outro sem tela.
 * Quem mostra a tela de permissão é a interface: [consentIntent] devolve o que abrir e [saveResult] guarda o resultado.
 */
object DriveClient {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val TTL_MS = 50 * 60_000L

    private fun prefs(ctx: Context) = EncryptedSharedPreferences.create(
        ctx, "drive_auth", MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    private suspend fun authorize(ctx: Context): AuthorizationResult = suspendCancellableCoroutine { k ->
        Identity.getAuthorizationClient(ctx).authorize(request)
            .addOnSuccessListener { k.resume(it) }.addOnFailureListener { k.resumeWithException(it) }
    }

    /** O usuário já deu permissão alguma vez? Sem isso o envio ao Drive é simplesmente ignorado. */
    fun connected(ctx: Context) = prefs(ctx).getBoolean("connected", false)

    /** Token válido, ou null se for preciso o usuário tocar em "Conectar Google Drive" de novo. Erros de rede sobem como exceção. */
    suspend fun token(ctx: Context): String? {
        val p = prefs(ctx)
        p.getString("token", null)?.takeIf { System.currentTimeMillis() < p.getLong("until", 0) }?.let { return it }
        val r = authorize(ctx)
        if (r.hasResolution()) { p.edit().putBoolean("connected", false).apply(); return null }
        return r.accessToken?.also { store(ctx, it) }
    }

    /** Para a tela de Ajustes: abrir com `IntentSenderRequest` quando não for nulo. */
    suspend fun consentIntent(ctx: Context): PendingIntent? = authorize(ctx).let { if (it.hasResolution()) it.pendingIntent else { it.accessToken?.let { t -> store(ctx, t) }; null } }

    /** Chamar com o `Intent` que voltou da tela de permissão. */
    fun saveResult(ctx: Context, data: Intent?) {
        Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(data).accessToken?.let { store(ctx, it) }
    }

    /** Texto em português para o erro do login; o código 10 é o app sem OAuth configurado no Google Cloud. */
    fun explain(e: Throwable): String = when ((e as? ApiException)?.statusCode) {
        10, 12500 -> "O Google não reconheceu o app. Falta configurar o login no Google Cloud (veja docs/google-drive-setup.md)."
        7 -> "Sem internet. Tente de novo."
        else -> "Não deu para abrir o login do Google (${e.javaClass.simpleName}: ${(e as? ApiException)?.statusCode ?: e.message?.take(60)})."
    }

    fun disconnect(ctx: Context) = prefs(ctx).edit().clear().apply()

    private fun store(ctx: Context, token: String) =
        prefs(ctx).edit().putString("token", token).putLong("until", System.currentTimeMillis() + TTL_MS).putBoolean("connected", true).apply()

    /** Token vencido antes da hora (401): esquece o guardado para pegar outro. */
    fun forget(ctx: Context) = prefs(ctx).edit().remove("token").apply()
}
