@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jaysay.coursetable.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.pressScale
import com.jaysay.coursetable.R

/** Shared native-style controls. Keep Compose semantics, input and accessibility contracts. */
@Composable
fun AppButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = AppShapes.small, colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.Button(onClick, modifier.defaultMinSize(minHeight = 44.dp).pressScale(source), enabled, shape,
        colors, elevation = null, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
fun AppTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = AppShapes.small, colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.TextButton(onClick, modifier.defaultMinSize(minHeight = 44.dp).pressScale(source), enabled, shape,
        colors, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
fun AppOutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = AppShapes.small, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
    content: @Composable RowScope.() -> Unit
) = AppButton(onClick, modifier, enabled, shape,
    colors.copy(containerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)), contentPadding, content)

@Composable
fun AppFilledTonalButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = AppShapes.small, colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
    content: @Composable RowScope.() -> Unit
) = AppOutlinedButton(onClick, modifier, enabled, shape, colors, contentPadding, content)

@Composable
fun AppIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(), content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    androidx.compose.material3.IconButton(onClick, modifier.pressScale(source, pressedScale = 0.90f), enabled, colors,
        interactionSource = source, content = content)
}

@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier,
    enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val thumbWidthState = animateDpAsState(if (pressed) 32.dp else 27.dp, Motion.snappy(), label = "thumbWidth")
    val progressState = animateFloatAsState(if (checked) 1f else 0f, Motion.snappy(), label = "switchThumb")
    val trackState = animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f), Motion.eased(160), label = "switchTrack")
    Box(modifier.sizeIn(minWidth = 51.dp, minHeight = 48.dp)
        .pressScale(source, 0.96f, pressedAlpha = 1f)
        .then(if (onCheckedChange == null) Modifier else Modifier.toggleable(checked, source, null,
            enabled, Role.Switch, onCheckedChange)).alpha(if (enabled) 1f else 0.4f), Alignment.Center) {
        Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).drawBehind { drawRect(trackState.value) }) {
            Box(Modifier
                .offset {
                    val tw = thumbWidthState.value.toPx()
                    val progress = progressState.value.coerceIn(-0.04f, 1.04f)
                    IntOffset((2.dp.toPx() + (47.dp.toPx() - tw) * progress).roundToInt(), 2.dp.roundToPx())
                }
                .layout { measurable, _ ->
                    val twPx = thumbWidthState.value.roundToPx()
                    val thPx = 27.dp.roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(twPx, thPx))
                    layout(twPx, thPx) { placeable.placeRelative(0, 0) }
                }
                .shadow(2.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
}

@Composable
fun AppCheckbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier,
    enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val colorState = animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent,
        Motion.eased(150), label = "checkFill")
    val outlineState = animateColorAsState(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        Motion.eased(150), label = "checkBorder")
    val checkScaleState = animateFloatAsState(if (checked) 1f else 0f, Motion.snappy(), label = "checkScale")
    val checkAlphaState = animateFloatAsState(if (checked) 1f else 0f, Motion.eased(120), label = "checkAlpha")
    Box(modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
        .pressScale(source, pressedScale = 0.88f)
        .then(if (onCheckedChange == null) Modifier else Modifier.toggleable(checked, source, null,
            enabled, Role.Checkbox, onCheckedChange)).alpha(if (enabled) 1f else 0.4f), Alignment.Center) {
        Box(
            Modifier.size(23.dp).drawBehind {
                val stroke = 1.dp.toPx()
                val radius = size.minDimension / 2f
                drawCircle(color = colorState.value, radius = radius)
                drawCircle(color = outlineState.value, radius = (radius - stroke / 2f).coerceAtLeast(0f), style = Stroke(stroke))
            },
            Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, null, Modifier.size(17.dp).graphicsLayer {
                scaleX = checkScaleState.value.coerceAtLeast(0f)
                scaleY = scaleX
                alpha = checkAlphaState.value
            }, tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
fun AppRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier,
    enabled: Boolean = true, colors: RadioButtonColors = RadioButtonDefaults.colors()) {
    val source = remember { MutableInteractionSource() }
    val accent = if (enabled) colors.selectedColor else colors.disabledSelectedColor
    val ring = if (enabled) colors.unselectedColor else colors.disabledUnselectedColor
    val outlineState = animateColorAsState(if (selected) accent else ring, Motion.eased(150), label = "radioRing")
    val dotScaleState = animateFloatAsState(if (selected) 1f else 0f, Motion.snappy(), label = "radioDot")
    Box(modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
        .pressScale(source, pressedScale = 0.88f)
        .then(if (onClick == null) Modifier else Modifier.selectable(selected, source, null, enabled,
            Role.RadioButton, onClick)), Alignment.Center) {
        // 未选中同样画出外环：否则整组选项里只有当前项可见，其余是空白。
        Box(
            Modifier.size(22.dp).drawBehind {
                val stroke = 1.5.dp.toPx()
                drawCircle(
                    color = outlineState.value,
                    radius = (size.minDimension / 2f - stroke / 2f).coerceAtLeast(0f),
                    style = Stroke(stroke)
                )
            },
            Alignment.Center
        ) {
            Box(Modifier.size(11.dp).graphicsLayer {
                scaleX = dotScaleState.value.coerceAtLeast(0f)
                scaleY = scaleX
            }.background(accent, CircleShape))
        }
    }
}

@Composable
fun AppFilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null, shape: Shape = AppShapes.small) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else
        MaterialTheme.colorScheme.surfaceVariant, Motion.eased(150), label = "selectionFill")
    val contentColor by animateColorAsState(if (selected) MaterialTheme.colorScheme.onPrimary else
        MaterialTheme.colorScheme.onSurface, Motion.eased(150), label = "selectionText")
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Row(modifier.defaultMinSize(minHeight = 42.dp).pressScale(source, 0.94f).clip(shape).background(fill)
                .selectable(selected, source, null, enabled, Role.Tab, onClick)
                .alpha(if (enabled) 1f else 0.4f).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                leadingIcon?.invoke()
                label()
                trailingIcon?.invoke()
            }
        }
    }
}

@Composable
fun AppAssistChip(onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null) {
    AppTextButton(onClick, modifier, enabled, colors = ButtonDefaults.textButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface)) {
        leadingIcon?.invoke()
        label()
        trailingIcon?.invoke()
    }
}

@Composable
fun AppSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholderText: String,
    clearContentDescription: String,
    modifier: Modifier = Modifier,
    clearButtonTestTag: String? = null,
    onClear: () -> Unit = { onValueChange("") }
) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val outline by animateColorAsState(
        if (focused) scheme.primary else Color.Transparent, Motion.eased(160), label = "searchBorder"
    )
    val fill by animateColorAsState(
        if (focused) scheme.primary.copy(alpha = 0.08f) else scheme.surfaceVariant,
        Motion.eased(160), label = "searchFill"
    )
    val searchStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.defaultMinSize(minHeight = 46.dp).clip(AppShapes.input)
            .background(fill).border(1.25.dp, outline, AppShapes.input),
        interactionSource = source,
        singleLine = true,
        textStyle = searchStyle.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        decorationBox = { innerTextField ->
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp).padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholderText, style = searchStyle, color = scheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    innerTextField()
                }
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = value.isNotEmpty(),
                        enter = scaleIn(Motion.snappy(), 0.7f) + fadeIn(Motion.eased(120)),
                        exit = scaleOut(Motion.exitEased(90), 0.7f) + fadeOut(Motion.exitEased(90))
                    ) {
                        AppIconButton(
                            onClick = onClear,
                            modifier = Modifier.size(34.dp).then(
                                if (clearButtonTestTag != null) Modifier.testTag(clearButtonTestTag) else Modifier
                            )
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = clearContentDescription,
                                tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    )
}

/** Stable inset labels and soft fields; labels never float or cut through an outline. */
@Composable
fun AppTextField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, readOnly: Boolean = false, textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null, placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null, isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE, minLines: Int = 1,
    shape: Shape = AppShapes.input, colors: TextFieldColors = OutlinedTextFieldDefaults.colors()) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    val outline by animateColorAsState(when {
        !focused -> Color.Transparent
        isError -> scheme.error
        else -> scheme.primary
    }, Motion.eased(160), label = "fieldBorder")
    val fill by animateColorAsState(when {
        isError -> scheme.error.copy(alpha = 0.08f)
        focused -> scheme.primary.copy(alpha = 0.08f)
        else -> scheme.surfaceVariant
    }, Motion.eased(160), label = "fieldFill")
    val foreground = when {
        !enabled -> colors.disabledTextColor
        isError -> colors.errorTextColor
        else -> colors.unfocusedTextColor
    }
    val errorDescription = stringResource(R.string.input_error_accessibility)
    BasicTextField(value, onValueChange,
        modifier = modifier.defaultMinSize(minHeight = 56.dp).clip(shape)
            .background(fill).border(1.25.dp, outline, shape).alpha(if (enabled) 1f else 0.5f)
            .semantics { if (isError) error(errorDescription) },
        enabled = enabled, readOnly = readOnly, interactionSource = source,
        textStyle = textStyle.merge(TextStyle(color = foreground)),
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = singleLine, maxLines = maxLines, minLines = minLines,
        cursorBrush = SolidColor(if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
        decorationBox = { input ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = if (singleLine) Arrangement.Center else Arrangement.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    leadingIcon?.invoke()
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (label != null) {
                            CompositionLocalProvider(LocalContentColor provides if (isError) scheme.error else scheme.onSurfaceVariant) {
                                ProvideTextStyle(MaterialTheme.typography.labelMedium) { label() }
                            }
                        }
                        Box(contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                            if (value.isEmpty() && placeholder != null) {
                                ProvideTextStyle(textStyle.merge(TextStyle(color = scheme.onSurfaceVariant))) {
                                    placeholder()
                                }
                            }
                            input()
                        }
                    }
                    trailingIcon?.invoke()
                }
                if (supportingText != null) {
                    Spacer(Modifier.height(4.dp))
                    ProvideTextStyle(MaterialTheme.typography.bodySmall) { supportingText() }
                }
            }
        })
}
