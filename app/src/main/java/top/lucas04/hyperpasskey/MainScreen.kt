// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Lucas04-nhr
// Adapted from MainScreen.kt of Hyper eSIM.

@file:JvmName("MainScreen")

package top.lucas04.hyperpasskey

import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.local.esimh4ui.AppMiuixTheme
import io.github.local.esimh4ui.BannerTag
import io.github.local.esimh4ui.BarItem
import io.github.local.esimh4ui.MiuixBottomBar
import io.github.local.esimh4ui.MiuixCard
import io.github.local.esimh4ui.MiuixInfoLine
import io.github.local.esimh4ui.MiuixPage
import io.github.local.esimh4ui.MiuixRowIcon
import io.github.local.esimh4ui.MiuixStatusCard
import io.github.local.esimh4ui.PageBackground
import io.github.local.esimh4ui.SettingsNavigation
import io.github.local.esimh4ui.SettingsRoute
import io.github.local.esimh4ui.StatusMode
import io.github.local.esimh4ui.ThemeConfig
import io.github.local.esimh4ui.ThemePage
import io.github.local.esimh4ui.VersionedDropdownPreference
import io.github.local.esimh4ui.installerx.navigation.LocalNavigator
import io.github.local.esimh4ui.rememberSettingsBackStack
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import io.github.local.esimh4ui.R as UiR

/**
 * The main screen: home and settings in a pager, with the Miuix bottom bar and, on each page, a
 * large-title top bar. [MainActivity] calls this and keeps the logic.
 */
fun setMainContent(activity: MainActivity, state: MainUiState) {
    activity.setContent {
        val controller = remember {
            ThemeController(if (ThemeConfig.dynamicColor) ColorSchemeMode.MonetSystem else ColorSchemeMode.System)
        }
        AppMiuixTheme(controller = controller) {
            MainContent(activity, state)
        }
    }
}

private enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int, val pageId: Int) {
    HOME(R.string.tab_home, R.drawable.ic_home_24, MainActivity.PAGE_HOME),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings_24, MainActivity.PAGE_SETTINGS),
}

@Composable
private fun MainContent(activity: MainActivity, state: MainUiState) {
    val colors = MiuixTheme.colorScheme
    val scope = rememberCoroutineScope()
    val tabs = Tab.entries
    val pagerState = rememberPagerState(
        initialPage = tabs.indexOfFirst { it.pageId == state.currentPage }.coerceAtLeast(0),
    ) { tabs.size }
    val current = tabs[pagerState.currentPage]
    SideEffect { state.currentPage = current.pageId }

    val haptic = LocalHapticFeedback.current
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pagerState, haptic) {
        var swipeStartPage: Int? = null
        snapshotFlow { Triple(isDragged, pagerState.isScrollInProgress, pagerState.settledPage) }
            .collect { (dragging, scrolling, settledPage) ->
                if (dragging && swipeStartPage == null) {
                    swipeStartPage = settledPage
                }
                // Wait for the fling to settle; canceled swipes and programmatic navigation stay silent.
                if (!dragging && !scrolling) {
                    if (swipeStartPage != null && swipeStartPage != settledPage) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    }
                    swipeStartPage = null
                }
            }
    }

    val settingsStack = rememberSettingsBackStack()
    val settingsDetail = settingsStack.size > 1
    // Nested destinations own back until their stack returns to the settings index.
    BackHandler(enabled = current != Tab.HOME && !settingsDetail) {
        scope.launch { pagerState.animateScrollToPage(tabs.indexOf(Tab.HOME)) }
    }

    // What the liquid glass bottom bar samples: the pages and the background.
    val backdrop = rememberLayerBackdrop()
    Scaffold(
        containerColor = colors.surface,
        bottomBar = {
            if (!settingsDetail) MiuixBottomBar(
                items = tabs.map { BarItem(stringResource(it.label), it.icon) },
                selected = pagerState.currentPage,
                onSelect = { index ->
                    // Both indicator drags and label taps use this callback.
                    if (index != pagerState.targetPage) {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        scope.launch { pagerState.animateScrollToPage(index) }
                    }
                },
                backdrop = backdrop,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.surface),
        ) {
            // One background behind all pages, so it stays put while the pages are swiped.
            PageBackground()
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = tabs.size - 1,
                userScrollEnabled = !settingsDetail,
                key = { tabs[it] },
            ) { index ->
                // The pages run under the bottom bar and keep its height free at the end.
                val bottom = innerPadding.calculateBottomPadding()
                when (tabs[index]) {
                    Tab.HOME -> HomePage(activity, state, bottom)
                    Tab.SETTINGS -> SettingsPage(activity, state, bottom, backdrop, settingsStack)
                }
            }
        }
    }
}

/** The small spinner in the top bar while the status is being read. */
@Composable
private fun RowScope.BusyIndicator(show: Boolean) {
    AnimatedVisibility(visible = show) {
        InfiniteProgressIndicator(
            modifier = Modifier.padding(end = 16.dp),
            color = MiuixTheme.colorScheme.primary,
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Home
// -------------------------------------------------------------------------------------------------

@Composable
private fun HomePage(activity: MainActivity, state: MainUiState, bottom: Dp) {
    val status = state.status
    var refreshing by remember { mutableStateOf(false) }
    val refreshedText = stringResource(R.string.snack_refreshed)
    MiuixPage(
        title = stringResource(R.string.app_name),
        bottomPadding = bottom,
        drawBackground = false,
        isRefreshing = refreshing,
        onRefresh = {
            refreshing = true
            activity.refresh {
                refreshing = false
                activity.showToast(refreshedText)
            }
        },
        actions = { BusyIndicator(state.busy && !refreshing) },
    ) {
        item(key = "status") {
            AnimatedContent(targetState = status, contentKey = { it?.hooks }, label = "homeStatus") {
                StatusCard(activity, it)
            }
        }
        item(key = "systemTitle") { SmallTitle(text = stringResource(R.string.section_system)) }
        item(key = "system") {
            MiuixCard {
                val loading = "…"
                MiuixInfoLine(
                    stringResource(R.string.info_hooks),
                    if (status == null) loading else stringResource(hooksText(status.hooks)),
                    valueColor = when (status?.hooks) {
                        null -> null
                        ModuleStatus.Hooks.CURRENT -> Color(activity.paletteColors().success)
                        else -> Color(activity.paletteColors().error)
                    },
                )
                MiuixInfoLine(stringResource(R.string.info_passkey), status?.passkeyProvider ?: loading)
                MiuixInfoLine(stringResource(R.string.info_autofill), status?.autofillProvider ?: loading)
                MiuixInfoLine(
                    stringResource(R.string.info_file_manager),
                    when (status?.fileManagerInstalled) {
                        null -> loading
                        true -> stringResource(R.string.installed)
                        false -> stringResource(R.string.not_installed)
                    },
                )
            }
        }
        item(key = "passwordsTitle") { SmallTitle(text = stringResource(R.string.section_passwords)) }
        item(key = "passwords") {
            MiuixCard {
                ArrowPreference(
                    title = stringResource(R.string.open_passwords),
                    summary = stringResource(R.string.open_passwords_summary),
                    startAction = { MiuixRowIcon(R.drawable.ic_shield_24) },
                    onClick = { activity.openPasswords() },
                )
                ArrowPreference(
                    title = stringResource(R.string.open_preferred),
                    startAction = { MiuixRowIcon(R.drawable.ic_person_24) },
                    onClick = { activity.openPreferredProvider() },
                )
                ArrowPreference(
                    title = stringResource(R.string.pin_passwords),
                    startAction = { MiuixRowIcon(R.drawable.ic_home_24) },
                    onClick = { activity.pinPasswordsShortcut() },
                )
            }
        }
        item(key = "pickerTitle") { SmallTitle(text = stringResource(R.string.section_picker)) }
        item(key = "picker") {
            MiuixCard {
                ArrowPreference(
                    title = stringResource(R.string.test_picker),
                    startAction = { MiuixRowIcon(UiR.drawable.ic_image_24) },
                    onClick = { activity.testPicker() },
                )
            }
        }
    }
}

@StringRes
private fun hooksText(hooks: ModuleStatus.Hooks): Int = when (hooks) {
    ModuleStatus.Hooks.INACTIVE -> R.string.hooks_inactive
    ModuleStatus.Hooks.CURRENT -> R.string.hooks_current
    ModuleStatus.Hooks.OUTDATED -> R.string.hooks_outdated
    ModuleStatus.Hooks.NOT_IN_SCOPE -> R.string.hooks_not_in_scope
    ModuleStatus.Hooks.NOT_LOADED -> R.string.hooks_not_loaded
}

@Composable
private fun StatusCard(activity: MainActivity, status: ModuleStatus?) {
    val palette = activity.paletteColors()
    if (status == null) {
        MiuixStatusCard(palette, StatusMode.LOADING, stringResource(R.string.status_loading))
        return
    }
    when (status.hooks) {
        ModuleStatus.Hooks.CURRENT -> MiuixStatusCard(
            palette = palette,
            mode = StatusMode.OK,
            title = stringResource(R.string.status_active),
            text = "v" + AboutInfo.versionName(activity),
            tags = listOfNotNull(status.framework?.let { BannerTag(it, true) }),
        )
        ModuleStatus.Hooks.INACTIVE -> MiuixStatusCard(
            palette = palette,
            mode = StatusMode.ERROR,
            title = stringResource(R.string.status_inactive),
            text = stringResource(R.string.status_inactive_text),
        )
        // Restarting would not help here
        ModuleStatus.Hooks.NOT_IN_SCOPE -> MiuixStatusCard(
            palette = palette,
            mode = StatusMode.ERROR,
            title = stringResource(R.string.status_not_in_scope),
            text = stringResource(R.string.status_not_in_scope_text),
        )
        else -> MiuixStatusCard(
            palette = palette,
            mode = StatusMode.ERROR,
            title = stringResource(R.string.status_restart),
            text = stringResource(
                if (status.hooks == ModuleStatus.Hooks.OUTDATED) R.string.status_outdated_text else R.string.status_not_loaded_text,
            ),
            actionText = stringResource(R.string.soft_reboot),
            onAction = { activity.askSoftReboot() },
        )
    }
}

// -------------------------------------------------------------------------------------------------
// Settings
// -------------------------------------------------------------------------------------------------

@Composable
private fun SettingsPage(
    activity: MainActivity,
    state: MainUiState,
    bottom: Dp,
    backdrop: LayerBackdrop,
    backStack: NavBackStack,
) {
    @Composable
    fun PrefSwitch(key: String, @StringRes title: Int, @StringRes summary: Int, @DrawableRes icon: Int) {
        SwitchPreference(
            checked = state.switches[key] ?: true,
            onCheckedChange = { activity.setSwitch(key, it) },
            title = stringResource(title),
            summary = stringResource(summary),
            startAction = { MiuixRowIcon(icon) },
            enabled = state.connected,
        )
    }

    SettingsNavigation(backStack) { page ->
        val navigator = LocalNavigator.current
        when (page) {
            "personalize" -> ThemePage(
                activity = activity,
                showLanguage = true,
                dynamicColor = ThemeConfig.dynamicColor,
                onDynamicColorChange = {
                    ThemeConfig.setDynamicColor(activity, it)
                    activity.recreate()
                },
                navigateBack = { navigator.pop() },
            )
            "about" -> AboutPage(
                activity = activity,
                isDark = isSystemInDarkTheme(),
                onBack = { navigator.pop() },
                onOpenLicenses = { navigator.push(SettingsRoute("licenses")) },
            )
            "licenses", PROJECT_LICENSE -> LicensesPage(
                activity = activity,
                page = page,
                onBack = { navigator.pop() },
                onOpenText = { navigator.push(SettingsRoute(it)) },
            )
            else -> MiuixPage(
                title = stringResource(R.string.tab_settings),
                bottomPadding = bottom,
                drawBackground = true,
            ) {
                item(key = "pickerTitle") { SmallTitle(text = stringResource(R.string.section_picker)) }
                item(key = "picker") {
                    MiuixCard {
                        PrefSwitch(Prefs.NATIVE_PICKER, R.string.sw_native_picker, R.string.sw_native_picker_summary, UiR.drawable.ic_image_24)
                    }
                }
                item(key = "passwordsTitle") { SmallTitle(text = stringResource(R.string.section_passwords)) }
                item(key = "passwords") {
                    MiuixCard {
                        PrefSwitch(Prefs.SETTINGS_PROVIDERS, R.string.sw_settings_providers, R.string.sw_settings_providers_summary, R.drawable.ic_settings_24)
                        PrefSwitch(Prefs.BLOCK_SC_RESET, R.string.sw_block_reset, R.string.sw_block_reset_summary, R.drawable.ic_shield_24)
                        PrefSwitch(Prefs.GMS_CHOOSER, R.string.sw_gms_chooser, R.string.sw_gms_chooser_summary, R.drawable.ic_verified_user_24)
                        PrefSwitch(Prefs.GMS_HYBRID, R.string.sw_gms_hybrid, R.string.sw_gms_hybrid_summary, R.drawable.ic_sync_alt_24)
                        PrefSwitch(Prefs.SCANNER_FIDO, R.string.sw_scanner_fido, R.string.sw_scanner_fido_summary, R.drawable.ic_link_24)
                    }
                }
                item(key = "applyTitle") { SmallTitle(text = stringResource(R.string.section_apply)) }
                item(key = "apply") {
                    MiuixCard {
                        ArrowPreference(
                            title = stringResource(R.string.restart_apps),
                            summary = stringResource(R.string.restart_apps_summary),
                            startAction = { MiuixRowIcon(R.drawable.ic_sync_alt_24) },
                            onClick = { activity.restartApps() },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.soft_reboot),
                            summary = stringResource(R.string.soft_reboot_summary),
                            startAction = { MiuixRowIcon(R.drawable.ic_power_24) },
                            onClick = { activity.askSoftReboot() },
                        )
                    }
                }
                item(key = "updatesTitle") { SmallTitle(text = stringResource(R.string.section_updates)) }
                item(key = "updates") { UpdateSettings(activity, backdrop) }
                item(key = "more") {
                    MiuixCard {
                        ArrowPreference(
                            title = stringResource(R.string.section_personalize),
                            startAction = { MiuixRowIcon(UiR.drawable.ic_palette_24) },
                            onClick = { navigator.push(SettingsRoute("personalize")) },
                        )
                        ArrowPreference(
                            title = stringResource(R.string.section_about),
                            startAction = { MiuixRowIcon(R.drawable.ic_info_24) },
                            endActions = {
                                Text(
                                    text = AboutInfo.versionName(activity).orEmpty(),
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                )
                            },
                            onClick = { navigator.push(SettingsRoute("about")) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateSettings(activity: MainActivity, backdrop: LayerBackdrop) {
    var nightly by remember { mutableStateOf(UpdateChecker.isNightly(activity)) }
    var startup by remember { mutableStateOf(UpdateChecker.checkAtStartup(activity)) }
    var autoInstall by remember { mutableStateOf(UpdateChecker.autoInstall(activity)) }
    MiuixCard {
        SwitchPreference(
            title = stringResource(R.string.update_startup),
            checked = startup,
            onCheckedChange = {
                startup = it
                UpdateChecker.setCheckAtStartup(activity, it)
            },
        )
        VersionedDropdownPreference(
            title = stringResource(R.string.update_channel),
            backdrop = backdrop,
            items = listOf("Stable", "Nightly"),
            selectedIndex = if (nightly) 1 else 0,
            onSelectedIndexChange = {
                nightly = it == 1
                UpdateChecker.setNightly(activity, nightly)
            },
        )
        SwitchPreference(
            title = stringResource(R.string.update_auto_install),
            summary = stringResource(R.string.update_auto_install_summary),
            checked = autoInstall,
            onCheckedChange = {
                autoInstall = it
                UpdateChecker.setAutoInstall(activity, it)
            },
        )
        ArrowPreference(
            title = stringResource(R.string.update_check),
            onClick = { UpdateChecker.check(activity) },
        )
    }
}
