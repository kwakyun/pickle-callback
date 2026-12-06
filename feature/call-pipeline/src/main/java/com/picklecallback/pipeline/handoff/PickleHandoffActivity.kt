package com.picklecallback.pipeline.handoff

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.picklecallback.domain.repository.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Non-exported translucent foreground Activity that copies the ephemeral Pickle callback prompt
 * to the system clipboard while holding window focus (complying with Android 10+ background
 * clipboard restrictions and Android 12+ BAL restrictions), launches the user-selected Pickle
 * app, displays a confirmation Toast, and immediately finishes.
 *
 * Privacy invariant: the prompt text is NEVER stored in Room/DataStore or written to Logcat.
 */
@AndroidEntryPoint
class PickleHandoffActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var pendingPrompt: String? = null
    private var hasExecutedHandoff: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prompt = intent?.getStringExtra(EXTRA_PROMPT)
        if (prompt.isNullOrBlank()) {
            finish()
            return
        }
        pendingPrompt = prompt
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val prompt = intent.getStringExtra(EXTRA_PROMPT)
        if (!prompt.isNullOrBlank()) {
            pendingPrompt = prompt
            hasExecutedHandoff = false
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || hasExecutedHandoff) {
            return
        }
        val prompt = pendingPrompt
        if (prompt.isNullOrBlank()) {
            finish()
            return
        }

        hasExecutedHandoff = true
        executeHandoff(prompt)
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    private fun executeHandoff(prompt: String) {
        val copied = copyToClipboard(prompt)

        activityScope.launch {
            try {
                val packageName = withContext(Dispatchers.IO) {
                    settingsRepository.getSettings().picklePackageName.trim()
                }
                val launchIntent = if (packageName.isNotEmpty()) {
                    packageManager.getLaunchIntentForPackage(packageName)
                } else {
                    null
                }

                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        startActivity(launchIntent)
                        val toastMessage = if (copied) {
                            TOAST_COPIED_AND_LAUNCHED
                        } else {
                            TOAST_LAUNCHED_ONLY
                        }
                        Toast.makeText(applicationContext, toastMessage, Toast.LENGTH_LONG).show()
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(
                            applicationContext,
                            TOAST_COPIED_CONNECT_APP,
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                } else {
                    Toast.makeText(
                        applicationContext,
                        TOAST_COPIED_CONNECT_APP,
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Handoff launch failed: ${e.javaClass.simpleName}")
                Toast.makeText(
                    applicationContext,
                    TOAST_COPIED_CONNECT_APP,
                    Toast.LENGTH_LONG,
                ).show()
            } finally {
                finish()
            }
        }
    }

    private fun copyToClipboard(prompt: String): Boolean {
        return try {
            val clipboardManager = getSystemService(ClipboardManager::class.java) ?: return false
            val clip = ClipData.newPlainText(CLIP_LABEL, prompt)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
            clipboardManager.setPrimaryClip(clip)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Clipboard copy failed: ${e.javaClass.simpleName}")
            false
        }
    }

    companion object {
        private const val TAG = "PickleHandoffActivity"
        private const val CLIP_LABEL = "pickle_callback_prompt"

        const val EXTRA_PROMPT: String = "com.picklecallback.pipeline.extra.PROMPT"
        const val EXTRA_IS_TEST: String = "com.picklecallback.pipeline.extra.IS_TEST"

        private const val TOAST_COPIED_AND_LAUNCHED =
            "피클 프롬프트를 복사했습니다. 피클 앱에 붙여넣어 실행하세요."
        private const val TOAST_LAUNCHED_ONLY =
            "피클 앱을 실행합니다."
        private const val TOAST_COPIED_CONNECT_APP =
            "프롬프트를 복사했습니다. 설정에서 피클 앱을 연결해 주세요."
    }
}
