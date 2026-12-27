package com.ultron.phone

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var chatOutput: TextView
    private lateinit var commandHandler: AyraCommandHandler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        // Simple programmatic chat UI
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }
        chatOutput = TextView(this).apply {
            textSize = 16f
            text = "Ayra AI Ready!\n"
        }
        val scroll = ScrollView(this).apply { addView(chatOutput) }
        val inputBox = EditText(this).apply { hint = "Say or type command..." }
        val sendBtn = Button(this).apply { text = "Send to Ayra" }

        layout.addView(inputBox)
        layout.addView(sendBtn)
        layout.addView(scroll)
        setContentView(layout)

        commandHandler = AyraCommandHandler(
            context = this,
            onSpeak = { msg ->
                chatOutput.append("Ayra: $msg\n")
                tts.speak(msg, TextToSpeech.QUEUE_FLUSH, null, "ayra_ui")
            },
            onWriteToChat = { text ->
                chatOutput.append("Note: $text\n")
            },
            onReplyNotification = { sender, body ->
                AyraNotificationService.replyTo(sender, body, this)
            },
            getUnreadMessages = {
                AyraNotificationService.recentMessages.toList()
            }
        )

        sendBtn.setOnClickListener {
            val cmd = inputBox.text.toString()
            if (cmd.isNotBlank()) {
                chatOutput.append("You: $cmd\n")
                commandHandler.handleInput(cmd)
                inputBox.text.clear()
            }
        }

        // Start background service
        startService(Intent(this, AyraVoiceService::class.java))
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("en", "IN")
        }
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
