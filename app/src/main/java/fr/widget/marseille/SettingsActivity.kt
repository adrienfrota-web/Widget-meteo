package fr.widget.marseille

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface

class SettingsActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(Color.rgb(245, 247, 249))
        }
        val title = TextView(this).apply {
            text = "Météo – localisation"
            textSize = 23f
            setTextColor(Color.rgb(35, 54, 70))
            typeface = Typeface.DEFAULT_BOLD
        }
        val explanation = TextView(this).apply {
            text = "Le widget utilise la dernière position connue de votre téléphone. " +
                "Autorisez l’accès à la localisation pendant l’utilisation de l’application. " +
                "La position obtenue est mémorisée pour continuer à afficher la météo lorsque " +
                "la localisation du téléphone est ensuite désactivée."
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, 18, 0, 18)
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, 8, 0, 18)
        }
        val grant = Button(this).apply {
            text = "Autoriser la localisation"
            setOnClickListener { requestLocation() }
        }
        val refresh = Button(this).apply {
            text = "Actualiser le widget"
            setOnClickListener {
                sendBroadcast(Intent(this@SettingsActivity, WeatherWidgetProvider::class.java).apply {
                    action = "fr.widget.marseille.REFRESH"
                })
                status.text = "Actualisation demandée."
            }
        }
        root.addView(title)
        root.addView(explanation)
        root.addView(status)
        root.addView(grant)
        root.addView(refresh)
        setContentView(root)
        updateStatus()
        if (!hasLocationPermission()) requestLocation()
    }

    private fun hasLocationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocation() {
        requestPermissions(
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION),
            REQUEST_LOCATION
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION) {
            if (hasLocationPermission()) {
                WeatherWidgetProvider.refresh(this)
                status.text = "Autorisation accordée. Recherche de la dernière position connue."
            } else {
                status.text = "Autorisation refusée : Marseille sera utilisée par défaut."
            }
        }
    }

    private fun updateStatus() {
        status.text = if (hasLocationPermission()) {
            "Autorisation de localisation déjà accordée."
        } else {
            "Aucune autorisation. Marseille sera utilisée par défaut."
        }
    }

    companion object { private const val REQUEST_LOCATION = 41 }
}
