// SettingsScreen.kt: full-screen settings page with Mouse, Pen, Connection, and Display tabs of grouped settings.
package dev.padlink.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.padlink.R
import dev.padlink.settings.BtMode
import dev.padlink.settings.InkTimeoutMode
import dev.padlink.settings.MouseButtonId
import dev.padlink.settings.MouseSettings
import dev.padlink.settings.PenAspect
import dev.padlink.settings.PenCanvasColor
import dev.padlink.settings.PenMode
import dev.padlink.settings.PenSettings
import dev.padlink.settings.PressureCurve
import dev.padlink.settings.Settings
import dev.padlink.settings.SettingsStore
import dev.padlink.settings.SideButtonAction
import dev.padlink.ui.theme.PenCanvasPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ItemPadding = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
private val GroupShape = RoundedCornerShape(20.dp)
private val ThumbSize = 26.dp
private val TrackHeight = 6.dp

/** Full-screen settings; [initialTab] 0 Mouse, 1 Pen, 2 Connection, 3 Display. [onBack] closes the page. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel, initialTab: Int = 0, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val store = viewModel.store
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val forgotMessage = stringResource(R.string.helpers_forgotten)

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.settings_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf(R.string.tab_mouse, R.string.tab_pen, R.string.tab_connection, R.string.tab_display)
                        .forEachIndexed { i, title ->
                            Tab(
                                selected = tab == i,
                                onClick = { tab = i },
                                text = { Text(stringResource(title), maxLines = 1) },
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            when (tab) {
                0 -> MouseTab(settings, store)
                1 -> PenTab(settings, store)
                2 -> ConnectionTab(settings, store) {
                    store.putStringSet(SettingsStore.KEY_APPROVED_HELPERS, emptySet())
                    scope.launch { snackbar.showSnackbar(forgotMessage) }
                }
                else -> DisplayTab(settings, store)
            }
        }
    }
}

/** Pointer, scroll, click, and layout settings. */
@Composable
private fun MouseTab(settings: Settings, store: SettingsStore) {
    val m = settings.mouse
    val speedFormat: @Composable (Int) -> String = { it.toString() }
    SettingsGroup(R.string.group_pointer) {
        SliderItem(
            R.string.setting_pointer_speed, m.pointerSpeed, 0..100, step = 5,
            default = MouseSettings().pointerSpeed,
            startLabel = R.string.slider_slow, endLabel = R.string.slider_fast, format = speedFormat,
        ) { store.putInt(SettingsStore.KEY_POINTER_SPEED, it) }
        ItemDivider()
        SliderItem(
            R.string.setting_scroll_speed, m.scrollSpeed, 0..100, step = 5,
            default = MouseSettings().scrollSpeed,
            startLabel = R.string.slider_slow, endLabel = R.string.slider_fast, format = speedFormat,
        ) { store.putInt(SettingsStore.KEY_SCROLL_SPEED, it) }
        ItemDivider()
        SwitchItem(R.string.setting_invert_scroll, R.string.invert_scroll_summary, m.invertScroll) {
            store.putBoolean(SettingsStore.KEY_INVERT_SCROLL, it)
        }
        ItemDivider()
        SwitchItem(R.string.setting_touch_click, R.string.touch_click_summary, m.touchClicks) {
            store.putBoolean(SettingsStore.KEY_TOUCH_CLICK, it)
        }
    }
    SettingsGroup(R.string.group_layout) {
        MultiChoiceItem(
            R.string.setting_scroll_bar,
            listOf("left" to R.string.option_left, "right" to R.string.option_right),
            buildSet {
                if (m.scrollBarLeft) add("left")
                if (m.scrollBarRight) add("right")
            },
        ) { store.putStringSet(SettingsStore.KEY_SHOW_SCROLL_BAR, it) }
        ItemDivider()
        MultiChoiceItem(
            R.string.setting_button_position,
            listOf("top" to R.string.option_top, "bottom" to R.string.option_bottom),
            buildSet {
                if (m.buttonsTop) add("top")
                if (m.buttonsBottom) add("bottom")
            },
        ) { store.putStringSet(SettingsStore.KEY_SHOW_MOUSE_BUTTONS, it) }
        ItemDivider()
        MultiChoiceItem(
            R.string.setting_visible_buttons,
            listOf(
                MouseButtonId.LEFT.key to R.string.button_left,
                MouseButtonId.MIDDLE.key to R.string.button_middle,
                MouseButtonId.RIGHT.key to R.string.button_right,
            ),
            m.visibleButtons.map { it.key }.toSet(),
        ) { store.putStringSet(SettingsStore.KEY_VISIBLE_MOUSE_BUTTONS, it) }
    }
}

/** Annotation timeout and canvas color, then S Pen mode, tablet mapping, pressure, and side-button settings. */
@Composable
private fun PenTab(settings: Settings, store: SettingsStore) {
    val p = settings.pen
    SettingsGroup(R.string.group_annotations) {
        ChoiceItem(
            R.string.setting_ink_timeout,
            listOf(InkTimeoutMode.DEFAULT to R.string.ink_timeout_default, InkTimeoutMode.CUSTOM to R.string.ink_timeout_custom),
            p.inkTimeoutMode,
            summary = R.string.ink_timeout_help,
            formatArg = PenSettings.DEFAULT_INK_TIMEOUT_S,
        ) { store.putString(SettingsStore.KEY_PEN_INK_TIMEOUT, it.key) }
        if (p.inkTimeoutMode == InkTimeoutMode.CUSTOM) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
                InkTimeoutField(p.inkTimeoutCustomS) { store.putInt(SettingsStore.KEY_PEN_INK_TIMEOUT_S, it) }
            }
        }
        ItemDivider()
        CanvasColorItem(p.canvasColor) { store.putString(SettingsStore.KEY_PEN_CANVAS_COLOR, it.key) }
    }
    SettingsGroup(R.string.group_s_pen) {
        ChoiceItem(
            R.string.setting_pen_mode,
            listOf(PenMode.TABLET to R.string.pen_mode_tablet, PenMode.POINTER to R.string.pen_mode_pointer),
            p.mode,
            summary = if (p.mode == PenMode.TABLET) R.string.pen_mode_tablet_help else R.string.pen_mode_pointer_help,
        ) { store.putString(SettingsStore.KEY_PEN_MODE, it.key) }
        if (p.mode == PenMode.TABLET) {
            ItemDivider()
            ChoiceItem(
                R.string.setting_pen_aspect,
                listOf(
                    PenAspect.AUTO to R.string.aspect_auto,
                    PenAspect.WIDE_16_9 to R.string.aspect_16_9,
                    PenAspect.WIDE_16_10 to R.string.aspect_16_10,
                    PenAspect.RATIO_3_2 to R.string.aspect_3_2,
                    PenAspect.ULTRAWIDE_21_9 to R.string.aspect_21_9,
                    PenAspect.STRETCH to R.string.aspect_stretch,
                ),
                p.aspect,
            ) { store.putString(SettingsStore.KEY_PEN_ASPECT, it.key) }
            ItemDivider()
            SliderItem(
                R.string.setting_pen_area, p.areaPercent, 50..100, step = 5,
                default = null,
                startLabel = R.string.slider_area_min, endLabel = R.string.slider_area_max,
                format = { stringResource(R.string.value_percent, it) },
            ) { store.putInt(SettingsStore.KEY_PEN_AREA, it) }
            ItemDivider()
            ChoiceItem(
                R.string.setting_pen_pressure,
                listOf(
                    PressureCurve.SOFT to R.string.pressure_soft,
                    PressureCurve.NORMAL to R.string.pressure_normal,
                    PressureCurve.FIRM to R.string.pressure_firm,
                ),
                p.pressure,
            ) { store.putString(SettingsStore.KEY_PEN_PRESSURE, it.key) }
            ItemDivider()
            ChoiceItem(
                R.string.setting_pen_side_button,
                listOf(SideButtonAction.BARREL to R.string.side_barrel, SideButtonAction.ERASER to R.string.side_eraser),
                p.sideButton,
            ) { store.putString(SettingsStore.KEY_PEN_SIDE_BUTTON, it.key) }
        }
    }
}

/** Bluetooth stack preference and wired trust management; [onForgetHelpers] clears approved computers. */
@Composable
private fun ConnectionTab(settings: Settings, store: SettingsStore, onForgetHelpers: () -> Unit) {
    SettingsGroup(R.string.group_bluetooth) {
        ChoiceItem(
            R.string.setting_bt_mode,
            listOf(BtMode.AUTO to R.string.bt_mode_auto, BtMode.CLASSIC to R.string.bt_mode_classic, BtMode.BLE to R.string.bt_mode_ble),
            settings.connection.btMode,
            summary = R.string.bt_mode_help,
        ) { store.putString(SettingsStore.KEY_BT_MODE, it.key) }
    }
    SettingsGroup(R.string.wired_help_title) {
        Column(ItemPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(R.string.wired_help_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onForgetHelpers) { Text(stringResource(R.string.action_forget_helpers)) }
        }
    }
}

/** Vibration and screen settings. */
@Composable
private fun DisplayTab(settings: Settings, store: SettingsStore) {
    SettingsGroup(R.string.group_feedback) {
        SwitchItem(R.string.setting_haptics, R.string.haptics_summary, settings.mouse.haptics) {
            store.putBoolean(SettingsStore.KEY_HAPTICS, it)
        }
        ItemDivider()
        SwitchItem(R.string.setting_keep_screen_on, R.string.keep_screen_on_summary, settings.mouse.keepScreenOn) {
            store.putBoolean(SettingsStore.KEY_KEEP_SCREEN_ON, it)
        }
    }
}

/** Titled, rounded card holding related setting items. */
@Composable
private fun SettingsGroup(@StringRes title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 16.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(GroupShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            content = content,
        )
    }
}

/** Hairline between items inside a group, inset to the item text. */
@Composable
private fun ItemDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

/** Item title with an optional supporting line under it. */
@Composable
private fun ItemText(@StringRes title: Int, @StringRes summary: Int?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        if (summary != null) {
            Text(
                stringResource(summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Whole-row toggle with a title, a supporting line, and a trailing switch. */
@Composable
private fun SwitchItem(@StringRes title: Int, @StringRes summary: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .then(ItemPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemText(title, summary, Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * Integer slider that follows the finger freely and saves on release, with a value pill, step buttons
 * that move by [step], end labels, and an optional marker at [default].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderItem(
    @StringRes title: Int,
    value: Int,
    range: IntRange,
    step: Int,
    default: Int?,
    @StringRes startLabel: Int,
    @StringRes endLabel: Int,
    format: @Composable (Int) -> String,
    onChange: (Int) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val shown = draft.roundToInt().coerceIn(range)
    val interaction = remember { MutableInteractionSource() }
    val span = (range.last - range.first).toFloat()
    val name = stringResource(title)

    /** Saves [v] clamped to [range] when it differs from the stored value. */
    fun commit(v: Int) {
        val c = v.coerceIn(range)
        draft = c.toFloat()
        if (c != value) onChange(c)
    }

    Column(ItemPadding) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            ) {
                Text(
                    format(shown),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { commit(shown - step) }, enabled = shown > range.first) {
                Icon(Icons.Filled.Remove, stringResource(R.string.slider_decrease, name))
            }
            Slider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { commit(draft.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                interactionSource = interaction,
                thumb = { SliderThumb(interaction) },
                track = {
                    SliderTrack(
                        fraction = (draft - range.first) / span,
                        defaultFraction = default?.let { (it - range.first) / span },
                    )
                },
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { commit(shown + step) }, enabled = shown < range.last) {
                Icon(Icons.Filled.Add, stringResource(R.string.slider_increase, name))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (label in listOf(startLabel, endLabel)) {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Round slider knob ringed in the card color; grows slightly while pressed or dragged. */
@Composable
private fun SliderThumb(interaction: MutableInteractionSource) {
    val pressed by interaction.collectIsPressedAsState()
    val dragged by interaction.collectIsDraggedAsState()
    val scale by animateFloatAsState(if (pressed || dragged) 1.2f else 1f, label = "thumbScale")
    Box(
        Modifier
            .size(ThumbSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .border(4.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape),
    )
}

/** Thin rounded track filled up to [fraction], with a dot at [defaultFraction] when set. */
@Composable
private fun SliderTrack(fraction: Float, defaultFraction: Float?) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = active.copy(alpha = 0.18f)
    val markerOnActive = MaterialTheme.colorScheme.onPrimary
    Canvas(Modifier.fillMaxWidth().height(TrackHeight)) {
        val radius = CornerRadius(size.height / 2)
        val filled = size.width * fraction.coerceIn(0f, 1f)
        drawRoundRect(inactive, cornerRadius = radius)
        if (filled > 0f) drawRoundRect(active, size = Size(filled, size.height), cornerRadius = radius)
        if (defaultFraction != null) {
            val x = size.width * defaultFraction.coerceIn(0f, 1f)
            drawCircle(
                color = if (x <= filled) markerOnActive else active,
                radius = 2.dp.toPx(),
                center = Offset(x, size.height / 2),
            )
        }
    }
}

/**
 * Single-choice setting: a full-width segmented row for up to three options, wrapping chips for more.
 * [formatArg], when set, fills a `%1$d` placeholder in the option labels.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceItem(
    @StringRes label: Int,
    options: List<Pair<T, Int>>,
    selected: T,
    @StringRes summary: Int? = null,
    formatArg: Int? = null,
    onSelect: (T) -> Unit,
) {
    Column(ItemPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ItemText(label, summary)
        val titles = options.map { (_, text) -> if (formatArg != null) stringResource(text, formatArg) else stringResource(text) }
        if (options.size <= 3) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                options.forEachIndexed { i, (value, _) ->
                    SegmentedButton(
                        selected = value == selected,
                        onClick = { onSelect(value) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                        colors = segmentColors(),
                        icon = {},
                        label = { Text(titles[i], maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { i, (value, _) ->
                    FilterChip(
                        selected = value == selected,
                        onClick = { onSelect(value) },
                        label = { Text(titles[i]) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
    }
}

/** Multi-choice setting shown as a full-width segmented row and persisted as a string set. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiChoiceItem(
    @StringRes label: Int,
    options: List<Pair<String, Int>>,
    selected: Set<String>,
    onChange: (Set<String>) -> Unit,
) {
    Column(ItemPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ItemText(label, null)
        MultiChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (key, text) ->
                val on = key in selected
                SegmentedButton(
                    checked = on,
                    onCheckedChange = { onChange(if (it) selected + key else selected - key) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    colors = segmentColors(),
                    icon = {},
                    label = { Text(stringResource(text), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

/** Segmented button colors using the app's blue container for the selected segments. */
@Composable
private fun segmentColors() = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
)

/** Seconds field for the custom annotation timeout; only values in range are saved. */
@Composable
private fun InkTimeoutField(seconds: Int, onValid: (Int) -> Unit) {
    val range = PenSettings.INK_TIMEOUT_RANGE_S
    var text by rememberSaveable { mutableStateOf(seconds.toString()) }
    val valid = text.toIntOrNull()?.let { it in range } == true
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter(Char::isDigit).take(range.last.toString().length)
            text.toIntOrNull()?.takeIf { it in range }?.let(onValid)
        },
        label = { Text(stringResource(R.string.ink_timeout_field)) },
        suffix = { Text(stringResource(R.string.ink_timeout_unit)) },
        isError = !valid,
        supportingText = { if (!valid) Text(stringResource(R.string.ink_timeout_error, range.first, range.last)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Five round canvas color swatches spread across the row; the selected one shows a check mark and its name. */
@Composable
private fun CanvasColorItem(selected: PenCanvasColor, onSelect: (PenCanvasColor) -> Unit) {
    Column(ItemPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.setting_canvas_color),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(canvasColorName(selected)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (color in PenCanvasColor.entries) {
                val palette = PenCanvasPalette.of(color)
                val name = stringResource(canvasColorName(color))
                val isSelected = color == selected
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else palette.content.copy(alpha = 0.4f),
                            shape = CircleShape,
                        )
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(color) })
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = palette.content)
                }
            }
        }
    }
}

/** Display name of a canvas color. */
@StringRes
private fun canvasColorName(color: PenCanvasColor): Int = when (color) {
    PenCanvasColor.GREY -> R.string.canvas_color_grey
    PenCanvasColor.BLUE -> R.string.canvas_color_blue
    PenCanvasColor.GREEN -> R.string.canvas_color_green
    PenCanvasColor.ORANGE -> R.string.canvas_color_orange
    PenCanvasColor.RED -> R.string.canvas_color_red
}
