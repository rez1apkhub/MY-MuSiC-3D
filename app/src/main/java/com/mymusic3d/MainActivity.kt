package com.mymusic3d

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.mymusic3d.audio.AudioFx
import com.mymusic3d.data.Song
import com.mymusic3d.playback.PlayerViewModel
import com.mymusic3d.ui.Actions
import com.mymusic3d.ui.App

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    private var granted by mutableStateOf(false)

    private val launcher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    private val lrcPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            vm.attachLrc(uri)
        }
    }
    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == RESULT_OK) vm.scan()
    }
    private val backupSaver = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri) { ok -> toast(if (ok) "Backup saved" else "Backup failed") }
    }
    private val backupLoader = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(uri) { ok -> toast(if (ok) "Backup restored" else "Restore failed") }
    }

    private val holoAutoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setHoloFromPhoto(uri, true)
    }
    private val holoRawPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setHoloFromPhoto(uri, false)
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun requestDelete(s: Song) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val pi = MediaStore.createDeleteRequest(contentResolver, listOf(s.uri))
                deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } catch (_: Exception) {
                toast("Could not delete this file")
            }
        } else {
            toast("Deleting needs Android 11 or newer")
        }
    }

    private fun audioPerm() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun refresh() {
        val was = granted
        granted = has(audioPerm())
        if (granted && !was) vm.scan()
        AudioFx.release()
        AudioFx.attach(vm.player.audioSessionId)
    }

    private fun requestPerms() {
        val list = mutableListOf(audioPerm(), Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        launcher.launch(list.toTypedArray())
    }

    override fun onStop() {
        vm.saveState()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        granted = has(audioPerm())
        if (granted) vm.scan()
        val missing = mutableListOf<String>()
        if (!has(audioPerm())) missing.add(audioPerm())
        if (!has(Manifest.permission.RECORD_AUDIO)) missing.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) missing.add(Manifest.permission.POST_NOTIFICATIONS)
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())

        val actions = Actions(
            pickLrc = { lrcPicker.launch(arrayOf("*/*")) },
            delete = { requestDelete(it) },
            backup = { backupSaver.launch("mymusic3d_backup.json") },
            restore = { backupLoader.launch(arrayOf("*/*")) },
            pickHoloAuto = { holoAutoPicker.launch(arrayOf("image/*")) },
            pickHoloRaw = { holoRawPicker.launch(arrayOf("image/*")) }
        )
        setContent { App(vm, granted, { requestPerms() }, actions) }
    }
}
