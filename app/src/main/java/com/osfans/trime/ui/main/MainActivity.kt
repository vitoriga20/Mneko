/*
 * SPDX-FileCopyrightText: 2015 - 2025 Rime community
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.osfans.trime.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.activity.addCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.fragment.NavHostFragment
import com.hjq.permissions.Permission
import com.hjq.permissions.XXPermissions
import com.osfans.trime.BuildConfig
import com.osfans.trime.R
import com.osfans.trime.core.data.UserDataManager
import com.osfans.trime.daemon.launchOnReady
import com.osfans.trime.data.prefs.AppPrefs
import com.osfans.trime.data.soundeffect.SoundEffectManager
import com.osfans.trime.databinding.ActivityMainBinding
import com.osfans.trime.ui.main.mneko.MnekoTab
import com.osfans.trime.ui.setup.SetupActivity
import com.osfans.trime.util.InputMethodUtils
import com.osfans.trime.util.parcelable
import com.osfans.trime.util.startActivity
import com.osfans.trime.worker.BackgroundSyncWork
import timber.log.Timber

class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val uiMode by AppPrefs.defaultInstance().advanced.uiMode

    private lateinit var navController: NavController
    private lateinit var binding: ActivityMainBinding
    private var testInputPanel: TestInputPanel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val uiMode =
            when (uiMode) {
                AppPrefs.Advanced.UiMode.AUTO -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                AppPrefs.Advanced.UiMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppPrefs.Advanced.UiMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        AppCompatDelegate.setDefaultNightMode(uiMode)
        super.onCreate(savedInstanceState)
        // 输入法没启用或没设为默认时不进向导，先去系统页面把这两件事做掉
        if (InputMethodUtils.checkIsTrimeEnabled() &&
            InputMethodUtils.checkIsTrimeSelected() &&
            SetupActivity.shouldShowUp()
        ) {
            startActivity<SetupActivity>()
            finish()
            return
        }
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = systemBars.left
                rightMargin = systemBars.right
                bottomMargin = ime.bottom
            }
            binding.navHostFragment.updatePadding(top = systemBars.top)
            // 底部导航栏的背景一直铺到屏幕下边缘，系统导航栏区域不会露出异色条
            binding.mnekoBottomBar.updatePadding(bottom = systemBars.bottom)
            windowInsets
        }
        ViewCompat.setWindowInsetsAnimationCallback(
            binding.root,
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_STOP) {
                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: List<WindowInsetsAnimationCompat?>,
                ): WindowInsetsCompat {
                    val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
                    binding.root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                        bottomMargin = ime.bottom
                    }
                    return insets
                }
            },
        )
        val darkMode = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        WindowCompat
            .getInsetsController(window, window.decorView)
            .apply {
                isAppearanceLightStatusBars = !darkMode
                isAppearanceLightNavigationBars = !darkMode
            }

        setContentView(binding.root)
        navController = binding.navHostFragment.getFragment<NavHostFragment>().navController
        navController.graph = NavigationRoute.createGraph(navController)
        binding.mnekoBottomBar.setOnTabSelected(::navigateTab)
        navController.addOnDestinationChangedListener { _, dest, _ ->
            updateBottomBar(dest)
        }
        updateBottomBar(navController.currentDestination)

        onBackPressedDispatcher.addCallback {
            if (binding.testInputPanel.isVisible) {
                binding.testInputPanel.dismiss()
            } else {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
            }
        }
        testInputPanel = binding.testInputPanel
        // 冷启动先确认输入法已启用，未启用就直接打开系统的启用页
        promptInputMethod()
        processIntent(intent)
        checkNotificationPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        processIntent(intent)
    }

    /** 测试输入面板是全应用共用的真实输入环境，由测试页触发。 */
    fun showTestInputPanel() {
        testInputPanel?.show(window)
    }

    private fun navigateTab(tab: MnekoTab) {
        when (tab) {
            MnekoTab.HOME -> navController.popBackStack(NavigationRoute.Main, false)
            MnekoTab.INPUT -> navigateTopLevel(NavigationRoute.InputTab)
            MnekoTab.MNEKO -> navigateTopLevel(NavigationRoute.MnekoTab)
            MnekoTab.SETTINGS -> navigateTopLevel(NavigationRoute.SettingsTab)
        }
    }

    private fun navigateTopLevel(route: NavigationRoute) {
        val current = navController.currentDestination
        val alreadyThere =
            when (route) {
                NavigationRoute.InputTab -> current?.hasRoute<NavigationRoute.InputTab>() == true
                NavigationRoute.MnekoTab -> current?.hasRoute<NavigationRoute.MnekoTab>() == true
                NavigationRoute.SettingsTab -> current?.hasRoute<NavigationRoute.SettingsTab>() == true
                else -> false
            }
        if (alreadyThere) return
        navController.popBackStack(NavigationRoute.Main, false)
        navController.navigate(route)
    }

    private fun updateBottomBar(destination: NavDestination?) {
        if (destination == null) return
        val tab =
            when {
                destination.hasRoute<NavigationRoute.Main>() -> MnekoTab.HOME
                destination.hasRoute<NavigationRoute.InputTab>() -> MnekoTab.INPUT
                destination.hasRoute<NavigationRoute.MnekoTab>() -> MnekoTab.MNEKO
                destination.hasRoute<NavigationRoute.SettingsTab>() -> MnekoTab.SETTINGS
                else -> null
            }
        binding.mnekoBottomBar.isVisible = tab != null
        if (tab != null) binding.mnekoBottomBar.setActive(tab)
    }

    private fun processIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_MAIN -> promptInputMethod()
            Intent.ACTION_RUN -> {
                val route = intent.parcelable<NavigationRoute>(EXTRA_SETTINGS_ROUTE) ?: return
                navController.popBackStack(NavigationRoute.Main, false)
                navController.navigate(route)
            }
        }
    }

    /** 未启用先去系统启用页；已启用但没设为默认，提示用户切换默认输入法。每个阶段进程内只引导一次。 */
    private fun promptInputMethod() {
        if (!InputMethodUtils.checkIsTrimeEnabled()) {
            if (promptedStages.add(ImePrompt.DISABLED)) {
                runCatching { InputMethodUtils.showImeEnablerActivity(this) }
                    .onFailure { Timber.w(it, "Failed to open the input method settings") }
            }
            return
        }
        if (!InputMethodUtils.checkIsTrimeSelected() && promptedStages.add(ImePrompt.NOT_SELECTED)) {
            AlertDialog
                .Builder(this)
                .setTitle(R.string.mneko_ime_default_title)
                .setMessage(R.string.mneko_ime_default_message)
                .setPositiveButton(R.string.mneko_ime_change_keyboard) { _, _ -> changeKeyboard() }
                .setNeutralButton(R.string.mneko_ime_open_settings) { _, _ ->
                    runCatching { InputMethodUtils.showImeEnablerActivity(this) }
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    /**
     * 系统只在有输入法连接时才响应“更改键盘”，这里先让隐藏输入框拿到焦点唤起键盘，
     * 再请求输入法选择器，用户就能直接切到喵语。
     */
    private fun changeKeyboard() {
        val anchor = binding.imePickerAnchor
        anchor.requestFocus()
        val imm = getSystemService(InputMethodManager::class.java)
        imm.showSoftInput(anchor, InputMethodManager.SHOW_IMPLICIT)
        anchor.postDelayed(
            {
                runCatching { InputMethodUtils.showImePicker() }
                    .onFailure { Timber.w(it, "Failed to show the input method picker") }
            },
            IME_PICKER_DELAY_MS,
        )
    }

    override fun onPause() {
        super.onPause()
        if (viewModel.restartBackgroundSyncWork.value == true) {
            viewModel.restartBackgroundSyncWork.value = false
            BackgroundSyncWork.forceStart(this)
        }
    }

    override fun onResume() {
        super.onResume()
        // 从系统设置返回时再确认一次：刚启用的输入法可能还没设为默认
        promptInputMethod()
        if (UserDataManager.isStorageAvailable()) {
            SoundEffectManager.init()
        }
    }

    override fun onStop() {
        super.onStop()
        testInputPanel?.dismiss()
    }

    override fun onDestroy() {
        testInputPanel = null
        super.onDestroy()
    }

    private fun checkNotificationPermission() {
        if (XXPermissions.isGranted(this, Permission.POST_NOTIFICATIONS)) {
            return
        } else {
            AlertDialog
                .Builder(this)
                .setIconAttribute(android.R.attr.alertDialogIcon)
                .setTitle(R.string.notification_permission_title)
                .setMessage(R.string.notification_permission_message)
                .setPositiveButton(R.string.grant_permission) { _, _ ->
                    XXPermissions
                        .with(this)
                        .permission(Permission.POST_NOTIFICATIONS)
                        .request(null)
                }.setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    companion object {
        const val EXTRA_SETTINGS_ROUTE = "${BuildConfig.APPLICATION_ID}.EXTRA_SETTINGS_ROUTE"
        private const val IME_PICKER_DELAY_MS = 900L

        /** 每个引导阶段在一次进程内最多提示一次，避免从系统设置返回后被反复弹出。 */
        private val promptedStages = mutableSetOf<ImePrompt>()
    }

    private enum class ImePrompt { DISABLED, NOT_SELECTED }
}
