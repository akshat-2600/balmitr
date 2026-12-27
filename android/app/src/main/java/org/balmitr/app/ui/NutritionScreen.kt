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
import kotlinx.coroutines.launch
import org.balmitr.app.data.MealReply
import org.balmitr.app.data.MealRequest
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
    val account by model.state.collectAsState()
    var attempt by remember { mutableIntStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    var explain by rememberSaveable { mutableStateOf(false) }
    var status by remember(child, centre, attempt) { mutableStateOf<MealReply>(MealReply.Loading) }
    val actions = rememberCoroutineScope()
    LaunchedEffect(child, centre, attempt) {
        status = model.guidance(child, MealRequest.Options)
    }
    val showDetails = details && status == MealReply.Unavailable
    NutritionPage(stringResource(if (showDetails) R.string.food_meal_detail else R.string.food_meals),
        { if (showDetails) details = false else back() }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(child.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(centre.name, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ConnectionNotice()
            when (val reply = status) {
                MealReply.Loading -> LoadingState()
                MealReply.Denied, MealReply.Expired -> Text(stringResource(R.string.food_denied))
                MealReply.Failed -> ErrorState(stringResource(R.string.food_failed)) { attempt++ }
                MealReply.Changed -> ErrorState(stringResource(R.string.meal_changed)) { attempt++ }
                is MealReply.Options -> if (account.scope?.role !in setOf("aww", "admin")) {
                    Text(stringResource(R.string.meal_read_only))
                } else MealPreferences(reply) { request ->
                    status = MealReply.Loading
                    actions.launch { status = model.guidance(child, request) }
                }
                is MealReply.Result -> MealResults(reply, { attempt++ }) { rating ->
                    model.guidance(child, MealRequest.Rate(reply.receipt, rating))
                }
                MealReply.Rated -> Text(stringResource(R.string.meal_thanks))
                MealReply.Unavailable -> NutritionCard {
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
internal fun MealPreferences(options: MealReply.Options, submit: (MealRequest.Generate) -> Unit) {
    var diet by remember(options) { mutableStateOf("") }
    var exclusions by remember(options) { mutableStateOf(emptySet<String>()) }
    var confirmed by remember(options, diet, exclusions) { mutableStateOf(false) }
    NutritionCard {
        MethodLabel(stringResource(R.string.food_method))
        Text(stringResource(R.string.meal_date, options.measured))
        Text(stringResource(R.string.meal_diet), fontWeight = FontWeight.Bold)
        listOf("veg" to R.string.food_vegetarian, "egg" to R.string.meal_allow_egg,
            "nonveg" to R.string.meal_allow_all).forEach { (id, label) ->
            FilterChip(selected = diet == id, onClick = { diet = id }, label = { Text(stringResource(label)) })
        }
        Text(stringResource(R.string.meal_allergies), fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.meal_check))
        options.allergens.forEach { allergen ->
            FilterChip(selected = allergen in exclusions, onClick = {
                exclusions = if (allergen in exclusions) exclusions - allergen else exclusions + allergen
            }, label = { Text(allergen) })
        }
        FilterChip(selected = confirmed, onClick = { confirmed = !confirmed },
            label = { Text(if (exclusions.isEmpty()) stringResource(R.string.meal_none)
                else stringResource(R.string.meal_confirm, exclusions.joinToString())) })
        Button(enabled = confirmed && diet.isNotEmpty(), onClick = {
            submit(MealRequest.Generate(options.context, diet, exclusions))
        }) { Text(stringResource(R.string.food_view)) }
    }
}

@Composable
internal fun MealResults(result: MealReply.Result, reload: () -> Unit, rate: suspend (Boolean) -> MealReply) {
    val actions = rememberCoroutineScope()
    var feedback by remember(result) { mutableStateOf<MealReply?>(null) }
    when (feedback) {
        MealReply.Denied, MealReply.Expired -> { Text(stringResource(R.string.food_denied)); return }
        MealReply.Changed, MealReply.Unavailable -> { ErrorState(stringResource(R.string.meal_changed), reload); return }
        else -> Unit
    }
    MethodLabel(stringResource(R.string.food_method))
    Text(stringResource(R.string.meal_date, result.options.measured))
    Text(stringResource(R.string.meal_source, result.options.source, result.options.version))
    Text(stringResource(R.string.meal_reference))
    if (result.missing.isNotEmpty()) Text(stringResource(R.string.meal_missing, result.missing.joinToString()))
    val hindi = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "hi"
    result.picks.groupBy { it.slot }.forEach { (slot, picks) ->
        NutritionCard {
            Text(groupTitle(slot), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            picks.forEach { pick ->
                Text(if (hindi) pick.nameHi.ifBlank { pick.name } else pick.name, fontWeight = FontWeight.Bold)
                val portion = if (hindi) pick.portionHi else pick.portion
                if (portion.isNotBlank()) Text(portion)
                if (pick.note.isNotBlank()) Text(pick.note)
                if (pick.reasons.isNotEmpty()) Text(pick.reasons.joinToString(" · "))
            }
        }
    }
    if (result.recipes.isEmpty()) Text(stringResource(R.string.food_no_recipe))
    result.recipes.forEach { recipe ->
        NutritionCard(tinted = true) {
            Text(if (hindi) recipe.nameHi.ifBlank { recipe.name } else recipe.name, style = MaterialTheme.typography.titleLarge)
            val ingredients = if (hindi) recipe.ingredientsHi.ifEmpty { recipe.ingredients } else recipe.ingredients
            ingredients.forEach { Text(it) }
            Text(if (hindi) recipe.stepsHi.ifBlank { recipe.steps } else recipe.steps)
        }
    }
    when (feedback) {
        MealReply.Rated -> Text(stringResource(R.string.meal_thanks))
        MealReply.Loading -> LoadingState()
        else -> {
            Text(stringResource(R.string.meal_question))
            if (feedback == MealReply.Failed) Text(stringResource(R.string.meal_unsent))
            listOf(true to R.string.meal_yes, false to R.string.meal_no).forEach { (answer, label) ->
                OutlinedButton(onClick = {
                    feedback = MealReply.Loading
                    actions.launch { feedback = rate(answer) }
                }) { Text(stringResource(label)) }
            }
        }
    }
    TextButton(onClick = reload, enabled = feedback != MealReply.Loading) { Text(stringResource(R.string.meal_reset)) }
}

@Composable
private fun groupTitle(group: String): String = when (group) {
    "" -> stringResource(R.string.food_all)
    "cereal_millet", "grain" -> stringResource(R.string.food_grains)
    "pulse_legume", "pulse" -> stringResource(R.string.food_pulses)
    "milk_dairy" -> stringResource(R.string.w11_dairy)
    "egg" -> stringResource(R.string.w11_egg)
    "vegetable_green_leafy", "vegetable_other", "vegetable" -> stringResource(R.string.w11_vegetable)
    "fruit" -> stringResource(R.string.w11_fruit)
    "nuts_oilseed" -> stringResource(R.string.w11_nuts)
    "fat_oil" -> stringResource(R.string.w11_oil)
    "energy_boost" -> stringResource(R.string.w11_energy)
    "protein" -> stringResource(R.string.w11_protein)
    "staple" -> stringResource(R.string.w11_staple)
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
                ConnectionNotice()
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
