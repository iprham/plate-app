package com.platelog.offline.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.platelog.offline.util.Fonts
import com.platelog.offline.util.Persian
import com.platelog.offline.util.PlateParts

private val PlateBlue = Color(0xFF1B4DA8)
private val PlateInk = Color(0xFF111111)
private val FlagGreen = Color(0xFF239F40)
private val FlagRed = Color(0xFFDA0000)

/** Shows ASCII digits as Persian digits without changing the stored text (same length). */
private object PersianDigitsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(AnnotatedString(Persian.show(text.text)), OffsetMapping.Identity)
}

@Composable
private fun plateBoldFamily(): FontFamily {
    val ctx = LocalContext.current
    return remember { FontFamily(Fonts.bold(ctx)) }
}

@Composable
private fun PlateStrip() {
    Column(
        modifier = Modifier.width(36.dp).fillMaxHeight().background(PlateBlue).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.width(22.dp).height(15.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f).background(FlagGreen))
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.White))
            Box(Modifier.fillMaxWidth().weight(1f).background(FlagRed))
        }
        Text(
            text = "I.R.\nIRAN",
            color = Color.White,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Editable Iranian private-car plate drawn like a real plate (left to right):
 * [blue strip] [2 digits] [letter] [3 digits] | [«ایران» over the 2-digit region code].
 * Enter on the keyboard moves to the next box; the letter can be typed or chosen from a list.
 */
@Composable
fun PlateEditor(
    first: String,
    letter: String,
    last: String,
    region: String,
    onFirst: (String) -> Unit,
    onLetter: (String) -> Unit,
    onLast: (String) -> Unit,
    onRegion: (String) -> Unit,
    autoJump: Boolean,
    modifier: Modifier = Modifier
) {
    var showLetters by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val bold = plateBoldFamily()
    val numStyle = TextStyle(
        fontFamily = bold, fontSize = 34.sp, fontWeight = FontWeight.Bold,
        color = PlateInk, textAlign = TextAlign.Center
    )

    Column(modifier = modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(BorderStroke(3.dp, PlateInk), RoundedCornerShape(12.dp)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlateStrip()
                DigitBox(first, 2, onFirst, numStyle, Modifier.weight(2f), "۰۰", autoJump)
                LetterBox(letter, onLetter, numStyle, Modifier.weight(1.8f), autoJump)
                DigitBox(last, 3, onLast, numStyle, Modifier.weight(3f), "۰۰۰", autoJump)
                Column(
                    modifier = Modifier
                        .weight(2.2f)
                        .fillMaxHeight()
                        .border(BorderStroke(2.dp, PlateInk)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().weight(0.36f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "ایران",
                            style = TextStyle(
                                fontFamily = bold, fontSize = 13.sp,
                                fontWeight = FontWeight.Bold, color = PlateInk
                            )
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(PlateInk))
                    DigitBox(
                        region, 2, onRegion, numStyle.copy(fontSize = 28.sp),
                        Modifier.fillMaxWidth().weight(0.64f), "۰۰", autoJump
                    )
                }
            }
        }
        TextButton(onClick = { showLetters = true }) {
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            Text(tr("pick_letter"))
        }
    }

    if (showLetters) {
        AlertDialog(
            onDismissRequest = { showLetters = false },
            title = { Text(tr("choose_letter_title")) },
            text = {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.height(300.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(Persian.plateLetters) { l ->
                            Box(
                                modifier = Modifier
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (l == letter) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { onLetter(l); showLetters = false },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    l,
                                    style = TextStyle(
                                        fontFamily = bold, fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLetters = false }) { Text(tr("cancel")) } }
        )
    }
}

@Composable
private fun DigitBox(
    value: String,
    maxLen: Int,
    onChange: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier,
    placeholder: String,
    autoJump: Boolean
) {
    val focus = LocalFocusManager.current
    Box(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                val v = Persian.plateField(raw, maxLen)
                onChange(v)
                if (autoJump && v.length == maxLen && v != value) focus.moveFocus(FocusDirection.Next)
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(Color.Black),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            visualTransformation = PersianDigitsTransformation,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = style.copy(color = Color(0xFFC9C9C9)))
                    }
                    inner()
                }
            }
        )
    }
}

/** The letter box accepts a typed Persian letter (any keyboard) or a value picked from the list. */
@Composable
private fun LetterBox(
    letter: String,
    onLetter: (String) -> Unit,
    style: TextStyle,
    modifier: Modifier,
    autoJump: Boolean
) {
    val focus = LocalFocusManager.current
    Box(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        BasicTextField(
            value = letter,
            onValueChange = { raw ->
                if (raw.isEmpty() || raw.length < letter.length) {
                    onLetter("")
                } else {
                    val m = Persian.matchLetter(raw) ?: Persian.matchLetter(raw.takeLast(1))
                    if (m != null) {
                        onLetter(m)
                        if (autoJump) focus.moveFocus(FocusDirection.Next)
                    }
                }
            },
            singleLine = true,
            textStyle = style.copy(fontSize = if (letter.length > 1) 26.sp else 34.sp),
            cursorBrush = SolidColor(Color.Black),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
            visualTransformation = PersianDigitsTransformation,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (letter.isEmpty()) {
                        Text("حرف", style = style.copy(fontSize = 20.sp, color = Color(0xFFC9C9C9)))
                    }
                    inner()
                }
            }
        )
    }
}

/** Read-only plate rendering with the same real-plate geometry. */
@Composable
fun PlateView(parts: PlateParts, modifier: Modifier = Modifier) {
    val bold = plateBoldFamily()
    val style = TextStyle(
        fontFamily = bold, fontSize = 26.sp, fontWeight = FontWeight.Bold,
        color = PlateInk, textAlign = TextAlign.Center
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White)
                .border(BorderStroke(2.5.dp, PlateInk), RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(30.dp).fillMaxHeight().background(PlateBlue).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.width(18.dp).height(12.dp)) {
                    Box(Modifier.fillMaxWidth().weight(1f).background(FlagGreen))
                    Box(Modifier.fillMaxWidth().weight(1f).background(Color.White))
                    Box(Modifier.fillMaxWidth().weight(1f).background(FlagRed))
                }
                Text(
                    "I.R.\nIRAN", color = Color.White, fontSize = 6.sp, lineHeight = 7.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
            Text(Persian.show(parts.first), style = style, modifier = Modifier.weight(2f))
            Text(Persian.show(parts.letter), style = style, modifier = Modifier.weight(1.8f))
            Text(Persian.show(parts.last), style = style, modifier = Modifier.weight(3f))
            Column(
                modifier = Modifier.weight(2.2f).fillMaxHeight().border(BorderStroke(1.5.dp, PlateInk)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.fillMaxWidth().weight(0.36f), contentAlignment = Alignment.Center) {
                    Text("ایران", style = style.copy(fontSize = 11.sp))
                }
                Box(Modifier.fillMaxWidth().height(1.5.dp).background(PlateInk))
                Box(Modifier.fillMaxWidth().weight(0.64f), contentAlignment = Alignment.Center) {
                    Text(Persian.show(parts.region), style = style.copy(fontSize = 22.sp))
                }
            }
        }
    }
}
