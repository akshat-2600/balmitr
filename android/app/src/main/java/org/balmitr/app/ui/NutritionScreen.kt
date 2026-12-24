package org.balmitr.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.balmitr.app.R
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.local.FoodItemEntity
import org.balmitr.app.data.local.FoodNutrientEntity
import org.balmitr.app.ui.components.BalMitrLabeledField
import org.balmitr.app.ui.components.ErrorState
import org.balmitr.app.ui.components.LoadingState
import org.balmitr.app.ui.theme.BalMitrTheme
import org.json.JSONArray
import java.text.DateFormat
import java.util.Date

internal enum class Guidance { LOADING, UNAVAILABLE, DENIED, FAILED }

internal fun guidanceFor(code: Int) = when (code) {
    401, 403, 404 -> Guidance.DENIED
    503, in 200..299 -> Guidance.UNAVAILABLE // No supported success schema yet.
    else -> Guidance.FAILED
}

internal fun canRequestMeal(child: ChildEntity, centreId: String) =
    child.centreServerId == centreId && child.deletedAt == null &&
        child.consentStatus == "recorded" && !child.serverId.isNullOrBlank()

internal fun matchingFoods(rows: List<FoodItemEntity>, query: String, group: String): List<FoodItemEntity> {
    val term = query.trim()
    return rows.filter {
        it.reviewed && (group.isEmpty() || group == it.groupName) &&
            (it.nameEn.contains(term, ignoreCase = true) || it.nameHi.contains(term))
    }
}

@Composable
private fun NutritionPage(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = back)
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.design_back))
                }
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun NutritionCard(tinted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = if (tinted) colors.primaryContainer else colors.surface,
        contentColor = colors.onSurface,
        border = if (tinted) null else BorderStroke(1.dp, colors.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun MethodLabel(text: String) {
    Surface(shape = CircleShape, color = Color(0xFFE4EFF8), contentColor = Color(0xFF205F89)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun DietPanel(child: ChildEntity, centreId: String, suggestions: () -> Unit, catalogue: () -> Unit) {
    val enabled = canRequestMeal(child, centreId)
    NutritionCard(tinted = true) {
        MethodLabel(stringResource(R.string.food_method))
        Text(stringResource(R.string.food_meals), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(when {
            child.serverId.isNullOrBlank() -> R.string.week5_child_pending
            !enabled -> R.string.food_consent
            else -> R.string.food_intro
        }), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = suggestions, enabled = enabled) { Text(stringResource(R.string.food_view)) }
    }
    TextButton(onClick = catalogue) { Text(stringResource(R.string.food_explore)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MealScreen(model: ChildViewModel, child: ChildEntity, centre: CentreAccess, back: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    var explain by rememberSaveable { mutableStateOf(false) }
    var status by remember(child, centre, attempt) { mutableStateOf(Guidance.LOADING) }
    LaunchedEffect(child, centre, attempt) {
        status = model.guidance(child)
    }
    val showDetails = details && status == Guidance.UNAVAILABLE
    NutritionPage(stringResource(if (showDetails) R.string.food_meal_detail else R.string.food_meals),
        { if (showDetails) details = false else back() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(child.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(centre.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (status) {
                Guidance.LOADING -> LoadingState()
                Guidance.DENIED -> Text(stringResource(R.string.food_denied))
                Guidance.FAILED -> ErrorState(stringResource(R.string.food_failed)) { attempt++ }
                Guidance.UNAVAILABLE -> NutritionCard {
                    MethodLabel(stringResource(if (showDetails) R.string.food_method else R.string.food_pending))
                    Text(stringResource(if (showDetails) R.string.food_no_recipe else R.string.food_no_meal),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(if (showDetails) R.string.food_limits else R.string.food_intro))
                    FilledTonalButton(onClick = { if (showDetails) explain = true else details = true }) {
                        Text(stringResource(if (showDetails) R.string.food_why else R.string.food_view_details))
                    }
                    if (showDetails) {
                        Text(stringResource(R.string.food_feedback), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
        }
    }
    if (explain && showDetails) ModalBottomSheet(onDismissRequest = { explain = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.food_why), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.food_explanation))
            FilledTonalButton(onClick = { explain = false }) { Text(stringResource(R.string.food_close)) }
        }
    }
}

@Composable
private fun groupTitle(group: String): String = when (group) {
    "" -> stringResource(R.string.food_all)
    "cereal_millet", "grain" -> stringResource(R.string.food_grains)
    "pulse_legume", "pulse" -> stringResource(R.string.food_pulses)
    else -> group.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
internal fun FoodCatalogueScreen(model: ChildViewModel, state: ChildScreenState, back: () -> Unit) {
    val snapshot = state.catalogue
    val rows = snapshot?.items.orEmpty()
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val current = rows.firstOrNull { it.reviewed && it.foodId == selected }
    if (current != null) {
        key(current.foodId, current.catalogueVersion) {
            FoodDetails(model, current) { selected = null }
        }
        return
    }
    val groups = remember(rows) { listOf("") + rows.filter { it.reviewed }.map { it.groupName }.distinct().sorted() }
    val active = group.takeIf { it in groups }.orEmpty()
    val matches = remember(rows, query, active) { matchingFoods(rows, query, active) }
    NutritionPage(stringResource(R.string.food_catalogue_title), back) {
        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                BalMitrLabeledField(query, { query = it.take(100) }, stringResource(R.string.food_search),
                    stringResource(R.string.food_hint))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { category ->
                        FilterChip(selected = active == category, onClick = { group = category },
                            label = { Text(groupTitle(category)) }, shape = CircleShape,
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer))
                    }
                }
            }
            item {
                if (snapshot != null) Text(stringResource(R.string.food_cached,
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(snapshot.fetchedAt))),
                    style = MaterialTheme.typography.bodySmall)
                when (state.foodCacheStatus) {
                    "loading", "not_loaded" -> LoadingState()
                    "unavailable" -> ErrorState(stringResource(R.string.food_failed), model::refreshFoods)
                    else -> TextButton(onClick = model::refreshFoods) { Text(stringResource(R.string.food_refresh)) }
                }
            }
            if (snapshot != null && matches.isEmpty()) item {
                NutritionCard {
                    Text(stringResource(if (rows.isEmpty()) R.string.food_empty else R.string.food_no_matches))
                    if (rows.isNotEmpty()) TextButton(onClick = { query = ""; group = "" }) {
                        Text(stringResource(R.string.food_reset))
                    }
                }
            }
            items(matches, key = { it.foodId }) { food ->
                FoodCard(food) { selected = food.foodId }
            }
        }
    }
}

@Composable
private fun FoodCard(food: FoodItemEntity, open: () -> Unit) {
    OutlinedCard(onClick = open, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(food.nameEn, fontWeight = FontWeight.Bold)
            if (food.nameHi.isNotBlank()) Text(food.nameHi)
            Text(groupTitle(food.groupName), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FoodDetails(model: ChildViewModel, food: FoodItemEntity, back: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember(attempt) { mutableStateOf(false) }
    var nutrients by remember(attempt) { mutableStateOf<List<FoodNutrientEntity>?>(null) }
    LaunchedEffect(food.foodId, food.catalogueVersion, attempt) {
        try {
            nutrients = model.foodDetails(food.foodId, food.catalogueVersion)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val allergens = remember(food.allergensJson) {
        runCatching {
            val array = JSONArray(food.allergensJson)
            (0 until array.length()).joinToString(", ") { array.getString(it) }
        }.getOrDefault("")
    }
    NutritionPage(stringResource(R.string.food_details), back) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NutritionCard(tinted = true) {
                MethodLabel(groupTitle(food.groupName))
                Text(food.nameEn, style = MaterialTheme.typography.headlineMedium)
                if (food.nameHi.isNotBlank()) Text(food.nameHi)
                Text(stringResource(when (food.diet) {
                    "veg" -> R.string.food_vegetarian
                    "egg" -> R.string.food_egg
                    "nonveg" -> R.string.food_nonveg
                    else -> R.string.food_diet_unknown
                }))
                Text(if (allergens.isBlank()) stringResource(R.string.food_unknown)
                    else stringResource(R.string.food_allergens, allergens))
                if (food.formNote.isNotBlank()) Text(food.formNote)
            }
            NutritionCard {
                Text(stringResource(R.string.food_per100), style = MaterialTheme.typography.titleMedium)
                when {
                    failed -> ErrorState(stringResource(R.string.food_details_failed)) { attempt++ }
                    nutrients == null -> LoadingState()
                    nutrients.isNullOrEmpty() -> Text(stringResource(R.string.food_no_nutrients))
                    else -> nutrients.orEmpty().forEach { row ->
                        val label = when (row.nutrient) {
                            "energy_kcal_100g" -> R.string.food_energy
                            "protein_g_100g" -> R.string.food_protein
                            "iron_mg_100g" -> R.string.food_iron
                            "calcium_mg_100g" -> R.string.food_calcium
                            "vitamin_a_ug_100g" -> R.string.food_vitamin_a
                            else -> return@forEach
                        }
                        Text(stringResource(R.string.food_amount, stringResource(label), row.amountPer100g, row.unit))
                        Text(row.source, style = MaterialTheme.typography.bodySmall)
                    }
                }
                FilledTonalButton(onClick = back) { Text(stringResource(R.string.food_return)) }
            }
        }
    }
}

@Preview(widthDp = 320)
@Preview(widthDp = 412)
@Composable
private fun FoodCardPreview() {
    BalMitrTheme {
        FoodCard(FoodItemEntity("preview", "preview", "Rice", "चावल", "cereal_millet",
            "veg", 0, "[]", "[]", "low", "[]", "[]", "", false)) {}
    }
}
