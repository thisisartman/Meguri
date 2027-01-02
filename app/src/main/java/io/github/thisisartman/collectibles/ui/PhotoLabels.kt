package io.github.thisisartman.collectibles.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Photo
import io.github.thisisartman.collectibles.data.PhotoKind

/**
 * Photo labels (item pages, Task 5.7; owner round 4: "a gradient label strip at the bottom of each photo saying what
 * it is … editable; each place kind starts with a set of default labels that can be changed and added to"). A label
 * is either one of the built-in kinds (the photo's role) or text you typed (`photo.label`); typing a label keeps the
 * role, so a Cover stays a Cover.
 */
sealed interface LabelChoice {
    data class Role(val role: String) : LabelChoice
    data class Typed(val text: String) : LabelChoice
}

/** What a photo's strip says: text (typed, or a named Other photo) or a built-in kind's name. */
sealed interface LabelText {
    data class Typed(val text: String) : LabelText
    data class Kind(val res: Int) : LabelText
}

/** A label typed on some photo, with the kind of thing it is on, so it joins the choices for that kind of place. */
data class UsedLabel(val label: String, val type: ItemType, val card: Boolean)

private fun atStation(type: ItemType) = type == ItemType.EKI_STAMP || type == ItemType.EKITAG

/**
 * The default labels for a photo of a thing of [type] ([card]: a card, built-in or your own): at a station Stamp,
 * Ekitag, Station, Sign; at a card's place Card, Back, Cover, Hand-out place; any other kind its own photo squares,
 * in order (owner, 2026-12-30). Picked by the collectible's kind, which says what kind of place it is at.
 */
fun defaultLabels(type: ItemType, card: Boolean): List<String> = when {
    card -> listOf(PhotoKind.STAMP, PhotoKind.BACK, PhotoKind.MANHOLE, PhotoKind.PLACE)
    atStation(type) -> listOf(PhotoKind.STAMP, PhotoKind.EKITAG, PhotoKind.PLACE, PhotoKind.SIGN)
    else -> photoKinds(type)
}

/** Which defaults a thing shares: labels typed at one kind of place are offered at that kind only. */
private fun labelGroup(type: ItemType, card: Boolean): String = when {
    card -> "card"
    atStation(type) -> "station"
    else -> type.name
}

/** The choices in the Label sheet: the defaults, then each label already typed at that kind of place, once. */
fun labelChoices(type: ItemType, card: Boolean, used: List<UsedLabel>): List<LabelChoice> {
    val group = labelGroup(type, card)
    val typed = used.filter { labelGroup(it.type, it.card) == group }.map { it.label.trim() }.filter { it.isNotEmpty() }.distinct()
    return defaultLabels(type, card).map { LabelChoice.Role(it) } + typed.map { LabelChoice.Typed(it) }
}

/** The strip's text: the typed label, else a named Other photo's name, else the kind's own name. */
fun labelText(photo: Photo, type: ItemType): LabelText = photo.label?.trim()?.takeIf { it.isNotEmpty() }?.let { LabelText.Typed(it) }
    ?: photo.role.takeIf { it.startsWith(OTHER_PREFIX) }?.removePrefix(OTHER_PREFIX)?.let { LabelText.Typed(it) }
    ?: LabelText.Kind(kindLabel(type, photo.role))

/** The photo's role and label after picking [choice]: a default sets the role and clears the label; typed text keeps the role. */
fun applyLabel(photo: Photo, choice: LabelChoice): Pair<String, String?> = when (choice) {
    is LabelChoice.Role -> choice.role to null
    is LabelChoice.Typed -> photo.role to choice.text.trim().takeIf { it.isNotEmpty() }
}

/** The choice shown as picked for [photo] in the Label sheet. */
fun currentChoice(photo: Photo): LabelChoice = photo.label?.trim()?.takeIf { it.isNotEmpty() }?.let { LabelChoice.Typed(it) } ?: LabelChoice.Role(photo.role)

@Composable
fun labelString(t: LabelText): String = when (t) {
    is LabelText.Typed -> t.text
    is LabelText.Kind -> stringResource(t.res)
}

/**
 * The Label sheet's list: one row per choice to pick, then "Add a label" to type a new one. [typing] is the text being
 * typed; a typed label is picked by typing it.
 */
@Composable
fun LabelChoices(type: ItemType, choices: List<LabelChoice>, picked: LabelChoice, typing: String, onPick: (LabelChoice) -> Unit, onType: (String) -> Unit) {
    Column {
        choices.forEach { c ->
            val text = when (c) { is LabelChoice.Role -> stringResource(kindLabel(type, c.role)); is LabelChoice.Typed -> c.text }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = c == picked, role = Role.RadioButton) { onPick(c) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = c == picked, onClick = null)
                Text(text, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        OutlinedTextField(
            value = typing, onValueChange = { onType(it.take(40)) },
            label = { Text(stringResource(R.string.label_add)) }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}
