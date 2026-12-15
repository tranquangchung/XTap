package com.xtap.app.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.xtap.app.R

/**
 * The "Quick search" box UI, built with plain Views. Needs no WindowManager:
 * anything with a Context (the overlay service, a Robolectric screenshot test)
 * can build it. Everything window-related (focus, clipboard, dragging) stays
 * outside and comes in as callbacks.
 *
 * Layout: header 44dp + input row 44dp + result area 150dp.
 */
class QuickDictBox(
    private val ctx: Context,
    val dark: Boolean,
    var onClose: (() -> Unit)? = null,
    var onLookup: (() -> Unit)? = null,
    var onPaste: (() -> Unit)? = null,
    var onInputFocus: (() -> Unit)? = null,
    var onSpeak: (() -> Unit)? = null
) {

    val brand = 0xFF0A5FA8.toInt()
    private val teal = 0xFF16D2C4.toInt()
    private val surface = if (dark) 0xFF1B2430.toInt() else 0xFFFFFFFF.toInt()
    val onSurface = if (dark) 0xFFE6EDF5.toInt() else 0xFF15202B.toInt()
    private val muted = if (dark) 0xFF9AA8B8.toInt() else 0xFF5B6B7C.toInt()
    private val field = if (dark) 0xFF26313F.toInt() else 0xFFEFF4F9.toInt()

    /** Header bar: logo, title and close (minimize) button. Drag target. */
    val header: LinearLayout
    /** The word entry field. */
    val input: EditText

    private val body: LinearLayout
    private lateinit var resultRow: LinearLayout
    private lateinit var wordView: TextView
    private lateinit var resultView: TextView

    /** The rounded box (header + body). Put this in your window. */
    val view: LinearLayout

    fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics
    ).toInt()

    init {
        header = buildHeader()
        input = buildInput()
        body = buildBody()
        view = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surface, 16, teal)
            elevation = dp(8).toFloat()
            addView(header)
            addView(body)
        }
    }

    // ---------------------------------------------------------------- build

    private fun rounded(color: Int, radiusDp: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun iconButton(label: String, desc: String, onClick: () -> Unit) = TextView(ctx).apply {
        text = label
        contentDescription = desc
        gravity = Gravity.CENTER
        setTextColor(onSurface)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        minWidth = dp(40); minHeight = dp(40)
        setOnClickListener { onClick() }
    }

    private fun buildHeader() = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(2), dp(4), dp(2))
        addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_qs_bubble) },
            LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(TextView(ctx).apply {
            text = "Quick search"
            setTextColor(onSurface)
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(iconButton("✕", "Thu nhỏ") { onClose?.invoke() })
    }

    private fun buildInput() = EditText(ctx).apply {
        hint = "Nhập hoặc dán từ cần tra…"
        setHintTextColor(muted)
        setTextColor(onSurface)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        background = rounded(field, 10)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_SEARCH
        setOnEditorActionListener { _, actionId, ev ->
            val enter = ev?.keyCode == KeyEvent.KEYCODE_ENTER && ev.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_SEARCH || enter) {
                onLookup?.invoke(); true
            } else false
        }
        setOnTouchListener { v, e ->
            // Touching the field takes keyboard focus back (clears NOT_FOCUSABLE).
            if (e.action == MotionEvent.ACTION_DOWN) onInputFocus?.invoke()
            v.onTouchEvent(e)
        }
    }

    private fun buildBody(): LinearLayout {
        val paste = iconButton("📋", "Dán") { onPaste?.invoke() }
        val go = TextView(ctx).apply {
            text = "Tra"
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setTypeface(typeface, Typeface.BOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            background = rounded(brand, 10)
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { onLookup?.invoke() }
        }
        val inputRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(paste)
            addView(go, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)))
        }

        resultView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.15f)
            setTextColor(muted)
        }
        // First result line: the word (bold) + grey /IPA/, then the 🔊 button.
        wordView = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setLineSpacing(0f, 1.15f)
            setOnClickListener { onSpeak?.invoke() }  // tapping the word also speaks
        }
        val speak = iconButton("🔊", "Đọc") { onSpeak?.invoke() }
        resultRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            addView(wordView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(speak)
        }
        val scroll = ScrollView(ctx).apply {
            setPadding(0, dp(8), 0, 0)
            addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                addView(resultRow)
                addView(resultView)
            })
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), dp(12))
            addView(inputRow)
            addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(150)))
        }
    }

    // -------------------------------------------------------------- results

    /**
     * First line: word (bold) + grey /IPA/ + 🔊. Then the translation and the
     * small grey direction line. [ipa] null -> the line shows just the word.
     */
    fun showResult(query: String, translation: String, meta: String, ipa: String? = null) {
        resultRow.visibility = View.VISIBLE
        wordView.setTextColor(onSurface)
        wordView.text = SpannableStringBuilder().apply {
            append(query, StyleSpan(Typeface.BOLD), 0)
            if (ipa != null) {
                append("  /")
                append(ipa)
                append("/  ", ForegroundColorSpan(muted), 0)
            }
        }
        resultView.setTextColor(onSurface)
        resultView.text = SpannableStringBuilder().apply {
            append(translation.trim())
            append("\n")
            append(meta, ForegroundColorSpan(muted), 0)
            setSpan(RelativeSizeSpan(0.8f), length - meta.length, length, 0)
        }
    }

    fun showMessage(msg: String) {
        resultRow.visibility = View.GONE
        resultView.setTextColor(muted)
        resultView.text = msg
    }
}