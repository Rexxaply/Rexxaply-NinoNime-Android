package androidx.credentials

import android.content.Context
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException

// Masuk dengan Google memakai layanan Google di HP. Di PC tidak ada, jadi selalu berakhir dengan pesan "belum siap" dari Account.
interface Credential { val type: String }
interface CredentialOption
class CustomCredential(override val type: String, val data: Any) : Credential
class GetCredentialRequest {
    class Builder {
        fun addCredentialOption(o: CredentialOption) = this
        fun build() = GetCredentialRequest()
    }
}
class GetCredentialResponse(val credential: Credential)
class CredentialManager private constructor() {
    @Suppress("RedundantSuspendModifier")
    suspend fun getCredential(ctx: Context, request: GetCredentialRequest): GetCredentialResponse = throw GetCredentialProviderConfigurationException()
    companion object { fun create(ctx: Context) = CredentialManager() }
}
