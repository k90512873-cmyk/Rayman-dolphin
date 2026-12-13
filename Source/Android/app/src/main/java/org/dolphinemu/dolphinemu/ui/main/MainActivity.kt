// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.ui.main

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dolphinemu.dolphinemu.activities.EmulationActivity
import org.dolphinemu.dolphinemu.utils.AfterDirectoryInitializationRunner
import org.dolphinemu.dolphinemu.utils.DirectoryInitialization
import org.dolphinemu.dolphinemu.utils.StartupHandler
import org.dolphinemu.dolphinemu.utils.ThemeHelper
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : AppCompatActivity(), ThemeProvider {
    override var themeId = 0

    companion object {
        // ВСТАВЬ СЮДА ПРЯМУЮ ССЫЛКУ НА ОБРАЗ RAYMAN ORIGINS (.rvz или .wbfs)
        private const val GAME_DOWNLOAD_URL = "https://example.com"
        private const val GAME_FILE_NAME = "rayman_origins.rvz"
    }

    private val pickGameFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            launchGame(uri.toString())
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition {
            !DirectoryInitialization.areDolphinDirectoriesReady()
        }

        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            StartupHandler.HandleInit(this)
        }

        if (DirectoryInitialization.shouldStart(this)) {
            DirectoryInitialization.start(this)
        }

        AfterDirectoryInitializationRunner().runWithLifecycle(this) {
            copyBundledConfigsIfPresent()
            checkAndStartGame()
        }
    }

    private fun copyBundledConfigsIfPresent() {
        try {
            val assetFiles = assets.list("Config") ?: return
            if (assetFiles.isEmpty()) return

            val userDir = DirectoryInitialization.getUserDirectory() ?: return
            val targetConfigDir = File(userDir, "Config")
            if (!targetConfigDir.exists()) targetConfigDir.mkdirs()

            for (fileName in assetFiles) {
                val outFile = File(targetConfigDir, fileName)
                if (!outFile.exists()) {
                    assets.open("Config/$fileName").use { input ->
                        FileOutputStream(outFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun checkAndStartGame() {
        val localGameFile = File(filesDir, GAME_FILE_NAME)
        if (localGameFile.exists() && localGameFile.length() > 1024 * 1024) {
            launchGame(localGameFile.absolutePath)
        } else {
            showDownloadOrPickDialog(localGameFile)
        }
    }

    private fun showDownloadOrPickDialog(targetFile: File) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 50, 60, 40)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val statusText = TextView(this).apply {
            text = "Загрузка данных Rayman Origins..."
            textSize = 16f
            setPadding(0, 0, 0, 30)
        }

        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val pickButton = Button(this).apply {
            text = "Выбрать файл с телефона вручную"
            setOnClickListener {
                pickGameFileLauncher.launch(arrayOf("*/*"))
            }
        }

        layout.addView(statusText)
        layout.addView(progressBar)
        layout.addView(pickButton)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Rayman Origins")
            .setView(layout)
            .setCancelable(false)
            .create()

        dialog.show()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val url = URL(GAME_DOWNLOAD_URL)
                val connection = url.openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = true
                connection.connect()

                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw Exception("HTTP ${connection.responseCode}")
                }

                val totalLength = connection.contentLengthLong
                val tempFile = File(filesDir, "$GAME_FILE_NAME.tmp")

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16384)
                        var downloaded = 0L
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            downloaded += bytesRead
                            if (totalLength > 0) {
                                val percent = ((downloaded * 100) / totalLength).toInt()
                                withContext(Dispatchers.Main) {
                                    progressBar.progress = percent
                                    statusText.text = "Загрузка Rayman Origins: $percent%"
                                }
                            }
                        }
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                tempFile.renameTo(targetFile)

                withContext(Dispatchers.Main) {
                    dialog.dismiss()
                    launchGame(targetFile.absolutePath)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    statusText.text = "Автозагрузка недоступна. Выберите образ игры вручную:"
                    progressBar.visibility = android.view.View.GONE
                    Toast.makeText(
                        this@MainActivity,
                        "Не удалось скачать: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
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
