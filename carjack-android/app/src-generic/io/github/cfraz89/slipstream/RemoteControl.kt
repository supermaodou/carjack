package io.github.cfraz89.slipstream

import android.content.Context

/**
 * The controls the phone remote shows, each a setting. The keys send what the head unit's
 * switchgear would.
 */
enum class RemoteControl(private val pref: String, val title: Int, val icon: Int, private val byDefault: Boolean) {
    /** The launcher's shortcuts and all apps, opened on the head unit: Slipstream mode only. */
    APPS("remote_apps", R.string.remote_apps, R.drawable.ic_sl_apps, true),
    DPAD("remote_dpad", R.string.remote_dpad, R.drawable.ic_sl_dpad, true),
    MEDIA("remote_media", R.string.remote_media_buttons, R.drawable.ic_sl_music, true),
    NAV("remote_nav", R.string.remote_back_home, R.drawable.ic_sl_home, true);

    fun shown(context: Context) = Variant.prefs(context).getBoolean(pref, byDefault)

    fun setShown(context: Context, on: Boolean) {
        Variant.prefs(context).edit().putBoolean(pref, on).apply()
    }

    companion object {
        fun shown(context: Context) = entries.filter { it.shown(context) }.toSet()
    }
}
