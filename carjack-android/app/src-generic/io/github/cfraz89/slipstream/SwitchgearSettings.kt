package io.github.cfraz89.slipstream

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.cfraz89.slipstream.ui.R as UiR

/** A mapping open in the editor; [new] until it's first saved. */
private class Editing(val mapping: Mapping, val new: Boolean)

/** The mapping the switchgear follows, for the unit last connected; tapped, the screen to change it. */
@Composable
fun SwitchgearCard(context: Context) {
    var revision by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(false) }
    // Read so a change made on the screen recomposes the row.
    @Suppress("UNUSED_EXPRESSION") revision
    val automatic = Mappings.chosen(context) == null
    SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
        ListRow(
            Leading.Glyph(R.drawable.ic_sl_dpad),
            if (automatic) context.getString(R.string.automatic) else mappingName(context, Mappings.active(context)),
            Mappings.unit(context)?.bluetoothName ?: context.getString(R.string.no_head_unit_yet),
            trailing = { Chevron() },
        ) { open = true }
    }
    if (open) {
        SwitchgearScreen(context) {
            open = false
            revision++
        }
    }
}

/** The unit's own mappings first, then every mapping, searchable. */
@Composable
private fun SwitchgearScreen(context: Context, onClose: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Editing?>(null) }
    @Suppress("UNUSED_EXPRESSION") revision
    val chosen = Mappings.chosen(context)
    val unit = Mappings.unit(context)
    fun choose(id: String?) {
        Mappings.choose(context, id)
        revision++
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Page {
            TopBar(context.getString(R.string.section_switchgear), onClose)
            val ownMappings = Mappings.forUnit(context)
            if (ownMappings.isNotEmpty()) {
                Heading(context.getString(R.string.for_head_unit, unit?.bluetoothName ?: context.getString(R.string.this_head_unit)))
                SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
                    for (mapping in ownMappings) {
                        MappingRow(mapping, chosen == mapping.id) { choose(mapping.id) }
                    }
                }
            }

            Heading(context.getString(R.string.all_mappings))
            TextField(
                query, { query = it },
                placeholder = { Text(context.getString(R.string.search_mappings)) },
                leadingIcon = { Icon(painterResource(UiR.drawable.ic_sl_search), null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
            val automatic = Mappings.automatic(context)
            val auto = Mapping("", context.getString(R.string.automatic), automatic.actions, true)
            val matches = (listOf(auto) + Mappings.all(context)).filter { mapping ->
                query.isBlank() ||
                    mappingName(context, mapping).contains(query.trim(), ignoreCase = true) ||
                    mappingDescription(context, mapping).contains(query.trim(), ignoreCase = true)
            }
            SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
                if (matches.isEmpty()) ListRow(Leading.Glyph(UiR.drawable.ic_sl_info), context.getString(R.string.no_mappings_match))
                for (mapping in matches) {
                    if (mapping === auto) {
                        MappingRow(auto, chosen == null, glyph = UiR.drawable.ic_sl_unit) { choose(null) }
                        continue
                    }
                    MappingRow(
                        mapping, chosen == mapping.id,
                        onEdit = if (mapping.builtIn) null else ({ editing = Editing(mapping, new = false) }),
                    ) { choose(mapping.id) }
                }
            }
            Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
                FilledButton(context.getString(R.string.new_custom_mapping)) {
                    val active = Mappings.active(context)
                    editing = Editing(
                        Mappings.copyOf(
                            active,
                            mappingName(context, active) + context.getString(R.string.custom_mapping_suffix),
                            context.getString(R.string.custom),
                        ),
                        new = true,
                    )
                }
            }
        }

        editing?.let { e ->
            MappingEditor(
                e,
                onSave = {
                    Mappings.save(context, it)
                    if (e.new) Mappings.choose(context, it.id)
                    editing = null
                    revision++
                },
                onDelete = {
                    Mappings.delete(context, e.mapping.id)
                    editing = null
                    revision++
                },
                onClose = { editing = null },
            )
        }
    }
}

private fun mappingName(context: Context, mapping: Mapping) = when (mapping.id) {
    "direct" -> context.getString(R.string.mapping_direct)
    "cfmoto-1000mtx-dpad" -> context.getString(R.string.mapping_cfmoto_dpad)
    "cfmoto-1000mtx-standard" -> context.getString(R.string.mapping_cfmoto_standard)
    else -> mapping.name
}

private fun mappingDescription(context: Context, mapping: Mapping) = when (mapping.id) {
    "direct" -> context.getString(R.string.mapping_direct_description)
    "cfmoto-1000mtx-dpad" -> context.getString(R.string.mapping_cfmoto_dpad_description)
    "cfmoto-1000mtx-standard" -> context.getString(R.string.mapping_cfmoto_standard_description)
    else -> mapping.description
}

@Composable
private fun MappingRow(
    mapping: Mapping,
    selected: Boolean,
    glyph: Int? = null,
    onEdit: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    ListRow(
        Leading.Glyph(glyph ?: if (Action.NEXT in mapping.actions.values) R.drawable.ic_sl_dial else R.drawable.ic_sl_dpad),
        mappingName(context, mapping),
        mappingDescription(context, mapping).ifEmpty { null },
        trailing = {
            Row {
                if (onEdit != null) PlainButton(context.getString(R.string.edit), onEdit)
                if (selected) Icon(painterResource(UiR.drawable.ic_sl_check), context.getString(R.string.chosen), tint = MaterialTheme.colorScheme.primary)
            }
        },
        onClick = onClick,
    )
}

/** Which of a mapping's presses an action is picked for. */
private enum class Press(val title: Int) {
    SINGLE(R.string.inputs),
    DOUBLE(R.string.double_press),
    LONG(R.string.long_press),
}

/** A custom mapping's name and each input's action, on a press, a double press and a long one, kept on Save. */
@Composable
private fun MappingEditor(editing: Editing, onSave: (Mapping) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val mapping = editing.mapping
    var name by remember { mutableStateOf(mapping.name) }
    var actions by remember {
        mutableStateOf(mapOf(Press.SINGLE to mapping.actions, Press.DOUBLE to mapping.doublePress, Press.LONG to mapping.longPress))
    }
    var picking by remember { mutableStateOf<Pair<Press, Input>?>(null) }
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Page {
            TopBar(context.getString(if (editing.new) R.string.new_mapping else R.string.edit_mapping), onClose)
            OutlinedTextField(
                name, { name = it },
                label = { Text(context.getString(R.string.name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            for (press in Press.entries) {
                Heading(context.getString(press.title))
                SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
                    for (input in Input.entries) {
                        ListRow(
                            Leading.Glyph(UiR.drawable.ic_sl_remote), context.getString(input.title),
                            context.getString((actions.getValue(press)[input] ?: Action.NONE).title),
                            trailing = { Chevron() },
                        ) { picking = press to input }
                    }
                }
            }
            Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
                FilledButton(context.getString(R.string.save)) {
                    // Nothing on a double or long press leaves the input acting as it's pressed.
                    fun gestures(press: Press) = actions.getValue(press).filterValues { it != Action.NONE }
                    onSave(
                        mapping.copy(
                            name = name.trim().ifEmpty { mapping.name },
                            actions = actions.getValue(Press.SINGLE),
                            doublePress = gestures(Press.DOUBLE),
                            longPress = gestures(Press.LONG),
                        ),
                    )
                }
                if (!editing.new) PlainButton(context.getString(R.string.delete), onDelete)
            }
        }
        picking?.let { (press, input) ->
            val options = Action.entries
            val current = actions.getValue(press)
            val inputTitle = context.getString(input.title)
            val title = if (press == Press.SINGLE) inputTitle else "$inputTitle, ${context.getString(press.title).lowercase()}"
            ChoiceDialog(title, options.map { context.getString(it.title) }, options.indexOf(current[input] ?: Action.NONE), { picking = null }) {
                actions = actions + (press to current + (input to options[it]))
                picking = null
            }
        }
    }
}
