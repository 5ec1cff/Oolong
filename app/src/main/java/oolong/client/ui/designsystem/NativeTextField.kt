package oolong.client.ui.designsystem

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActionScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import oolong.client.R
import oolong.client.ui.designsystem.theme.ExtendedTheme
import oolong.client.util.hideKeyboard
import oolong.client.util.showKeyboard
import kotlin.math.ceil

/** Plain Android editing, with Compose owning the text and the surrounding layout. */
@Composable
fun NativeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    cursorColor: Color = ExtendedTheme.colors.accent,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    focusRequester: NativeFocusRequester? = null,
) = NativeTextFieldImpl(
    value, null, onValueChange, {}, modifier, enabled, readOnly, textStyle,
    cursorColor, keyboardOptions, keyboardActions, singleLine, maxLines, focusRequester,
)

/** Used by the picture editor, which also owns the selection of the caption being edited. */
@Composable
fun NativeTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalTextStyle.current,
    cursorColor: Color = ExtendedTheme.colors.accent,
    outlineColor: Color = Color.Unspecified,
    outlineWidth: Float = 0f,
    focusRequester: NativeFocusRequester? = null,
) = NativeTextFieldImpl(
    value.text, value.selection,
    { onValueChange(value.copy(text = it)) },
    { onValueChange(it) }, modifier, true, false, textStyle,
    cursorColor, KeyboardOptions.Default, KeyboardActions.Default, false, Int.MAX_VALUE, focusRequester,
    outlineColor, outlineWidth,
)

@Composable
private fun NativeTextFieldImpl(
    value: String,
    selection: TextRange?,
    onTextChange: (String) -> Unit,
    onSelectionChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    readOnly: Boolean,
    textStyle: TextStyle,
    cursorColor: Color,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    singleLine: Boolean,
    maxLines: Int,
    focusRequester: NativeFocusRequester?,
    outlineColor: Color = Color.Unspecified,
    outlineWidth: Float = 0f,
) {
    val density = LocalDensity.current
    val host = LocalView.current
    val focusManager = LocalFocusManager.current
    val typeface by LocalFontFamilyResolver.current.resolve(
        textStyle.fontFamily, textStyle.fontWeight ?: FontWeight.Normal,
        textStyle.fontStyle ?: FontStyle.Normal, textStyle.fontSynthesis ?: FontSynthesis.All,
    )
    val fontSize = with(density) { textStyle.fontSize.toPx() }
    val lineHeight = with(density) {
        when (textStyle.lineHeight.type) {
            TextUnitType.Sp -> textStyle.lineHeight.toPx()
            TextUnitType.Em -> fontSize * textStyle.lineHeight.value
            else -> fontSize
        }
    }
    val textColor = if (textStyle.color == Color.Unspecified) ExtendedTheme.colors.text else textStyle.color
    // A rejected edit may leave the model unchanged. Still run update to restore that text.
    var edit by remember { mutableIntStateOf(0) }
    val modelEdit = edit
    Box(modifier, propagateMinConstraints = true) {
        AndroidView(
            factory = { context -> NativeEditText(context) },
            update = { view ->
                view.updating = true
                val inputType = keyboardOptions.androidInputType(singleLine)
                if (view.inputType != inputType) {
                    view.inputType = inputType
                    view.setSingleLine(singleLine)
                }
                view.maxLines = if (singleLine) 1 else maxLines
                view.isEnabled = enabled
                view.isFocusable = !readOnly
                view.isFocusableInTouchMode = !readOnly
                view.typeface = typeface as Typeface
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSize)
                view.setLineSpacing(lineHeight - view.paint.fontSpacing, 1f)
                view.gravity = (if (singleLine) Gravity.CENTER_VERTICAL else Gravity.TOP) or when (textStyle.textAlign) {
                    TextAlign.Center -> Gravity.CENTER_HORIZONTAL
                    TextAlign.Right -> Gravity.RIGHT
                    TextAlign.End -> Gravity.END
                    else -> Gravity.START
                }
                view.fontFeatureSettings = textStyle.fontFeatureSettings
                view.letterSpacing = when (textStyle.letterSpacing.type) {
                    TextUnitType.Em -> textStyle.letterSpacing.value
                    TextUnitType.Sp -> with(density) { textStyle.letterSpacing.toPx() } / fontSize
                    else -> 0f
                }
                view.setTextColor(textColor.toArgb())
                view.setCursorColor(cursorColor.toArgb())
                view.outlineColor = if (outlineColor == Color.Unspecified) null else outlineColor.toArgb()
                view.outlineWidth = outlineWidth
                val outlinePadding = if (view.outlineColor != null) ceil(outlineWidth / 2).toInt() else 0
                if (view.paddingLeft != outlinePadding) view.setPadding(outlinePadding, outlinePadding, outlinePadding, outlinePadding)
                view.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or keyboardOptions.imeAction.androidAction(singleLine)
                view.onPreIme = { event -> (host.getTag(R.id.native_text_field_pre_ime) as? NativeTextFieldPreIme)?.onKeyEvent(event) == true }
                view.onEdit = { text, revision ->
                    edit = revision
                    if (selection == null) onTextChange(text.text) else onSelectionChange(text)
                }
                view.onSelection = { if (selection != null) onSelectionChange(it) }
                view.setOnEditorActionListener { _, action, _ ->
                    val handler = when (action) {
                        EditorInfo.IME_ACTION_DONE -> keyboardActions.onDone
                        EditorInfo.IME_ACTION_GO -> keyboardActions.onGo
                        EditorInfo.IME_ACTION_NEXT -> keyboardActions.onNext
                        EditorInfo.IME_ACTION_PREVIOUS -> keyboardActions.onPrevious
                        EditorInfo.IME_ACTION_SEARCH -> keyboardActions.onSearch
                        EditorInfo.IME_ACTION_SEND -> keyboardActions.onSend
                        else -> null
                    }
                    if (handler == null) false else {
                        handler(object : KeyboardActionScope {
                            override fun defaultKeyboardAction(imeAction: ImeAction) {
                                when (imeAction) {
                                    ImeAction.Done -> hideKeyboard(view.context, view)
                                    ImeAction.Next -> focusManager.moveFocus(FocusDirection.Next)
                                    ImeAction.Previous -> focusManager.moveFocus(FocusDirection.Previous)
                                    else -> Unit
                                }
                            }
                        })
                        true
                    }
                }
                view.updateValue(value, selection, modelEdit)
                view.updating = false
                focusRequester?.bind(view)
            },
            onRelease = { it.focusRequester?.unbind(it) },
        )
    }
}

@Composable
fun NativeOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: NativeFocusRequester? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = ExtendedTheme.colors
    Box(
        modifier.heightIn(min = 56.dp).border(if (focused) 2.dp else 1.dp, if (focused) colors.emphasis else colors.textSecondary, RoundedCornerShape(4.dp)).padding(16.dp),
        propagateMinConstraints = true,
    ) {
        NativeTextField(
            value, onValueChange,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.hasFocus },
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = true,
            cursorColor = colors.emphasis,
            focusRequester = focusRequester,
        )
    }
}

/** A focus request can arrive before AndroidView is laid out or its dialog has window focus. */
@Stable
class NativeFocusRequester {
    private var view: NativeEditText? = null
    internal var pending = false

    fun requestFocus() {
        pending = true
        view?.applyFocusRequest()
    }

    internal fun bind(view: NativeEditText) {
        this.view = view
        view.focusRequester = this
        view.applyFocusRequest()
    }

    internal fun unbind(view: NativeEditText) {
        if (this.view === view) this.view = null
        view.focusRequester = null
    }
}

internal fun interface NativeTextFieldPreIme {
    fun onKeyEvent(event: KeyEvent): Boolean
}

internal class NativeEditText(context: Context) : AppCompatEditText(context) {
    var updating = false
    var onEdit: (TextFieldValue, Int) -> Unit = { _, _ -> }
    var onSelection: ((TextFieldValue) -> Unit)? = null
    var onPreIme: (KeyEvent) -> Boolean = { false }
    var outlineColor: Int? = null
    var outlineWidth = 0f
    private var edit = 0
    internal var focusRequester: NativeFocusRequester? = null

    init {
        background = null
        setPadding(0, 0, 0, 0)
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        includeFontPadding = false
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        setOnFocusChangeListener { _, _ ->
            post {
                if (hasFocus()) showKeyboard(context, this)
                else if (rootView.findFocus()?.onCheckIsTextEditor() != true) hideKeyboard(context, this)
            }
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (!updating) onEdit(currentValue(), ++edit)
            }
        })
    }

    internal fun applyFocusRequest() {
        val requester = focusRequester ?: return
        if (requester.pending && width > 0 && height > 0 && hasWindowFocus() && requestFocus()) {
            requester.pending = false
            showKeyboard(context, this)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        applyFocusRequest()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) applyFocusRequest()
    }

    fun updateValue(value: String, selection: TextRange?, modelEdit: Int) {
        // An update captured before the latest native edit must not replace composing text.
        if (modelEdit != edit) return
        if (text.toString() != value) {
            val start = selectionStart.coerceIn(0, value.length)
            val end = selectionEnd.coerceIn(0, value.length)
            setText(value)
            setSelection(start, end)
        }
        if (selection != null && (selectionStart != selection.start || selectionEnd != selection.end)) {
            setSelection(selection.start.coerceIn(0, value.length), selection.end.coerceIn(0, value.length))
        }
    }

    private fun currentValue(): TextFieldValue {
        val content = text ?: return TextFieldValue()
        val start = BaseInputConnection.getComposingSpanStart(content)
        val end = BaseInputConnection.getComposingSpanEnd(content)
        return TextFieldValue(content.toString(), TextRange(selectionStart.coerceAtLeast(0), selectionEnd.coerceAtLeast(0)), if (start >= 0 && end >= 0) TextRange(start, end) else null)
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        // TextView may call this before this subclass has finished its constructor.
        if (!updating && selStart >= 0 && selEnd >= 0) onSelection?.invoke(currentValue())
    }

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean = onPreIme(event) || super.onKeyPreIme(keyCode, event)

    fun setCursorColor(color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && textCursorDrawable?.let { it is GradientDrawable && it.color?.defaultColor == color } != true) {
            textCursorDrawable = GradientDrawable().apply {
                setColor(color)
                setSize((2 * resources.displayMetrics.density).toInt(), 0)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textSelectHandle?.setTint(color)
            textSelectHandleLeft?.setTint(color)
            textSelectHandleRight?.setTint(color)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val outline = outlineColor
        if (outline != null && outlineWidth > 0f) {
            val fill = paint.color
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = outlineWidth
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = outline
            val save = canvas.save()
            canvas.translate(totalPaddingLeft.toFloat(), totalPaddingTop.toFloat())
            layout?.draw(canvas)
            canvas.restoreToCount(save)
            paint.style = Paint.Style.FILL
            paint.color = fill
        }
        super.onDraw(canvas)
    }
}

private fun KeyboardOptions.androidInputType(singleLine: Boolean): Int {
    val type = when (keyboardType) {
        KeyboardType.Number -> InputType.TYPE_CLASS_NUMBER
        KeyboardType.Decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        KeyboardType.Phone -> InputType.TYPE_CLASS_PHONE
        KeyboardType.Email -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        KeyboardType.Uri -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        KeyboardType.Password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        KeyboardType.NumberPassword -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        KeyboardType.Ascii -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        else -> InputType.TYPE_CLASS_TEXT
    }
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return type
    return type or (if (singleLine) 0 else InputType.TYPE_TEXT_FLAG_MULTI_LINE) or when (capitalization) {
        KeyboardCapitalization.Characters -> InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        KeyboardCapitalization.Words -> InputType.TYPE_TEXT_FLAG_CAP_WORDS
        KeyboardCapitalization.Sentences -> InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        else -> 0
    }
}

private fun ImeAction.androidAction(singleLine: Boolean): Int = when (this) {
    ImeAction.Done -> EditorInfo.IME_ACTION_DONE
    ImeAction.Go -> EditorInfo.IME_ACTION_GO
    ImeAction.Next -> EditorInfo.IME_ACTION_NEXT
    ImeAction.Previous -> EditorInfo.IME_ACTION_PREVIOUS
    ImeAction.Search -> EditorInfo.IME_ACTION_SEARCH
    ImeAction.Send -> EditorInfo.IME_ACTION_SEND
    ImeAction.None -> EditorInfo.IME_ACTION_NONE
    else -> if (singleLine) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NONE
}
