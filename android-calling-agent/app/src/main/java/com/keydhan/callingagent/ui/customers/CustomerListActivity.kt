package com.keydhan.callingagent.ui.customers

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.keydhan.callingagent.data.Customer
import com.keydhan.callingagent.data.local.DatabaseProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Displays locally stored CRM customers and supports live text search.
 */
class CustomerListActivity : AppCompatActivity() {

    private val navy = Color.rgb(13, 27, 52)
    private val muted = Color.rgb(104, 115, 130)
    private lateinit var listContainer: LinearLayout
    private lateinit var searchInput: EditText
    private var searchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(createScreen())
        observeSearch("")
    }

    private fun createScreen(): LinearLayout {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(16))
            setBackgroundColor(Color.rgb(245, 247, 250))
        }

        val title = TextView(this).apply {
            text = "Customer List"
            textSize = 24f
            setTextColor(navy)
        }
        root.addView(title, matchWidthWrap())

        searchInput = EditText(this).apply {
            hint = "Search name, mobile or city"
            singleLine = true
            textSize = 15f
            setPadding(dp(12), 0, dp(12), 0)
        }
        root.addView(
            searchInput,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply { topMargin = dp(14); bottomMargin = dp(12) }
        )
        searchInput.addTextChangedListener(SimpleTextWatcher { query ->
            observeSearch(query)
        })

        val scroll = ScrollView(this)
        listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(
            listContainer,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )
        return root
    }

    private fun observeSearch(query: String) {
        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            DatabaseProvider.getInstance(applicationContext)
                .customerRepository
                .searchCustomers(query)
                .collectLatest { customers ->
                    renderCustomers(customers)
                }
        }
    }

    private fun renderCustomers(customers: List<Customer>) {
        listContainer.removeAllViews()

        if (customers.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No customers found. Import an Excel file to add customers."
                textSize = 14f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(36), dp(16), dp(36))
            }
            listContainer.addView(empty, matchWidthWrap())
            return
        }

        val count = TextView(this).apply {
            text = "Customers: ${customers.size}"
            textSize = 13f
            setTextColor(muted)
            setPadding(0, 0, 0, dp(10))
        }
        listContainer.addView(count, matchWidthWrap())

        customers.forEach { customer ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            val name = TextView(this).apply {
                text = customer.name
                textSize = 17f
                setTextColor(navy)
            }
            card.addView(name, matchWidthWrap())

            val details = TextView(this).apply {
                text = buildString {
                    append(customer.mobileNumber)
                    customer.city?.takeIf(String::isNotBlank)?.let {
                        append(" • ")
                        append(it)
                    }
                    appendLine()
                    append("Product: ")
                    append(customer.productType.name.replace('_', ' '))
                    append("  |  Status: ")
                    append(customer.callStatus.name.replace('_', ' '))
                    customer.requestedLoanAmount?.let {
                        appendLine()
                        append("Loan amount: ₹")
                        append("%,d".format(it))
                    }
                }
                textSize = 13f
                setTextColor(muted)
                setPadding(0, dp(6), 0, 0)
            }
            card.addView(details, matchWidthWrap())

            listContainer.addView(
                card,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            )
        }
    }

    private fun matchWidthWrap() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

/** Small text watcher adapter to keep the Activity independent of UI libraries. */
private class SimpleTextWatcher(
    private val onTextChanged: (String) -> Unit
) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
        onTextChanged(s?.toString().orEmpty())
    }
    override fun afterTextChanged(s: android.text.Editable?) = Unit
}
