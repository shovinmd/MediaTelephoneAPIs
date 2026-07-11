package com.example.media_telephoneapis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telephony.PhoneStateListener
import android.telephony.SmsManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        private const val PERMISSION_REQUEST_CODE = 200
    }

    // UI elements
    private lateinit var tvMediaStatus: TextView
    private lateinit var sbMediaProgress: SeekBar
    private lateinit var btnPlay: Button
    private lateinit var btnPause: Button
    private lateinit var btnStop: Button

    private lateinit var tvNetworkOperator: TextView
    private lateinit var tvPhoneType: TextView
    private lateinit var tvCallState: TextView
    private lateinit var etPhoneNumber: EditText
    private lateinit var btnDial: Button
    private lateinit var etSmsNumber: EditText
    private lateinit var etSmsMessage: EditText
    private lateinit var btnSendSms: Button

    private lateinit var tvLog: TextView
    private lateinit var svLog: ScrollView

    // Media & System Variables
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var audioUri: Uri
    private val mainHandler = Handler(Looper.getMainLooper())

    // SeekBar updater
    private val updateSeekBarRunnable = object : Runnable {
        override fun run() {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    val progress = (player.currentPosition.toFloat() / player.duration * 100).toInt()
                    sbMediaProgress.progress = progress
                }
            }
            mainHandler.postDelayed(this, 200)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize UI Elements
        tvMediaStatus = findViewById(R.id.tv_media_status)
        sbMediaProgress = findViewById(R.id.sb_media_progress)
        btnPlay = findViewById(R.id.btn_play)
        btnPause = findViewById(R.id.btn_pause)
        btnStop = findViewById(R.id.btn_stop)

        tvNetworkOperator = findViewById(R.id.tv_network_operator)
        tvPhoneType = findViewById(R.id.tv_phone_type)
        tvCallState = findViewById(R.id.tv_call_state)
        etPhoneNumber = findViewById(R.id.et_phone_number)
        btnDial = findViewById(R.id.btn_dial)
        etSmsNumber = findViewById(R.id.et_sms_number)
        etSmsMessage = findViewById(R.id.et_sms_message)
        btnSendSms = findViewById(R.id.btn_send_sms)

        tvLog = findViewById(R.id.tv_log)
        svLog = findViewById(R.id.sv_log)

        // Set default sound URI
        audioUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        // Setup MediaPlayer
        initMediaPlayer()

        // Setup Media Player Actions
        btnPlay.setOnClickListener {
            playAudio()
        }

        btnPause.setOnClickListener {
            pauseAudio()
        }

        btnStop.setOnClickListener {
            stopAudio()
        }

        sbMediaProgress.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    mediaPlayer?.let { player ->
                        val seekToPos = (progress.toFloat() / 100 * player.duration).toInt()
                        player.seekTo(seekToPos)
                        appendLog("[Media] User seeked playback position to $progress%")
                    }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        // Setup Telephony Actions
        btnDial.setOnClickListener {
            dialPhoneNumber()
        }

        btnSendSms.setOnClickListener {
            sendSmsMessage()
        }

        appendLog("Application initialized. Checking permissions...")
        checkAndRequestPermissions()
    }

    private fun initMediaPlayer() {
        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer.create(this, audioUri).apply {
                isLooping = true
            }
            sbMediaProgress.progress = 0
        } catch (e: Exception) {
            appendLog("[Media] Error initializing media player: ${e.message}")
        }
    }

    private fun playAudio() {
        try {
            if (mediaPlayer == null) {
                initMediaPlayer()
            }
            mediaPlayer?.start()
            tvMediaStatus.text = "Status: Playing"
            appendLog("[Media] Playback started (Looping enabled).")
            mainHandler.post(updateSeekBarRunnable)
        } catch (e: Exception) {
            appendLog("[Media] Playback error: ${e.message}")
        }
    }

    private fun pauseAudio() {
        if (mediaPlayer?.isPlaying == true) {
            mediaPlayer?.pause()
            tvMediaStatus.text = "Status: Paused"
            appendLog("[Media] Playback paused.")
            mainHandler.removeCallbacks(updateSeekBarRunnable)
        }
    }

    private fun stopAudio() {
        if (mediaPlayer != null) {
            tvMediaStatus.text = "Status: Stopped"
            appendLog("[Media] Playback stopped.")
            mainHandler.removeCallbacks(updateSeekBarRunnable)
            initMediaPlayer()
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CALL_PHONE
        )
        val listPermissionsNeeded = ArrayList<String>()
        for (permission in permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                listPermissionsNeeded.add(permission)
            }
        }
        if (listPermissionsNeeded.isNotEmpty()) {
            appendLog("[System] Requesting runtime permissions: $listPermissionsNeeded")
            ActivityCompat.requestPermissions(this, listPermissionsNeeded.toTypedArray(), PERMISSION_REQUEST_CODE)
        } else {
            appendLog("[System] All required permissions already granted.")
            initializeTelephonyInfo()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            var allGranted = true
            for (i in grantResults.indices) {
                val state = if (grantResults[i] == PackageManager.PERMISSION_GRANTED) "GRANTED" else "DENIED"
                appendLog("[System] Permission ${permissions[i]} was $state")
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false
                }
            }
            if (allGranted) {
                appendLog("[System] All permissions successfully configured.")
            } else {
                appendLog("[System] Warning: Some permissions were denied. Fallback modes active.")
            }
            initializeTelephonyInfo()
        }
    }

    private fun initializeTelephonyInfo() {
        try {
            val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            
            // Query operator details
            val operatorName = telephonyManager.networkOperatorName
            tvNetworkOperator.text = if (operatorName.isNullOrEmpty()) "Emulator Carrier" else operatorName
            appendLog("[Telephone] Network Operator: ${tvNetworkOperator.text}")

            // Query phone type
            val typeStr = when (telephonyManager.phoneType) {
                TelephonyManager.PHONE_TYPE_GSM -> "GSM"
                TelephonyManager.PHONE_TYPE_CDMA -> "CDMA"
                TelephonyManager.PHONE_TYPE_SIP -> "SIP"
                else -> "None / Unknown"
            }
            tvPhoneType.text = typeStr
            appendLog("[Telephone] Phone Type: $typeStr")

            // Listen to call state transitions
            registerCallStateListener()
        } catch (e: Exception) {
            appendLog("[Telephone] Error reading telephony info: ${e.message}")
        }
    }

    private fun registerCallStateListener() {
        val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
                val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) {
                        updateCallStateText(state)
                    }
                }
                telephonyManager.registerTelephonyCallback(mainExecutor, callback)
                appendLog("[Telephone] Call State Listener registered (TelephonyCallback API).")
            } else {
                appendLog("[Telephone] Unable to listen to call state (READ_PHONE_STATE denied).")
            }
        } else {
            val listener = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    updateCallStateText(state)
                }
            }
            telephonyManager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
            appendLog("[Telephone] Call State Listener registered (PhoneStateListener API).")
        }
    }

    private fun updateCallStateText(state: Int) {
        val stateStr = when (state) {
            TelephonyManager.CALL_STATE_RINGING -> "Ringing"
            TelephonyManager.CALL_STATE_OFFHOOK -> "Offhook / Active Call"
            else -> "Idle"
        }
        tvCallState.text = stateStr
        appendLog("[Telephone] Call State changed to: $stateStr")
    }

    private fun dialPhoneNumber() {
        val phone = etPhoneNumber.text.toString().trim()
        if (phone.isNotEmpty()) {
            appendLog("[Telephone] Dispatching dialer intent for number: $phone")
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
            startActivity(intent)
        } else {
            appendLog("[Telephone] Error: Phone number field is empty.")
        }
    }

    private fun sendSmsMessage() {
        val number = etSmsNumber.text.toString().trim()
        val message = etSmsMessage.text.toString().trim()

        if (number.isNotEmpty() && message.isNotEmpty()) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                try {
                    val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        getSystemService(SmsManager::class.java)
                    } else {
                        SmsManager.getDefault()
                    }
                    smsManager.sendTextMessage(number, null, message, null, null)
                    appendLog("[Telephone] Direct SMS successfully dispatched to $number: \"$message\"")
                } catch (e: Exception) {
                    appendLog("[Telephone] Direct SMS failed: ${e.message}. Trying intent fallback...")
                    sendSmsViaIntent(number, message)
                }
            } else {
                appendLog("[Telephone] Direct SMS permission denied. Redirecting to system SMS app...")
                sendSmsViaIntent(number, message)
            }
        } else {
            appendLog("[Telephone] Error: Both recipient number and message text are required.")
        }
    }

    private fun sendSmsViaIntent(number: String, message: String) {
        try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).apply {
                putExtra("sms_body", message)
            }
            startActivity(intent)
            appendLog("[Telephone] System SMS Composer launched for number: $number")
        } catch (e: Exception) {
            appendLog("[Telephone] SMS Intent Dispatch failed: ${e.message}")
        }
    }

    private fun appendLog(message: String) {
        val timeStamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        tvLog.append("[$timeStamp] $message\n")
        svLog.post {
            svLog.fullScroll(ScrollView.FOCUS_DOWN)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaPlayer?.release()
        mediaPlayer = null
        mainHandler.removeCallbacks(updateSeekBarRunnable)
    }
}