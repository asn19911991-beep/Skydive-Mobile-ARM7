package com.asn.skydivearm7

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var statusText: TextView
    private val screenCaptureRequest = 4101
    private val audioPermissionRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 28)
        }

        val title = TextView(this).apply {
            text = "SKYDIVE MOBILE"
            textSize = 26f
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "ARMv7 • Galaxy J7 Prime 2"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 28)
        }
        statusText = TextView(this).apply {
            text = "Hazır. Özellikleri kullanmak için izin ver."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }
        val audioButton = Button(this).apply {
            text = "Mikrofon iznini etkinleştir"
            setOnClickListener { requestAudioPermission() }
        }
        val screenButton = Button(this).apply {
            text = "Ekran paylaşımını başlat"
            setOnClickListener { requestScreenCapture() }
        }
        val info = TextView(this).apply {
            text = "Not: Bu ilk geliştirme sürümüdür. Ekran paylaşımı için Android'in sistem onayı gerekir. Henüz Skydive sunucusuna bağlanmaz ve uygulamaları otomatik kontrol etmez."
            textSize = 13f
            setPadding(0, 28, 0, 0)
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(statusText)
        root.addView(audioButton)
        root.addView(screenButton)
        root.addView(info)
        setContentView(root)
    }

    private fun requestAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) {
            statusText.text = "Mikrofon izni zaten verilmiş."
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                audioPermissionRequest
            )
        }
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), screenCaptureRequest)
    }

    @Deprecated("Kept compatible with older Android versions")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenCaptureRequest) {
            statusText.text = if (resultCode == Activity.RESULT_OK && data != null) {
                "Ekran paylaşım izni verildi. Güvenli aktarım katmanı sonraki aşamada eklenecek."
            } else {
                "Ekran paylaşımına izin verilmedi."
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest) {
            statusText.text = if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                "Mikrofon izni verildi."
            } else {
                "Mikrofon izni verilmedi."
            }
        }
    }
}
