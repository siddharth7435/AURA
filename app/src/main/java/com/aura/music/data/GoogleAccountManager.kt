package com.aura.music.data

import android.content.Context
import android.content.Intent
import com.aura.music.BuildConfig
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException

/** Official Google sign-in only. Tokens are used by Google Play services and are not persisted by AURA. */
class GoogleAccountManager(context: Context) {
    private val appContext = context.applicationContext
    val clientIdConfigured: Boolean get() = BuildConfig.GOOGLE_SERVER_CLIENT_ID.isNotBlank()

    private val options: GoogleSignInOptions by lazy {
        val builder = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestEmail()
        if (clientIdConfigured) builder.requestIdToken(BuildConfig.GOOGLE_SERVER_CLIENT_ID)
        builder.build()
    }

    private val client by lazy { GoogleSignIn.getClient(appContext, options) }

    fun signInIntent(): Intent? = if (clientIdConfigured) client.signInIntent else null
    fun currentAccount(): GoogleSignInAccount? = GoogleSignIn.getLastSignedInAccount(appContext)

    fun accountFromResult(data: Intent?): GoogleSignInAccount =
        GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)

    fun signOut(onComplete: () -> Unit) {
        client.signOut().addOnCompleteListener { onComplete() }
    }
}
