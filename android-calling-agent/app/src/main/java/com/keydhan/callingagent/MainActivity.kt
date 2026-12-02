package com.keydhan.callingagent

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val navy = Color.rgb(13, 27, 52)
    private val gold = Color.rgb(212, 175, 55)
    private val pale = Color.rgb(245, 247, 250)
    private val muted = Color.rgb(104, 115, 130)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createHomeScreen())
    }

    private fun createHomeScreen(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pale)
            setPadding(dp(20), dp(28), dp(20), dp(20))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val brand = TextView(this).apply {
            text = "KEYDHAN"
            textSize = 13f
            letterSpacing = 0.18f
            setTextColor(gold)
            gravity = Gravity.CENTER
        }
        root.addView(brand, matchWidthWrap())

        val title = TextView(this).apply {
            text = "Calling Agent"
            textSize = 27f
            setTextColor(navy)
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(4))
        }
        root.addView(title, matchWidthWrap())

        val subtitle = TextView(this).apply {
            text = "Your smart sales calling workspace"
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle, matchWidthWrap())

        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(navy)
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        val summaryTitle = TextView(this).apply {
            text = "Today's Calling Desk"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        summary.addView(summaryTitle, matchWidthWrap())

        val summaryNote = TextView(this).apply {
            text = "Import your customer Excel file to get started."
            textSize = 13f
            setTextColor(Color.rgb(224, 228, 235))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        summary.addView(summaryNote, matchWidthWrap())

        val summaryParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(28)
            bottomMargin = dp(22)
        }
        root.addView(summary, summaryParams)

        root.addView(sectionLabel("QUICK ACTIONS"), matchWidthWrap())

        addActionButton(root, "Import Customer Excel")
        addActionButton(root, "Open Customer List")
        addActionButton(root, "Call History")
        addActionButton(root, "AI Sales Assistant")

        val footer = TextView(this).apply {
            text = "Local-first • Your customer data stays on this device"
            textSize = 11f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
        }
        root.addView(footer, matchWidthWrap())

        return root
    }

    private fun sectionLabel(value: String): TextView = TextView(this).apply {
        text = value
        textSize = 11f
        letterSpacing = 0.12f
        setTextColor(muted)
        setPadding(0, 0, 0, dp(10))
    }

    private fun addActionButton(parent: LinearLayout, label: String) {
        val button = Button(this).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTextColor(navy)
            setBackgroundColor(Color.WHITE)
            contentDescription = label
            if (label == "Import Customer Excel") {
                setOnClickListener {
                    startActivity(
                        Intent(this@MainActivity, com.keydhan.callingagent.ui.importer.ExcelImportActivity::class.java)
                    )
                }
            }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(52)
        ).apply {
            bottomMargin = dp(10)
        }
        parent.addView(button, params)
    }

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
