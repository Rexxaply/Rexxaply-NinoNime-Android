package com.google.android.libraries.identity.googleid

import androidx.credentials.CredentialOption

class GoogleIdTokenParsingException : Exception()
class GoogleIdTokenCredential private constructor(val idToken: String) {
    companion object {
        const val TYPE_GOOGLE_ID_TOKEN_CREDENTIAL = "google"
        fun createFrom(data: Any): GoogleIdTokenCredential = throw GoogleIdTokenParsingException()
    }
}
class GetGoogleIdOption : CredentialOption {
    class Builder {
        fun setServerClientId(s: String) = this
        fun setFilterByAuthorizedAccounts(b: Boolean) = this
        fun setAutoSelectEnabled(b: Boolean) = this
        fun setNonce(s: String) = this
        fun build() = GetGoogleIdOption()
    }
}
