package io.github.cfraz89.slipstream

import android.content.Context

/** What each setup step on the main screen is for, and how to see to it by hand. */
object SetupHelp {
    fun installShizuku(context: Context) = Help(
        context.getString(R.string.setup_help_install_shizuku_title),
        context.getString(R.string.setup_help_install_shizuku_why),
        listOf(
            context.getString(R.string.setup_help_install_shizuku_step1),
            context.getString(R.string.setup_help_install_shizuku_step2),
            context.getString(R.string.setup_help_install_shizuku_step3),
        ),
    )

    private fun startShizuku(context: Context) = Help(
        context.getString(R.string.setup_help_start_shizuku_title),
        context.getString(R.string.setup_help_start_shizuku_why),
        listOf(
            context.getString(R.string.setup_help_start_shizuku_step1),
            context.getString(R.string.setup_help_start_shizuku_step2),
            context.getString(R.string.setup_help_start_shizuku_step3),
        ),
    )

    /** On the start screen, where it says what Shizuku is still for. */
    fun shizukuStopped(context: Context) = Help(
        context.getString(R.string.setup_help_start_shizuku_title),
        context.getString(R.string.setup_help_shizuku_stopped_why),
        startShizuku(context).steps,
    )

    fun installAndroidAuto(context: Context) = Help(
        context.getString(R.string.setup_help_install_aa_title),
        context.getString(R.string.setup_help_install_aa_why),
        listOf(
            context.getString(R.string.setup_help_install_aa_step1),
            context.getString(R.string.setup_help_install_aa_step2),
        ),
    )

    fun headUnitServer(context: Context) = Help(
        context.getString(R.string.setup_help_head_unit_server_title),
        context.getString(R.string.setup_help_head_unit_server_why),
        listOf(
            context.getString(R.string.setup_help_head_unit_server_step1),
            context.getString(R.string.setup_help_head_unit_server_step2),
            context.getString(R.string.setup_help_head_unit_server_step3),
            context.getString(R.string.setup_help_head_unit_server_step4),
        ),
    )

    fun modes(context: Context) = Help(
        context.getString(R.string.setup_help_modes_title),
        context.getString(R.string.setup_help_modes_why),
        listOf(
            context.getString(R.string.setup_help_modes_step1),
            context.getString(R.string.setup_help_modes_step2),
        ),
    )

    fun allowShizuku(context: Context) = Help(
        context.getString(R.string.setup_help_allow_shizuku_title),
        context.getString(R.string.setup_help_allow_shizuku_why),
        listOf(
            context.getString(R.string.setup_help_allow_shizuku_step1),
            context.getString(R.string.setup_help_allow_shizuku_step2),
        ),
    )

    fun permissions(context: Context) = Help(
        context.getString(R.string.setup_help_permissions_title),
        context.getString(R.string.setup_help_permissions_why),
        listOf(
            context.getString(R.string.setup_help_permissions_step1),
            context.getString(R.string.setup_help_permissions_step2),
        ),
    )

    fun bluetooth(context: Context) = Help(
        context.getString(R.string.setup_help_bluetooth_title),
        context.getString(R.string.setup_help_bluetooth_why),
        listOf(context.getString(R.string.setup_help_bluetooth_step1)),
    )

    fun tailscale(context: Context) = Help(
        context.getString(R.string.setup_help_tailscale_title),
        context.getString(R.string.setup_help_tailscale_why),
        listOf(
            context.getString(R.string.setup_help_tailscale_step1),
            context.getString(R.string.setup_help_tailscale_step2),
            context.getString(R.string.setup_help_tailscale_step3),
            context.getString(R.string.setup_help_tailscale_step4),
        ),
    )

    fun vpn(context: Context) = Help(
        context.getString(R.string.setup_help_vpn_title),
        context.getString(R.string.setup_help_vpn_why),
        listOf(
            context.getString(R.string.setup_help_vpn_step1),
            context.getString(R.string.setup_help_vpn_step2),
            context.getString(R.string.setup_help_vpn_step3),
        ),
    )
}
