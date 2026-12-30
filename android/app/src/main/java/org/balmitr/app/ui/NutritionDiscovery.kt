package org.balmitr.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.balmitr.app.R
import org.balmitr.app.data.MealRecipe
import org.balmitr.app.data.MealReply
import org.balmitr.app.ui.theme.BalMitrColors as Ink

private val cream = Color(0xFFFAF8F5)
private val darkTeal = Color(0xFF005F59)
private val mintBorder = Color(0xFFC4E5DD)
private val categories = listOf(
    "" to R.string.studio_all_foods, "porridge" to R.string.studio_porridge,
    "protein" to R.string.w11_protein, "snack" to R.string.studio_snacks,
    "fruit_veg" to R.string.studio_fruit_veg
)

// Display metadata only. Unknown names stay browsable without a guessed nutrition profile.
private fun MealRecipe.presentation(): Pair<String, Int> = when (name.trim().lowercase()) {
    "khichdi", "moong dal khichdi", "vegetable dal khichdi" -> "porridge" to R.drawable.studio_khichdi
    "ragi porridge", "ragi & jaggery halwa" -> "porridge" to R.drawable.studio_ragi
    "besan chilla", "soft moong dal chilla" -> "protein" to R.drawable.studio_chilla
    "banana & roasted chana mash" -> "snack" to R.drawable.studio_sattu
    "fruit bowl", "mixed fruits", "seasonal fruit bowl" -> "fruit_veg" to R.drawable.studio_fruits
    "daliya", "vegetable daliya", "broken wheat (daliya) porridge" -> "porridge" to R.drawable.studio_daliya
    else -> "" to R.drawable.studio_nutrition
}

internal fun matchingRecipes(rows: List<MealRecipe>, query: String, category: String): List<MealRecipe> {
    val term = query.trim()
    return rows.filter { recipe ->
        (category.isEmpty() || recipe.presentation().first == category) &&
            (term.isEmpty() || recipe.name.contains(term, true) || recipe.nameHi.contains(term) ||
                recipe.ingredients.any { it.contains(term, true) } || recipe.ingredientsHi.any { it.contains(term, true) })
    }
}

@Composable
internal fun DiscoveryFilters(
    query: String, hint: String, groups: List<Pair<String, String>>, active: String,
    search: (String) -> Unit, select: (String) -> Unit
) {
    BasicTextField(value = query, onValueChange = { search(it.take(100)) }, singleLine = true,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint },
        textStyle = TextStyle(color = Ink.TextPrimary, fontSize = 15.sp),
        decorationBox = { input ->
            Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, Ink.Border)) {
                Row(Modifier.heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, Modifier.size(18.dp), tint = Ink.TextSecondary)
                    Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        if (query.isEmpty()) Text(hint, color = Ink.TextSecondary, fontSize = 14.sp)
                        input()
                    }
                    if (query.isNotEmpty()) IconButton({ search("") }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.studio_clear_query))
                    }
                }
            }
        })
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEach { (id, label) ->
            val chosen = active == id
            FilterChip(selected = chosen, onClick = { select(id) },
                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                modifier = Modifier.heightIn(min = 38.dp), shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (chosen) Ink.PrimaryTeal else Ink.Border),
                colors = FilterChipDefaults.filterChipColors(containerColor = Color.White,
                    selectedContainerColor = Ink.PrimaryTeal, labelColor = Ink.TextSecondary,
                    selectedLabelColor = Color.White))
        }
    }
}

@Composable
internal fun RecipeDiscovery(result: MealReply.Result) {
    var query by remember(result) { mutableStateOf("") }
    var category by remember(result) { mutableStateOf("") }
    var selected by remember(result) { mutableStateOf<MealRecipe?>(null) }
    var section by remember(result) { mutableStateOf("why") }
    val matches = remember(result, query, category) { matchingRecipes(result.recipes, query, category) }
    val featured = query.isBlank() && category.isEmpty() && matches.isNotEmpty()
    val hindi = LocalConfiguration.current.locales[0].language == "hi"
    val reasons = result.picks.flatMap { it.reasons }.filter { it.isNotBlank() }.distinct()
    DiscoveryFilters(query, stringResource(R.string.studio_find_recipe),
        categories.map { it.first to stringResource(it.second) }, category, { query = it }, { category = it })
    if (matches.isEmpty()) {
        Text(stringResource(R.string.food_no_matches))
        TextButton({ query = ""; category = "" }) { Text(stringResource(R.string.food_reset)) }
    }
    matches.forEachIndexed { index, recipe ->
        val first = featured && index == 0
        if (index == (if (featured) 1 else 0)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (featured) R.string.studio_more_ideas else R.string.studio_local_ideas),
                    Modifier.weight(1f).semantics { heading() }, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.studio_meal_count, matches.size), fontSize = 12.sp, color = Ink.TextSecondary)
            }
        }
        RecipeCard(recipe, hindi, first, reasons.firstOrNull()) { section = it; selected = recipe }
    }
    selected?.let { recipe ->
        RecipeSheet(recipe, hindi, result, reasons, section, { section = it }, { selected = null })
    }
}

private fun MealRecipe.title(hi: Boolean) = if (hi) nameHi.ifBlank { name } else name
private fun MealRecipe.contents(hi: Boolean) = if (hi) ingredientsHi.ifEmpty { ingredients } else ingredients

@Composable
private fun RecipeCard(recipe: MealRecipe, hi: Boolean, featured: Boolean, reason: String?, open: (String) -> Unit) {
    Surface(onClick = { open("why") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        color = if (featured) Ink.SoftTeal else Color.White, contentColor = Ink.TextPrimary,
        border = BorderStroke(1.dp, if (featured) mintBorder else Ink.Border)) {
        Column(Modifier.padding(if (featured) 18.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(painterResource(recipe.presentation().second), null, Modifier.size(if (featured) 80.dp else 72.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (featured) Text(stringResource(R.string.studio_featured_meal).uppercase(),
                        color = darkTeal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(recipe.title(hi), fontSize = if (featured) 17.sp else 16.sp, lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold)
                    Text(recipe.contents(hi).take(3).joinToString(" · "), color = Ink.TextSecondary,
                        fontSize = 12.sp, lineHeight = 17.sp)
                }
                if (!featured) Text("›", color = Ink.TextSecondary, fontSize = 20.sp)
            }
            if (featured && reason != null) Text(stringResource(R.string.studio_meal_basis) + " · " + reason,
                fontSize = 13.sp, lineHeight = 21.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (tab in if (featured) listOf("prep", "why") else listOf("why", "prep")) {
                    val prep = tab == "prep"
                    val label = when {
                        prep -> R.string.studio_prep
                        featured -> R.string.studio_why
                        else -> R.string.studio_why_this
                    }
                    Button(onClick = { open(tab) }, modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                        shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(6.dp),
                        border = if (featured == prep) null else BorderStroke(1.dp, if (featured) mintBorder else Ink.Border),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                featured && prep -> Ink.PrimaryTeal
                                !featured && !prep -> Color(0xFFEFF7F5)
                                else -> Color.White
                            }, contentColor = if (!prep) darkTeal else if (featured) Color.White else Ink.TextPrimary)) {
                        Text(stringResource(label), textAlign = TextAlign.Center, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecipeSheet(recipe: MealRecipe, hi: Boolean, result: MealReply.Result, reasons: List<String>,
    section: String, select: (String) -> Unit, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = Color.White, contentColor = Ink.TextPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { Box(Modifier.padding(vertical = 10.dp).size(40.dp, 4.dp).background(Ink.Border, CircleShape)) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(recipe.title(hi), Modifier.weight(1f).semantics { heading() }, fontSize = 17.sp,
                fontWeight = FontWeight.Bold)
            IconButton(dismiss, colors = IconButtonDefaults.iconButtonColors(containerColor = cream)) {
                Icon(Icons.Filled.Close, stringResource(R.string.studio_close_details), tint = Ink.TextSecondary)
            }
        }
        HorizontalDivider(Modifier.padding(top = 12.dp), color = Ink.Border)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(painterResource(recipe.presentation().second), null, Modifier.size(80.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(stringResource(R.string.meal_date, result.options.measured),
                        stringResource(R.string.meal_source, result.options.source, result.options.version)).forEach {
                        Text(it, Modifier.fillMaxWidth().background(cream, RoundedCornerShape(12.dp)).padding(9.dp),
                            color = Ink.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
            StudioSegments(listOf("why" to R.string.studio_why, "prep" to R.string.studio_prep), section, select)
            key(section) {
                if (section == "prep") {
                    Text(stringResource(R.string.studio_ingredients), fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recipe.contents(hi).forEach { ingredient ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.padding(top = 7.dp).size(6.dp).background(Ink.PrimaryTeal, CircleShape))
                                Text(ingredient, color = Ink.TextSecondary, fontSize = 13.sp, lineHeight = 20.sp)
                            }
                        }
                    }
                    Text(stringResource(R.string.studio_steps), fontWeight = FontWeight.SemiBold)
                    val instructions = if (hi) recipe.stepsHi.ifBlank { recipe.steps } else recipe.steps
                    instructions.lines().filter { it.isNotBlank() }.forEachIndexed { index, line ->
                        Row(Modifier.fillMaxWidth().background(cream, RoundedCornerShape(12.dp)).padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text((index + 1).toString(), Modifier.background(Ink.SoftTeal, CircleShape)
                                .widthIn(min = 20.dp), textAlign = TextAlign.Center,
                                color = darkTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(line, color = Ink.TextSecondary, fontSize = 13.sp, lineHeight = 21.sp)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxWidth().background(Ink.SoftTeal, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.studio_meal_basis), color = darkTeal,
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (reasons.isEmpty()) Text(stringResource(R.string.studio_unavailable))
                        reasons.forEach { Text(it, fontSize = 13.sp, lineHeight = 21.sp) }
                    }
                    Surface(color = Color(0xFFF4F7F6), shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Ink.Border)) {
                        Text(stringResource(R.string.studio_selection_note), Modifier.padding(14.dp),
                            color = Ink.TextSecondary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }
            Text(stringResource(R.string.meal_reference), color = Ink.TextSecondary, fontSize = 12.sp)
            OutlinedButton(dismiss, Modifier.fillMaxWidth()) { Text(stringResource(R.string.studio_close_details)) }
        }
    }
}
