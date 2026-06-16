package com.example.ui

import android.app.Application
import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.hardware.input.InputManager
import android.bluetooth.BluetoothAdapter
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MatchDatabase
import com.example.data.MatchRepository
import com.example.data.MatchState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import android.util.Base64
import android.media.MediaPlayer
import java.io.File
import java.io.FileOutputStream
import java.util.*

class MatchViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val repository: MatchRepository
    private var tts: TextToSpeech? = null

    // State flows
    private val _isTtsReady = MutableStateFlow(false)
    val isTtsReady: StateFlow<Boolean> = _isTtsReady.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfo>> = _availableVoices.asStateFlow()

    private val _showToast = MutableSharedFlow<String>()
    val showToast: SharedFlow<String> = _showToast.asSharedFlow()

    val matchState: StateFlow<MatchState>

    // Bluetooth Remote & Volume State
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager

    private val _connectedRemoteDeviceName = MutableStateFlow<String?>(null)
    val connectedRemoteDeviceName: StateFlow<String?> = _connectedRemoteDeviceName.asStateFlow()

    val maxSystemVolume: Int = try {
        audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
    } catch (e: Exception) {
        15
    }

    private val _systemVolume = MutableStateFlow(
        try {
            audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        } catch (e: Exception) {
            7
        }
    )
    val systemVolume: StateFlow<Int> = _systemVolume.asStateFlow()

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                _systemVolume.value = try {
                    audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                } catch (e: Exception) {
                    _systemVolume.value
                }
            }
        }
    }

    // Key input timer for "Ring Control" (single press = Team A, double press = Team B)
    private var ringTimerJob: Job? = null
    private var pendingRingClicks = 0
    private var isTenPointAudioPlayed = false

    init {
        val database = MatchDatabase.getDatabase(application)
        repository = MatchRepository(database.matchStateDao())

        // Expose match state, database-backed. Emit a default or create one if none exists in db.
        matchState = repository.getMatchStateFlow()
            .map { it ?: MatchState() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = MatchState()
            )

        // Initialize TextToSpeech
        try {
            tts = TextToSpeech(application, this)
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to initialize TTS", e)
        }

        // Register volume receiver
        try {
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            application.registerReceiver(volumeReceiver, filter)
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to register volume receiver", e)
        }

        // Register input device listener for Bluetooth remotes
        try {
            val inputManager = application.getSystemService(Context.INPUT_SERVICE) as InputManager
            val listener = object : InputManager.InputDeviceListener {
                override fun onInputDeviceAdded(deviceId: Int) {
                    updateConnectedDevices()
                }
                override fun onInputDeviceRemoved(deviceId: Int) {
                    updateConnectedDevices()
                }
                override fun onInputDeviceChanged(deviceId: Int) {
                    updateConnectedDevices()
                }
            }
            inputManager.registerInputDeviceListener(listener, null)
            updateConnectedDevices()
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to register input device listener", e)
        }

        // Initialize default database state if empty
        viewModelScope.launch {
            val currentState = repository.getMatchState()
            if (currentState == null) {
                repository.updateMatchState(MatchState())
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            _isTtsReady.value = true
            updateLanguageAndVoice()
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (utteranceId == "MatchFinishedScoreboardSpeechId") {
                        playWinnerAudio()
                    } else if (utteranceId == "TenPointScoreboardSpeechId") {
                        playTenPointAudio()
                    }
                }
                override fun onError(utteranceId: String?) {}
            })
        } else {
            Log.e("MatchViewModel", "TextToSpeech initialization failed")
            _isTtsReady.value = false
        }
    }

    // Update active language, voice selection list, and rates
    fun updateLanguageAndVoice() {
        val current = matchState.value
        val locale = getLocaleForLanguage(current.language)
        
        tts?.let { textToSpeech ->
            val result = textToSpeech.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                viewModelScope.launch {
                    _showToast.emit("Language not fully supported on this device")
                }
            }
            
            // Set speech rate
            textToSpeech.setSpeechRate(current.voiceRate)

            // Populate voices
            viewModelScope.launch {
                val voicesList = try {
                    textToSpeech.voices?.filter { voice ->
                        voice.locale.language == locale.language
                    }?.map { voice ->
                        VoiceInfo(name = voice.name, localeLabel = voice.locale.displayName)
                    } ?: emptyList()
                } catch (e: Exception) {
                    emptyList()
                }
                _availableVoices.value = voicesList

                // If currently saved voice name is not in the list, set back to default or standard
                val savedVoiceName = current.selectedVoiceName
                if (!savedVoiceName.isNullOrEmpty() && voicesList.isNotEmpty()) {
                    val matchingVoice = textToSpeech.voices?.find { it.name == savedVoiceName }
                    if (matchingVoice != null) {
                        try {
                            textToSpeech.voice = matchingVoice
                        } catch (e: Exception) {
                            Log.e("MatchViewModel", "Failed to set voice", e)
                        }
                    }
                }
            }
        }
    }

    private fun getLocaleForLanguage(lang: String): Locale {
        return when (lang) {
            "ar" -> Locale("ar")
            "ml" -> Locale("ml", "IN")
            else -> Locale.ENGLISH
        }
    }

    // Speak a message
    fun speak(text: String, utteranceId: String = "ScoreboardSpeechId") {
        if (_isTtsReady.value) {
            val params = Bundle()
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        } else {
            if (utteranceId == "MatchFinishedScoreboardSpeechId") {
                playWinnerAudio()
            } else if (utteranceId == "TenPointScoreboardSpeechId") {
                playTenPointAudio()
            }
        }
    }

    // Test text-to-speech voice
    fun testVoice() {
        val current = matchState.value
        val msg = when (current.language) {
            "ar" -> "اختبار الصوت"
            "ml" -> "ശബ്ദ പരിശോധന"
            else -> "Voice test"
        }
        speak(msg)
    }

    // Setters for Settings
    fun setLanguage(lang: String) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(language = lang, selectedVoiceName = null)
            repository.updateMatchState(updated)
            // Wait for database state change to register as VM flows update, then refresh TTS
            delay(50)
            updateLanguageAndVoice()
            val speakMsg = when (lang) {
                "ar" -> "تم تغيير اللغة"
                "ml" -> "ഭാഷ മാറ്റിയിരിക്കുന്നു"
                else -> "Language changed"
            }
            speak(speakMsg)
        }
    }

    fun setMalayalamSlangStyle(style: String) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(malayalamSlangStyle = style)
            repository.updateMatchState(updated)
            
            val speakMsg = when (style) {
                "malabar" -> "മലബാർ ശൈലി സെറ്റ് ചെയ്തു"
                "thrissur" -> "തൃശ്ശൂർ മാസ്സ് സെറ്റ് ചെയ്തു"
                "funny_commentary" -> "തമാശ കമന്ററി സെറ്റ് ചെയ്തു"
                else -> "സ്റ്റാൻഡേർഡ് ഭാഷ സെറ്റ് ചെയ്തു"
            }
            if (current.language == "ml") {
                speak(speakMsg)
            }
        }
    }

    fun setVoiceRate(rate: Float) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(voiceRate = rate)
            repository.updateMatchState(updated)
            tts?.setSpeechRate(rate)
        }
    }

    fun setVoice(voiceName: String) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(selectedVoiceName = voiceName)
            repository.updateMatchState(updated)
            
            tts?.voices?.find { it.name == voiceName }?.let { nativeVoice ->
                try {
                    tts?.voice = nativeVoice
                    speak(if (current.language == "ar") "تم تعيين ميزة الصوت" else "Voice set")
                } catch (e: Exception) {
                    Log.e("MatchViewModel", "Error setting voice name", e)
                }
            }
        }
    }

    fun updateTeamAName(name: String) {
        viewModelScope.launch {
            val current = matchState.value
            repository.updateMatchState(current.copy(teamAName = name))
        }
    }

    fun updateTeamBName(name: String) {
        viewModelScope.launch {
            val current = matchState.value
            repository.updateMatchState(current.copy(teamBName = name))
        }
    }

    // Point additions
    fun addPointToTeamA() {
        if (matchState.value.gameFinished) {
            speakResetReminder()
            return;
        }

        viewModelScope.launch {
            val current = matchState.value
            val isDeuceActive = current.teamAScore >= 20 && current.teamBScore >= 20
            val winningScore = 21
            
            val newScore = current.teamAScore + 1
            var finished = false
            var winner: String? = null
            
            if (newScore >= winningScore) {
                if (newScore - current.teamBScore >= 2 || newScore == 30) {
                    finished = true
                    winner = "A"
                }
            }

            val updated = current.copy(teamAScore = newScore, gameFinished = finished)
            repository.updateMatchState(updated)
            announceScoreChange(scoringTeam = "A", newScore, current.teamBScore, finished, winner)
        }
    }

    fun addPointToTeamB() {
        if (matchState.value.gameFinished) {
            speakResetReminder()
            return;
        }

        viewModelScope.launch {
            val current = matchState.value
            val winningScore = 21
            
            val newScore = current.teamBScore + 1
            var finished = false
            var winner: String? = null
            
            if (newScore >= winningScore) {
                if (newScore - current.teamAScore >= 2 || newScore == 30) {
                    finished = true
                    winner = "B"
                }
            }

            val updated = current.copy(teamBScore = newScore, gameFinished = finished)
            repository.updateMatchState(updated)
            announceScoreChange(scoringTeam = "B", current.teamAScore, newScore, finished, winner)
        }
    }

    fun decreasePointForTeamA() {
        viewModelScope.launch {
            val current = matchState.value
            if (current.teamAScore > 0) {
                val newScore = current.teamAScore - 1
                
                // If score goes below 10, reset tenPointAudioPlayed
                if (newScore < 10) {
                    isTenPointAudioPlayed = false
                }
                
                val updated = current.copy(
                    teamAScore = newScore,
                    gameFinished = false // Reverting finished state if score is decreased
                )
                repository.updateMatchState(updated)
                
                val msg = when (current.language) {
                    "ar" -> "تراجع النتيجة للـ ${current.teamAName}، $newScore"
                    "ml" -> {
                        when (current.malayalamSlangStyle) {
                            "malabar" -> "പോയിന്റ് കുറച്ചൂട്ടോ! ${current.teamAName}: $newScore"
                            "thrissur" -> "ടെൻഷൻ അടിക്കേണ്ട, പോയിന്റ് കുറച്ചിട്ടുണ്ട്! ${current.teamAName}: $newScore"
                            "funny_commentary" -> "ദാ പോയിന്റ് മാറി മറിഞ്ഞു! ${current.teamAName} ഇപ്പോൾ $newScore ലേക്ക് എത്തി"
                            else -> "പോയിന്റ് കുറച്ചു. ${current.teamAName} $newScore"
                        }
                    }
                    else -> "Score decreased. ${current.teamAName} $newScore"
                }
                speak(msg)
            }
        }
    }

    fun decreasePointForTeamB() {
        viewModelScope.launch {
            val current = matchState.value
            if (current.teamBScore > 0) {
                val newScore = current.teamBScore - 1
                
                // If it goes below 10, reset tenPointAudioPlayed
                if (newScore < 10) {
                    isTenPointAudioPlayed = false
                }
                
                val updated = current.copy(
                    teamBScore = newScore,
                    gameFinished = false // Reverting finished state if score is decreased
                )
                repository.updateMatchState(updated)
                
                val msg = when (current.language) {
                    "ar" -> "تراجع النتيجة للـ ${current.teamBName}، $newScore"
                    "ml" -> {
                        when (current.malayalamSlangStyle) {
                            "malabar" -> "പോയിന്റ് കുറച്ചൂട്ടോ! ${current.teamBName}: $newScore"
                            "thrissur" -> "ടെൻഷൻ അടിക്കേണ്ട, പോയിന്റ് കുറച്ചിട്ടുണ്ട്! ${current.teamBName}: $newScore"
                            "funny_commentary" -> "ദാ പോയിന്റ് മാറി മറിഞ്ഞു! ${current.teamBName} ഇപ്പോൾ $newScore ലേക്ക് എത്തി"
                            else -> "പോയിന്റ് കുറച്ചു. ${current.teamBName} $newScore"
                        }
                    }
                    else -> "Score decreased. ${current.teamBName} $newScore"
                }
                speak(msg)
            }
        }
    }

    private fun speakResetReminder() {
        val current = matchState.value
        val msg = when (current.language) {
            "ar" -> "انتهت المباراة، يرجى إعادة الضبط للمتابعة"
            "ml" -> {
                when (current.malayalamSlangStyle) {
                    "malabar" -> "കളിയൊക്കെ കഴിഞ്ഞു മക്കളേ! ഇനി കളിക്കാൻ വേഗം റീസെറ്റ് അടിച്ചോളൂ!"
                    "thrissur" -> "ദേ പണി കഴിഞ്ഞു കേട്ടോ! വേഗം റീസെറ്റ് ചെയ്യ് അടുത്ത കളി തുടങ്ങാം!"
                    "funny_commentary" -> "കളി തീർന്നു സുഹൃത്തുക്കളെ! കളിക്കളം വീണ്ടും ഒരുക്കാൻ റീസെറ്റ് അടിച്ചേക്കൂ!"
                    else -> "മത്സരം പൂർത്തിയായി, തുടരുന്നതിനായി റീസെറ്റ് ചെയ്യുക"
                }
            }
            else -> "Match finished, reset to continue"
        }
        speak(msg)
    }

    // Handle score change speech announcements
    private fun announceScoreChange(scoringTeam: String, scoreA: Int, scoreB: Int, isWin: Boolean, winner: String?) {
        val current = matchState.value
        val lang = current.language
        val style = current.malayalamSlangStyle
        
        val msg = if (isWin && winner != null) {
            val winnerName = if (winner == "A") current.teamAName else current.teamBName
            val scoreString = if (winner == "A") "$scoreA $scoreB" else "$scoreB $scoreA"
            when (lang) {
                "ar" -> "فاز $winnerName. $scoreString"
                "ml" -> {
                    when (style) {
                        "malabar" -> "അങ്ങനെ കളി നമ്മുടെ $winnerName പിടിച്ചൂട്ടോ! സ്കോർ: $scoreString"
                        "thrissur" -> "തകർത്തു മോനേ! $winnerName അങ്ങ് തൂക്കി! സ്കോർ: $scoreString"
                        "funny_commentary" -> "തീപ്പൊരി കളി! കപ്പ് നമ്മുടെ $winnerName അങ്ങ് കൊണ്ടുപോയേ! സ്കോർ: $scoreString"
                        else -> "$winnerName ജയിച്ചു. $scoreString"
                    }
                }
                else -> "$winnerName wins. $scoreString"
            }
        } else {
            // Check for game point situation (scoring team is 1 point away from winning)
            val isGamePoint = isGamePointSituation(scoreA, scoreB, scoringTeam)
            
            if (isGamePoint) {
                val orderedScores = if (scoringTeam == "A") "$scoreA $scoreB" else "$scoreB $scoreA"
                when (lang) {
                    "ar" -> "نقطة فوز. $orderedScores"
                    "ml" -> {
                        when (style) {
                            "malabar" -> "കട്ട കളി! ദേ ഗെയിം പോയിന്റ്! സ്കോർ: $orderedScores"
                            "thrissur" -> "അതാ കിടക്കുന്നു ഗെയിം പോയിന്റ്! സ്കോർ: $orderedScores"
                            "funny_commentary" -> "ശ്വാസമടക്കിപ്പിടിക്ക്! ദാ ഗെയിം പോയിന്റിലേക്ക്! സ്കോർ: $orderedScores"
                            else -> "ഗെയിം പോയിന്റ്. $orderedScores"
                        }
                    }
                    else -> "Game point. $orderedScores"
                }
            } else {
                // Normal scoring announcement (scorer's score spoken first)
                if (scoringTeam == "A") "$scoreA $scoreB" else "$scoreB $scoreA"
            }
        }
        val utteranceId = when {
            isWin -> "MatchFinishedScoreboardSpeechId"
            (scoreA == 10 || scoreB == 10) && !isTenPointAudioPlayed -> {
                isTenPointAudioPlayed = true
                "TenPointScoreboardSpeechId"
            }
            else -> "ScoreboardSpeechId"
        }
        speak(msg, utteranceId)
    }

    private fun isGamePointSituation(scoreA: Int, scoreB: Int, scoringTeam: String): Boolean {
        // Game point when current score is at least 20 AND has a 1-point lead, or standard 20 points
        return if (scoringTeam == "A") {
            scoreA >= 20 && scoreA > scoreB
        } else {
            scoreB >= 20 && scoreB > scoreA
        }
    }

    fun resetMatch() {
        isTenPointAudioPlayed = false
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(
                teamAScore = 0,
                teamBScore = 0,
                gameFinished = false
            )
            repository.updateMatchState(updated)
            
            val msg = when (current.language) {
                "ar" -> "إعادة ضبط المباراة، صفر صفر"
                "ml" -> "മാച്ച് റീസെറ്റ് ചെയ്തു, പൂജ്യം പൂജ്യം"
                else -> "Match reset, zero zero"
            }
            speak(msg)
        }
    }

    private fun playWinnerAudio() {
        try {
            val context = getApplication<Application>()
            val customFile = File(context.filesDir, "custom_winner_audio.mp3")
            if (customFile.exists() && customFile.length() > 0) {
                val mediaPlayer = MediaPlayer()
                mediaPlayer.setDataSource(customFile.absolutePath)
                mediaPlayer.prepare()
                mediaPlayer.start()
                mediaPlayer.setOnCompletionListener {
                    it.release()
                }
            }
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to play winner audio", e)
        }
    }

    private fun playTenPointAudio() {
        try {
            val context = getApplication<Application>()
            val customFile = File(context.filesDir, "custom_ten_point_audio.mp3")
            if (customFile.exists() && customFile.length() > 0) {
                val mediaPlayer = MediaPlayer()
                mediaPlayer.setDataSource(customFile.absolutePath)
                mediaPlayer.prepare()
                mediaPlayer.start()
                mediaPlayer.setOnCompletionListener {
                    it.release()
                }
            }
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to play 10-point Custom Audio", e)
        }
    }

    fun saveCustomAudio(uri: android.net.Uri, fileName: String) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val contentResolver = context.contentResolver
                val inputStream = contentResolver.openInputStream(uri)
                if (inputStream != null) {
                    val targetFile = File(context.filesDir, fileName)
                    FileOutputStream(targetFile).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    inputStream.close()
                    
                    val current = matchState.value
                    val updated = if (fileName == "custom_ten_point_audio.mp3") {
                        current.copy(hasCustomTenPointAudio = true)
                    } else {
                        current.copy(hasCustomWinnerAudio = true)
                    }
                    repository.updateMatchState(updated)
                    _showToast.emit("Audio updated successfully!")
                } else {
                    _showToast.emit("Failed to open audio file")
                }
            } catch (e: Exception) {
                Log.e("MatchViewModel", "Failed to save custom audio", e)
                _showToast.emit("Error saving audio file")
            }
        }
    }

    fun deleteCustomAudio(fileName: String) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val targetFile = File(context.filesDir, fileName)
                if (targetFile.exists()) {
                    targetFile.delete()
                }
                val current = matchState.value
                val updated = if (fileName == "custom_ten_point_audio.mp3") {
                    current.copy(hasCustomTenPointAudio = false)
                } else {
                    current.copy(hasCustomWinnerAudio = false)
                }
                repository.updateMatchState(updated)
                _showToast.emit("Audio cleared!")
            } catch (e: Exception) {
                Log.e("MatchViewModel", "Failed to delete custom audio", e)
                _showToast.emit("Error deleting audio file")
            }
        }
    }

    private var previewMediaPlayer: MediaPlayer? = null
    
    fun playAudioPreview(fileName: String) {
        try {
            previewMediaPlayer?.stop()
            previewMediaPlayer?.release()
            previewMediaPlayer = null
            
            val context = getApplication<Application>()
            val targetFile = File(context.filesDir, fileName)
            
            if (targetFile.exists() && targetFile.length() > 0) {
                previewMediaPlayer = MediaPlayer().apply {
                    setDataSource(targetFile.absolutePath)
                    prepare()
                    start()
                    setOnCompletionListener {
                        it.release()
                        if (previewMediaPlayer == it) {
                            previewMediaPlayer = null
                        }
                    }
                }
            } else {
                viewModelScope.launch {
                    _showToast.emit("No custom audio uploaded")
                }
            }
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to play custom preview", e)
            viewModelScope.launch {
                _showToast.emit("Playback error")
            }
        }
    }

    // Ring Control Input: 1 tap = left (A), 2 taps = right (B)
    fun onRingPress() {
        if (matchState.value.gameFinished) {
            speakResetReminder()
            return
        }

        pendingRingClicks++
        ringTimerJob?.cancel()
        
        ringTimerJob = viewModelScope.launch {
            delay(250) // wait for double click
            if (pendingRingClicks >= 2) {
                addPointToTeamB()
            } else if (pendingRingClicks == 1) {
                addPointToTeamA()
            }
            pendingRingClicks = 0
        }
    }

    fun reloadAvailableVoices() {
        updateLanguageAndVoice()
        speak(if (matchState.value.language == "ar") "تم تحديث الأصوات" else "Voices reloaded")
    }

    fun updateConnectedDevices() {
        var externalRemoteName: String? = null
        try {
            val deviceIds = android.view.InputDevice.getDeviceIds()
            for (id in deviceIds) {
                val device = android.view.InputDevice.getDevice(id) ?: continue
                if (!device.isVirtual) {
                    val sources = device.sources
                    val isKeyboard = (sources and android.view.InputDevice.SOURCE_KEYBOARD) == android.view.InputDevice.SOURCE_KEYBOARD
                    val isGamepad = (sources and android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD
                    val isJoystick = (sources and android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK
                    
                    if (isKeyboard || isGamepad || isJoystick) {
                        val name = device.name
                        if (name != null && !name.contains("Virtual", ignoreCase = true) && 
                            !name.contains("uinput", ignoreCase = true) &&
                            !name.contains("touchscreen", ignoreCase = true)) {
                            externalRemoteName = name
                            break
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Error scanning input devices", e)
        }
        _connectedRemoteDeviceName.value = externalRemoteName
    }

    fun updateSystemVolume(volume: Int) {
        val clamped = volume.coerceIn(0, maxSystemVolume)
        try {
            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, clamped, android.media.AudioManager.FLAG_SHOW_UI)
            _systemVolume.value = clamped
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Error setting system volume", e)
        }
    }

    fun isBluetoothEnabledStatus(): Boolean {
        return try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            adapter?.isEnabled == true
        } catch (e: Exception) {
            false
        }
    }

    fun setRemoteControlMode(mode: String) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(remoteControlMode = mode)
            repository.updateMatchState(updated)
            
            val msg = if (mode == "single_button") {
                if (current.language == "ar") "وضع نقرة واحدة مفعل" else "Single button mode set"
            } else {
                if (current.language == "ar") "وضع زران مفعل" else "Two-button mode set"
            }
            speak(msg)
        }
    }

    fun setUseVolumeKeysForScoring(use: Boolean) {
        viewModelScope.launch {
            val current = matchState.value
            val updated = current.copy(useVolumeKeysForScoring = use)
            repository.updateMatchState(updated)
            
            val msg = if (use) {
                if (current.language == "ar") "أزرار الصوت للنتيجة مفعّلة" else "Volume keys scoring enabled"
            } else {
                if (current.language == "ar") "أزرار الصوت للنتيجة مغلقة" else "Volume keys scoring disabled"
            }
            speak(msg)
        }
    }

    fun handlePhysicalKey(keyCode: Int): Boolean {
        val state = matchState.value
        
        val isVolumeKey = keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || 
                          keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
                          
        if (isVolumeKey && !state.useVolumeKeysForScoring) {
            return false // Let operating system handle system volume
        }

        if (state.remoteControlMode == "single_button") {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_VOLUME_UP,
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
                android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                android.view.KeyEvent.KEYCODE_SPACE,
                android.view.KeyEvent.KEYCODE_CAMERA,
                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                android.view.KeyEvent.KEYCODE_PAGE_UP,
                android.view.KeyEvent.KEYCODE_PAGE_DOWN,
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
                android.view.KeyEvent.KEYCODE_MEDIA_PAUSE,
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    onRingPress()
                    return true
                }
                android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                    addPointToTeamA()
                    return true
                }
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                    addPointToTeamB()
                    return true
                }
            }
        } else {
            // "two_buttons" mode
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_VOLUME_UP,
                android.view.KeyEvent.KEYCODE_PAGE_UP,
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT,
                android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                android.view.KeyEvent.KEYCODE_SPACE,
                android.view.KeyEvent.KEYCODE_CAMERA,
                android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                    addPointToTeamA()
                    return true
                }
                android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
                android.view.KeyEvent.KEYCODE_PAGE_DOWN,
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                    addPointToTeamB()
                    return true
                }
            }
        }
        return false
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(volumeReceiver)
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to unregister volume receiver", e)
        }
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            Log.e("MatchViewModel", "Failed to shutdown TTS", e)
        }
    }
}

data class VoiceInfo(
    val name: String,
    val localeLabel: String
)
