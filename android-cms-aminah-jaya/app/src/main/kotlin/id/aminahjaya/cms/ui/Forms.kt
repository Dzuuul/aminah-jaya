package id.aminahjaya.cms.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

// ── Screen frames ──────────────────────────────────────────────────────────

/** Back arrow + title over the canvas, for screens opened from a list or menu. */
@Composable
fun DetailHeader(title: String, onBack: () -> Unit, action: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Palette.OnCanvas)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = Palette.OnCanvas,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/** The trash button of an edit screen's header. */
@Composable
fun DeleteAction(enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(Icons.Filled.Delete, contentDescription = "Hapus", tint = Palette.OnCanvas)
    }
}

/**
 * A screen opened on top of the tabs: header, scrolling content, and an optional [bottomBar]
 * (usually [SaveBar]) that rides above the keyboard. While [busy] back is ignored, so a save is not
 * cut off; while [dirty] back asks before throwing the changes away.
 */
@Composable
fun StackScreen(
    title: String,
    onBack: () -> Unit,
    busy: Boolean = false,
    dirty: Boolean = false,
    action: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    var askDiscard by remember { mutableStateOf(false) }
    val leave = {
        when {
            busy -> Unit
            dirty -> askDiscard = true
            else -> onBack()
        }
    }
    BackHandler(enabled = busy || dirty) { leave() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (overlay != null) 96.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header") { DetailHeader(title, onBack = leave, action = action) }
                content()
            }
            overlay?.invoke(this)
        }
        bottomBar?.invoke()
    }

    if (askDiscard) {
        ConfirmDialog(
            title = "Buang perubahan?",
            text = "Perubahan yang belum disimpan akan hilang.",
            confirmLabel = "Buang",
            onConfirm = onBack,
            onDismiss = { askDiscard = false },
        )
    }
}

/** A list screen: pull to refresh, and an add button in thumb reach. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScaffold(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (onAdd != null) 96.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
                content = content,
            )
        }
        if (addLabel != null && onAdd != null) AddButton(addLabel, onAdd)
    }
}

/** A list opened on top of the tabs: back header, pull to refresh, optional add button. */
@Composable
fun ListScreen(
    title: String,
    onBack: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    ListScaffold(refreshing, onRefresh, addLabel, onAdd) {
        item(key = "header") { DetailHeader(title, onBack, action) }
        content()
    }
}

/**
 * The rows of a paged list, [shown] being the loaded items after any search filter. The next page
 * loads by itself when the end of the list scrolls into view.
 */
fun <T> LazyListScope.pagedItems(
    loader: PagedLoader<T>,
    shown: List<T>,
    key: (T) -> Any,
    empty: String,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    row: @Composable (T) -> Unit,
) {
    if (!loader.loaded && loader.error == null) item { LoadingTile() }
    if (loader.loaded && shown.isEmpty() && !loader.hasMore) item { EmptyTile(empty) }
    items(shown, key = key) { row(it) }
    loader.error?.let { item { ErrorTile(it, if (loader.loaded) onLoadMore else onRefresh) } }
    if (loader.loaded && loader.hasMore && loader.error == null) {
        item(key = "more-${loader.items.size}") {
            LaunchedEffect(Unit) { onLoadMore() }
            LoadingTile("Memuat lagi…")
        }
    }
}

/** The rows of a list loaded in one request. */
fun <T> LazyListScope.loadedItems(
    state: Load<List<T>>,
    key: (T) -> Any,
    empty: String,
    onRetry: () -> Unit,
    row: @Composable (T) -> Unit,
) {
    when (state) {
        Load.Loading -> item { LoadingTile() }
        is Load.Failed -> item { ErrorTile(state.message, onRetry) }
        is Load.Ready -> {
            if (state.value.isEmpty()) item { EmptyTile(empty) }
            items(state.value, key = key) { row(it) }
        }
    }
}

/** A full-width button pinned under a form, above the keyboard. */
@Composable
fun SaveBar(label: String, enabled: Boolean = true, busy: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Palette.Canvas).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Button(
            onClick = onClick,
            enabled = enabled && !busy,
            colors = ButtonDefaults.buttonColors(
                containerColor = Palette.Butter,
                contentColor = Palette.Ink,
                disabledContainerColor = Palette.CanvasSoft,
                disabledContentColor = Palette.OnCanvasMuted,
            ),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Palette.OnCanvas)
            } else {
                Text(label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun BoxScope.AddButton(label: String, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
        text = { Text(label) },
        containerColor = Palette.Butter,
        contentColor = Palette.Ink,
        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
    )
}

// ── Content pieces ─────────────────────────────────────────────────────────

/** A tile with a heading: one group of a form or a detail page. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable () -> Unit) {
    Tile(modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        content()
    }
}

@Composable
fun EmptyTile(text: String) {
    Tile(Modifier.fillMaxWidth()) { Text(text, color = Palette.Muted) }
}

/** A label above a value, for detail pages. */
@Composable
fun InfoLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A small count in a butter pill, e.g. unread notifications. */
@Composable
fun CountBadge(count: Int, modifier: Modifier = Modifier) {
    Text(
        if (count > 99) "99+" else count.toString(),
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Ink,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Palette.Butter)
            .defaultMinSize(minWidth = 22.dp)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** A row that opens a chooser: label, the current choice, a chevron. */
@Composable
fun PickerRow(label: String, value: String?, placeholder: String, onClick: () -> Unit, isError: Boolean = false) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isError) Palette.BadSoft else Palette.Surface2)
            .clickableRow(onClick)
            .padding(horizontal = 14.dp)
            .heightIn(min = 40.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
            Text(
                value ?: placeholder,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
                color = if (value != null) Palette.Ink else Palette.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Palette.Muted)
    }
}

// ── Inputs ─────────────────────────────────────────────────────────────────

@Composable
fun TextInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    placeholder: String? = null,
    supporting: String? = null,
    minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    isError: Boolean = false,
) {
    val multiLine = minLines > 1
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = !multiLine,
        minLines = minLines,
        isError = isError,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = if (multiLine) ImeAction.Default else ImeAction.Next,
        ),
        modifier = modifier,
    )
}

/** Whole numbers only; empty means 0. [supporting] gets the current value, e.g. to show it as Rupiah. */
@Composable
fun NumberInput(
    label: String,
    value: Long,
    onChange: (Long) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    prefix: String? = null,
    suffix: String? = null,
    placeholder: String? = null,
    supporting: ((Long) -> String?)? = null,
    isError: Boolean = false,
    maxDigits: Int = 12,
) {
    var text by remember { mutableStateOf(if (value == 0L) "" else value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            text = input.filter(Char::isDigit).take(maxDigits).trimStart('0')
            onChange(text.toLongOrNull() ?: 0L)
        },
        label = { Text(label) },
        prefix = prefix?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.invoke(value)?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

@Composable
fun PasswordInput(label: String, value: String, onChange: (String) -> Unit, supporting: String? = null, isError: Boolean = false) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = supporting?.let { { Text(it) } },
        isError = isError,
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
        trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Sembunyi" else "Lihat") } },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, description: String? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickableRow { onChange(!checked) },
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Palette.Canvas,
                checkedThumbColor = Palette.Butter,
                uncheckedTrackColor = Palette.Surface2,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, label: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(text) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Palette.Canvas,
                        selectedLabelColor = Palette.OnCanvas,
                    ),
                    modifier = Modifier.heightIn(min = 40.dp),
                )
            }
        }
    }
}

/** A list of short texts (sizes, flavours): chips to remove, a field to add (comma separates several). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsInput(label: String, values: List<String>, onChange: (List<String>) -> Unit, placeholder: String) {
    var draft by remember { mutableStateOf("") }
    val add = {
        val parts = draft.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct().filter { it !in values }
        if (parts.isNotEmpty()) onChange(values + parts)
        draft = ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        if (values.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                values.forEach { value ->
                    InputChip(
                        selected = false,
                        onClick = { onChange(values - value) },
                        label = { Text(value) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Hapus $value", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 40.dp),
                    )
                }
            }
        }
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            trailingIcon = {
                IconButton(onClick = add, enabled = draft.isNotBlank()) { Icon(Icons.Filled.Add, contentDescription = "Tambah") }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Date, then time, in the phone's time zone. [onClear] adds a clear button; leave it out when the
 * API cannot clear the value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeInput(
    label: String,
    value: Instant?,
    onChange: (Instant) -> Unit,
    onClear: (() -> Unit)? = null,
    placeholder: String = "Belum diatur",
    isError: Boolean = false,
) {
    val zone = ZoneId.systemDefault()
    var pickingDate by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            PickerRow(label, value?.let { dateTime(it, zone) }, placeholder, onClick = { pickingDate = true }, isError = isError)
        }
        if (value != null && onClear != null) {
            IconButton(onClick = onClear) { Icon(Icons.Filled.Close, contentDescription = "Kosongkan $label", tint = Palette.Muted) }
        }
    }

    if (pickingDate) {
        val initial = (value ?: Instant.now()).atZone(zone).toLocalDate()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDate = false
                    pickedDate = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                }) { Text("Lanjut pilih jam") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Batal") } },
        ) { DatePicker(state = state, showModeToggle = false) }
    }

    pickedDate?.let { date ->
        val time = value?.atZone(zone)?.toLocalTime() ?: LocalTime.of(0, 0)
        val state = rememberTimePickerState(initialHour = time.hour, initialMinute = time.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickedDate = null },
            title = { Text("Jam") },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    pickedDate = null
                    onChange(date.atTime(state.hour, state.minute).atZone(zone).toInstant())
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { pickedDate = null }) { Text("Batal") } },
        )
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirmLabel, color = Palette.BadDeep) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}
