// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.ui.main

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.dolphinemu.dolphinemu.activities.EmulationActivity
import org.dolphinemu.dolphinemu.features.settings.model.BooleanSetting
import org.dolphinemu.dolphinemu.features.settings.model.IntSetting
import org.dolphinemu.dolphinemu.features.settings.model.Settings
import org.dolphinemu.dolphinemu.utils.AfterDirectoryInitializationRunner
import org.dolphinemu.dolphinemu.utils.DirectoryInitialization
import org.dolphinemu.dolphinemu.utils.StartupHandler
import org.dolphinemu.dolphinemu.utils.ThemeHelper
import java.io.File

class MainActivity : AppCompatActivity(), ThemeProvider {
    override var themeId = 0
    private var dialogShown = false

    companion object {
        private const val PREFS_NAME = "rayman_port_prefs"
        private const val KEY_GAME_URI = "saved_game_uri"
        private const val KEY_SETTINGS_APPLIED = "initial_settings_applied_v3"
    }

    private val pickGameFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        dialogShown = false
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }

            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_GAME_URI, uri.toString())
                .apply()

            launchGame(uri.toString())
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)

        val rootView = View(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        setContentView(rootView)

        if (savedInstanceState == null) {
            StartupHandler.HandleInit(this)
        }

        if (DirectoryInitialization.shouldStart(this)) {
            DirectoryInitialization.start(this)
        }

        AfterDirectoryInitializationRunner().runWithLifecycle(this) {
            applyDefaultPortSettings()
            checkAndStartGame()
        }
    }

    private fun applyDefaultPortSettings() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_SETTINGS_APPLIED, false)) return

        try {
            val settings = Settings()
            settings.loadSettings()

            // Растягиваем игру на весь экран и фиксируем 16:9
            BooleanSetting.MAIN_EXPAND_TO_CUTOUT_AREA.setBoolean(settings, true)
            IntSetting.GFX_ASPECT_RATIO.setInt(settings, 1)

            // Пропуск компиляции шейдеров (убирает фризы) и быстрый расчёт глубины
            IntSetting.GFX_SHADER_COMPILATION_MODE.setInt(settings, 3)
            BooleanSetting.GFX_WAIT_FOR_SHADERS_BEFORE_STARTING.setBoolean(settings, true)
            BooleanSetting.GFX_FAST_DEPTH_CALC.setBoolean(settings, true)

            settings.saveSettings()
            settings.close()

            // Дописываем включение счётчика FPS напрямую в GFX.ini и Dolphin.ini после сохранения
            val userDir = DirectoryInitialization.getUserDirectory()
            if (userDir != null) {
                val gfxFile = File(userDir, "Config/GFX.ini")
                if (gfxFile.exists()) {
                    var text = gfxFile.readText()
                    if (text.contains("[Settings]")) {
                        text = text.replace(
                            "[Settings]",
                            "[Settings]\nShowFPS = True\nShowSpeed = True\nShowSpeedColors = True"
                        )
                    } else {
                        text += "\n[Settings]\nShowFPS = True\nShowSpeed = True\nShowSpeedColors = True\n"
                    }
                    gfxFile.writeText(text)
                }

                val dolphinFile = File(userDir, "Config/Dolphin.ini")
                if (dolphinFile.exists()) {
                    var text = dolphinFile.readText()
                    if (text.contains("[Interface]")) {
                        text = text.replace(
                            "[Interface]",
                            "[Interface]\nShowFPS = True\nShowSpeed = True\nShowSpeedColors = True"
                        )
                    } else {
                        text += "\n[Interface]\nShowFPS = True\nShowSpeed = True\nShowSpeedColors = True\n"
                    }
                    dolphinFile.writeText(text)
                }
            }

            prefs.edit().putBoolean(KEY_SETTINGS_APPLIED, true).apply()
        } catch (_: Exception) {
        }
    }

    private fun checkAndStartGame() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedUriString = prefs.getString(KEY_GAME_URI, null)

        if (!savedUriString.isNullOrEmpty() && isUriAccessible(savedUriString)) {
            launchGame(savedUriString)
        } else if (!dialogShown) {
            showPickGameDialog()
        }
    }

    private fun isUriAccessible(uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun showPickGameDialog() {
        dialogShown = true
        AlertDialog.Builder(this)
            .setTitle("Rayman Origins")
            .setMessage("Первый запуск: выберите файл образа игры (.rvz, .wbfs или .iso) в памяти устройства.")
            .setPositiveButton("Выбрать файл") { _, _ ->
                pickGameFileLauncher.launch(arrayOf("*/*"))
            }
            .setNegativeButton("Выход") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun launchGame(path: String) {
        EmulationActivity.stopIgnoringLaunchRequests()
        EmulationActivity.launch(this, path, false, fromIntent = true)
    }

    override fun setTheme(themeId: Int) {
        super.setTheme(themeId)
        this.themeId = themeId
    }
}
