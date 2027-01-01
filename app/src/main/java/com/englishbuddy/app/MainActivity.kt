package com.englishbuddy.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.ui.BuddyMainScreen
import com.englishbuddy.app.ui.BuddyViewModel
import com.englishbuddy.app.security.RuntimeIntegrityChecker
import com.englishbuddy.app.ui.SettingsBottomSheet
import java.io.ByteArrayOutputStream

private val BuddyColorScheme = lightColorScheme(
    primary = Color(0xFF1E6B52),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFF395B64),
    secondaryContainer = Color(0xFFE0F2F1)
)

class MainActivity : ComponentActivity() {

    private fun encodeBitmapToBase64(bitmap: Bitmap): String {
        val maxDim = 1024
        val scale = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).toFloat()
        } else 1.0f

        val resized = if (scale < 1.0f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt(),
                true
            )
        } else bitmap

        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 80, output)
        return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots, screen recording, and recents previews of profile/chats
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val integrity = RuntimeIntegrityChecker.evaluate(this)
        if (integrity.hasRiskFlag) {
            Toast.makeText(
                this,
                "Security notice: Rooted or debugged environment detected. Avoid storing sensitive secrets.",
                Toast.LENGTH_LONG
            ).show()
        }

        setContent {
            MaterialTheme(colorScheme = BuddyColorScheme) {
                val vm: BuddyViewModel = viewModel()
                val lifecycleOwner = LocalLifecycleOwner.current

                val uiState by vm.uiState.collectAsState()
                val preferences by vm.preferences.collectAsState()
                val chatHistory by vm.chatHistory.collectAsState()
                val savedFacts by vm.savedFacts.collectAsState()
                val grammarMistakes by vm.grammarMistakes.collectAsState()
                val partialTranscript by vm.partialTranscript.collectAsState()
                val audioLevelRms by vm.audioLevelRms.collectAsState()
                val isOverlayListening by vm.isOverlayListening.collectAsState()
                val voiceAvailability by vm.voiceAvailability.collectAsState()

                var showSettingsSheet by remember { mutableStateOf(false) }

                LaunchedEffect(uiState.handsFreeSessionActive) {
                    if (uiState.handsFreeSessionActive) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> vm.stopAllVoiceActivity()
                            Lifecycle.Event.ON_RESUME -> vm.rescanInstalledVoices()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { grants ->
                    val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true
                    if (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                        vm.refreshLocationContext()
                    }
                    if (micGranted) {
                        vm.toggleHandsFreeConversation(hasMicPermission = true)
                    } else {
                        Toast.makeText(this, "Microphone permission is needed.", Toast.LENGTH_LONG).show()
                    }
                }

                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    if (bitmap != null) {
                        vm.analyzeStudyImage(encodeBitmapToBase64(bitmap))
                    }
                }

                val galleryLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.GetContent()
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.openInputStream(uri)?.use { stream ->
                                val bmp = BitmapFactory.decodeStream(stream)
                                if (bmp != null) {
                                    vm.analyzeStudyImage(encodeBitmapToBase64(bmp))
                                }
                            }
                        }.onFailure {
                            Toast.makeText(this, "Could not load image.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }

                BuddyMainScreen(
                    uiState = uiState,
                    preferences = preferences,
                    chatMessages = chatHistory,
                    partialTranscript = partialTranscript,
                    audioLevelRms = audioLevelRms,
                    isOverlayListening = isOverlayListening,
                    onMicToggle = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            this,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            vm.toggleHandsFreeConversation(hasMicPermission = true)
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.RECORD_AUDIO,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    onSendListeningNow = vm::finishListeningNow,
                    onCancelListening = vm::stopAllVoiceActivity,
                    onQuickSwitchGender = {
                        val next = if (preferences.buddyGender == BuddyGender.FEMALE)
                            BuddyGender.MALE else BuddyGender.FEMALE
                        vm.setBuddyGender(next)
                    },
                    onToggleCorrectionMode = vm::setEnglishCorrectionMode,
                    onSelectTopic = vm::startPracticeTopic,
                    onTakeStudyPhoto = { cameraLauncher.launch(null) },
                    onPickStudyGallery = { galleryLauncher.launch("image/*") },
                    onSuggestedReplySelected = vm::sendSuggestedOrTypedReply,
                    onOpenSettings = { showSettingsSheet = true },
                    onDismissBanner = vm::dismissBanner
                )

                if (showSettingsSheet) {
                    SettingsBottomSheet(
                        preferences = preferences,
                        voiceStatus = voiceAvailability,
                        savedFacts = savedFacts,
                        grammarMistakes = grammarMistakes,
                        onSaveApiKey = vm::setApiKey,
                        onSaveUserProfile = vm::setUserProfile,
                        onSaveManualCity = vm::setManualCity,
                        onToggleAutoLocation = vm::setUseAutoLocation,
                        onSaveCustomGreeting = vm::setCustomMicGreeting,
                        onSetRetentionDays = vm::setHistoryRetentionDays,
                        onSelectGender = vm::setBuddyGender,
                        onSaveBuddyName = vm::setCustomBuddyName,
                        onSelectProfileMode = vm::setProfileMode,
                        onSpeechSpeedChange = vm::setSpeechSpeed,
                        onHandsFreeToggle = vm::setHandsFreeAutoListen,
                        onPreviewVoice = vm::previewCurrentVoice,
                        onInstallTtsPacks = {
                            runCatching {
                                startActivity(vm.getInstallTtsVoicesIntent())
                            }.onFailure {
                                Toast.makeText(
                                    this,
                                    "Open Android Settings -> Accessibility -> Text-to-speech output to download voice packs.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        onRescanVoices = vm::rescanInstalledVoices,
                        onDeleteFact = vm::deleteMemoryFact,
                        onClearChat = vm::clearChatHistory,
                        onResetAllMemory = vm::resetAllRoommateMemory,
                        onDismiss = { showSettingsSheet = false }
                    )
                }
            }
        }
    }
}
