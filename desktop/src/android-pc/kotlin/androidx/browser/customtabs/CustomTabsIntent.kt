package androidx.browser.customtabs

import android.content.Context
import android.net.Uri
import com.ninonime.desktop.platform.Browser

/** Di PC tautan dibuka di browser bawaan. */
class CustomTabsIntent {
    fun launchUrl(ctx: Context, uri: Uri) { Browser.open(uri.toString()) }
    class Builder {
        fun setShowTitle(on: Boolean) = this
        fun build() = CustomTabsIntent()
    }
}
