package com.slaytercitytv.slaytube.ui.components

import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.slaytercitytv.slaytube.ui.theme.Brand
import kotlinx.coroutines.launch

/** gradient nagłówka paneli, ten sam co na karcie CDA Premium */
val SheetHeaderBrush = Brush.linearGradient(listOf(Color(0xFF3A0D1C), Color(0xFF261B4D)))

/** stan panelu, który zamyka się dopiero po wyraźnym zsunięciu; modyfikator idzie na treść */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSlaySheetState(dismissable: Boolean = true): Pair<androidx.compose.material3.SheetState, Modifier> {
    val canDismiss by rememberUpdatedState(dismissable)
    val container by rememberUpdatedState(LocalWindowInfo.current.containerSize.height.toFloat())
    val minPx = with(LocalDensity.current) { 120.dp.toPx() }
    // położenie przy dotknięciu; stan w tablicy, bo lambda powstaje wcześniej
    val downOffset = remember { floatArrayOf(Float.NaN) }
    val holder = remember { arrayOfNulls<androidx.compose.material3.SheetState>(1) }
    val state = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { v ->
            when {
                v != SheetValue.Hidden -> true
                !canDismiss -> false
                else -> {
                    val off = holder[0]?.let { runCatching { it.requireOffset() }.getOrNull() }
                    val start = downOffset[0]
                    if (off == null || start.isNaN()) true else {
                        val moved = off - start
                        // bez przesunięcia: wstecz, tło albo kod
                        moved < 2f || moved > maxOf(minPx, (container - start) * 0.35f)
                    }
                }
            }
        },
    )
    holder[0] = state
    val mod = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            downOffset[0] = runCatching { state.requireOffset() }.getOrDefault(Float.NaN)
        }
    }
    return state to mod
}

/** panel od dołu; close() chowa go z animacją i woła onDismiss */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlayBottomSheet(
    onDismiss: () -> Unit,
    dismissable: Boolean = true,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val (state, touch) = rememberSlaySheetState(dismissable)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(
        onDismissRequest = { if (dismissable) onDismiss() },
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(touch)
                .imePadding()
                .navigationBarsPadding()
        ) { content(close) }
    }
}

/** uchwyt panelu, do położenia na nagłówku */
@Composable
fun SheetHandle(modifier: Modifier = Modifier, color: Color = Color(0xFF5A4A66)) {
    Box(
        modifier
            .size(width = 40.dp, height = 4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color)
    )
}

/** Panel z gradientowym nagłówkiem (ikona, tytuł, podtytuł) i przewijaną treścią */
@Composable
fun SlaySheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    icon: ImageVector? = null,
    dismissable: Boolean = true,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    SlayBottomSheet(onDismiss = onDismiss, dismissable = dismissable) { close ->
        Column(
            Modifier
                .fillMaxWidth()
                .background(SheetHeaderBrush)
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp)
        ) {
            SheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Brand.gradient),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9C9D6))
                    }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)
        ) { content(close) }
    }
}

/** opcja do wyboru w ramce, wybrana ma ramkę w kolorze marki */
@Composable
fun SheetOption(selected: Boolean, title: String, subtitle: String? = null, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(end = 12.dp, top = 4.dp, bottom = if (subtitle != null) 10.dp else 4.dp),
            verticalAlignment = if (subtitle != null) Alignment.Top else Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(Modifier.padding(top = if (subtitle != null) 12.dp else 0.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** pole tekstowe wypełnione, aktywne dostaje ramkę w kolorze marki */
@Composable
fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    hidden: Boolean = false,
    singleLine: Boolean = true,
    placeholder: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailing,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = fill,
            unfocusedContainerColor = fill,
            errorContainerColor = fill,
            unfocusedBorderColor = Color.Transparent,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
