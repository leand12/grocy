package io.github.leand12.grocy.client.start

import androidx.compose.runtime.Composable
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.CategorySeed
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.suggested_bacon
import io.github.leand12.grocy.client.resources.suggested_bakery
import io.github.leand12.grocy.client.resources.suggested_beef
import io.github.leand12.grocy.client.resources.suggested_beer
import io.github.leand12.grocy.client.resources.suggested_berries
import io.github.leand12.grocy.client.resources.suggested_biscuits
import io.github.leand12.grocy.client.resources.suggested_bread
import io.github.leand12.grocy.client.resources.suggested_butcher
import io.github.leand12.grocy.client.resources.suggested_butter
import io.github.leand12.grocy.client.resources.suggested_canned
import io.github.leand12.grocy.client.resources.suggested_canned_fish
import io.github.leand12.grocy.client.resources.suggested_canned_fruit
import io.github.leand12.grocy.client.resources.suggested_canned_vegetables
import io.github.leand12.grocy.client.resources.suggested_cereals
import io.github.leand12.grocy.client.resources.suggested_cheese
import io.github.leand12.grocy.client.resources.suggested_chocolate
import io.github.leand12.grocy.client.resources.suggested_coffee_tea
import io.github.leand12.grocy.client.resources.suggested_condiments
import io.github.leand12.grocy.client.resources.suggested_dairy
import io.github.leand12.grocy.client.resources.suggested_dairy_desserts
import io.github.leand12.grocy.client.resources.suggested_deli
import io.github.leand12.grocy.client.resources.suggested_dried_legumes
import io.github.leand12.grocy.client.resources.suggested_drinks
import io.github.leand12.grocy.client.resources.suggested_eggs
import io.github.leand12.grocy.client.resources.suggested_fish
import io.github.leand12.grocy.client.resources.suggested_fishmonger
import io.github.leand12.grocy.client.resources.suggested_flour
import io.github.leand12.grocy.client.resources.suggested_fresh_cheese
import io.github.leand12.grocy.client.resources.suggested_fresh_herbs
import io.github.leand12.grocy.client.resources.suggested_fresh_pasta
import io.github.leand12.grocy.client.resources.suggested_frozen
import io.github.leand12.grocy.client.resources.suggested_frozen_fish
import io.github.leand12.grocy.client.resources.suggested_frozen_meals
import io.github.leand12.grocy.client.resources.suggested_frozen_meat
import io.github.leand12.grocy.client.resources.suggested_frozen_vegetables
import io.github.leand12.grocy.client.resources.suggested_fruit
import io.github.leand12.grocy.client.resources.suggested_grocery
import io.github.leand12.grocy.client.resources.suggested_ham
import io.github.leand12.grocy.client.resources.suggested_ice_cream
import io.github.leand12.grocy.client.resources.suggested_jam
import io.github.leand12.grocy.client.resources.suggested_juice
import io.github.leand12.grocy.client.resources.suggested_leafy
import io.github.leand12.grocy.client.resources.suggested_milk
import io.github.leand12.grocy.client.resources.suggested_minced_meat
import io.github.leand12.grocy.client.resources.suggested_mushrooms
import io.github.leand12.grocy.client.resources.suggested_nuts
import io.github.leand12.grocy.client.resources.suggested_oils
import io.github.leand12.grocy.client.resources.suggested_olives
import io.github.leand12.grocy.client.resources.suggested_other_meat
import io.github.leand12.grocy.client.resources.suggested_packaged_bread
import io.github.leand12.grocy.client.resources.suggested_pasta
import io.github.leand12.grocy.client.resources.suggested_pastries
import io.github.leand12.grocy.client.resources.suggested_plant_milk
import io.github.leand12.grocy.client.resources.suggested_pork
import io.github.leand12.grocy.client.resources.suggested_potatoes_onions
import io.github.leand12.grocy.client.resources.suggested_poultry
import io.github.leand12.grocy.client.resources.suggested_produce
import io.github.leand12.grocy.client.resources.suggested_ready_meals
import io.github.leand12.grocy.client.resources.suggested_ready_to_eat
import io.github.leand12.grocy.client.resources.suggested_rice
import io.github.leand12.grocy.client.resources.suggested_salt_cod
import io.github.leand12.grocy.client.resources.suggested_salty_snacks
import io.github.leand12.grocy.client.resources.suggested_sauces
import io.github.leand12.grocy.client.resources.suggested_sausages
import io.github.leand12.grocy.client.resources.suggested_seafood
import io.github.leand12.grocy.client.resources.suggested_smoked_fish
import io.github.leand12.grocy.client.resources.suggested_soups_salads
import io.github.leand12.grocy.client.resources.suggested_spices
import io.github.leand12.grocy.client.resources.suggested_spirits
import io.github.leand12.grocy.client.resources.suggested_stock
import io.github.leand12.grocy.client.resources.suggested_sugar
import io.github.leand12.grocy.client.resources.suggested_sweets
import io.github.leand12.grocy.client.resources.suggested_tofu
import io.github.leand12.grocy.client.resources.suggested_tomato
import io.github.leand12.grocy.client.resources.suggested_vegetables
import io.github.leand12.grocy.client.resources.suggested_water
import io.github.leand12.grocy.client.resources.suggested_wine
import io.github.leand12.grocy.client.resources.suggested_yogurt
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * As categorias sugeridas ao preparar a casa (docs/fluxos.md, As categorias sugeridas): as secções da loja,
 * pela ordem em que se percorre a loja. Uma regra que não vem herda da categoria de cima.
 */
@Composable
internal fun suggestedCategories(): List<CategorySeed> = listOf(
    category(
        Res.string.suggested_produce,
        due = listOf(ambient(7), fridge(10), freezer(240), opened(3)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = KG,
        children = listOf(
            category(Res.string.suggested_fruit),
            category(Res.string.suggested_berries, due = listOf(fridge(4), opened(1)), places = listOf(bought(Storage.FRIDGE))),
            category(Res.string.suggested_vegetables),
            category(Res.string.suggested_potatoes_onions, due = listOf(ambient(30), freezer(180))),
            category(Res.string.suggested_leafy, due = listOf(fridge(5), opened(2)), places = listOf(bought(Storage.FRIDGE))),
            category(Res.string.suggested_mushrooms, due = listOf(fridge(5), opened(2)), places = listOf(bought(Storage.FRIDGE))),
            category(Res.string.suggested_fresh_herbs, due = listOf(fridge(7)), places = listOf(bought(Storage.FRIDGE)), stockMode = PRESENCE),
        ),
    ),
    category(
        Res.string.suggested_bakery,
        due = listOf(ambient(3), freezer(90)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = PIECE,
        children = listOf(
            category(Res.string.suggested_bread),
            category(Res.string.suggested_packaged_bread, due = listOf(ambient(14), opened(5))),
            category(Res.string.suggested_pastries, due = listOf(fridge(4))),
        ),
    ),
    category(
        Res.string.suggested_butcher,
        due = listOf(fridge(2), freezer(180)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        unit = KG,
        children = listOf(
            category(Res.string.suggested_poultry, due = listOf(freezer(270))),
            category(Res.string.suggested_beef, due = listOf(fridge(3), freezer(270))),
            category(Res.string.suggested_pork, due = listOf(fridge(3))),
            category(Res.string.suggested_minced_meat, due = listOf(fridge(1), freezer(90))),
            category(Res.string.suggested_other_meat),
        ),
    ),
    category(
        Res.string.suggested_fishmonger,
        due = listOf(fridge(1), freezer(90)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        unit = KG,
        children = listOf(
            category(Res.string.suggested_fish),
            category(Res.string.suggested_seafood),
            category(Res.string.suggested_salt_cod, due = listOf(fridge(90), freezer(180)), dueKind = BEST_BEFORE),
            category(Res.string.suggested_smoked_fish, due = listOf(fridge(14), freezer(60), opened(3))),
        ),
    ),
    category(
        Res.string.suggested_deli,
        due = listOf(fridge(14), freezer(60), opened(5)),
        places = listOf(bought(Storage.FRIDGE)),
        unit = GRAM,
        children = listOf(
            category(Res.string.suggested_ham),
            category(Res.string.suggested_sausages, due = listOf(fridge(60), opened(21))),
            category(Res.string.suggested_bacon, due = listOf(opened(7))),
            category(Res.string.suggested_cheese, due = listOf(fridge(30), opened(14))),
            category(Res.string.suggested_fresh_cheese, due = listOf(fridge(7), opened(3)), dueKind = USE_BY),
        ),
    ),
    category(
        Res.string.suggested_dairy,
        due = listOf(fridge(10), opened(3)),
        places = listOf(bought(Storage.FRIDGE)),
        children = listOf(
            // O UHT é o caso mais comum; o leite fresco é uma exceção no produto.
            category(
                Res.string.suggested_milk,
                due = listOf(ambient(120), fridge(7)),
                places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
                unit = LITRE,
            ),
            category(
                Res.string.suggested_plant_milk,
                due = listOf(ambient(180), fridge(7), opened(5)),
                places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
                unit = LITRE,
            ),
            category(Res.string.suggested_yogurt, due = listOf(fridge(21), opened(2)), unit = PIECE),
            category(Res.string.suggested_butter, due = listOf(fridge(60), freezer(180), opened(30)), unit = GRAM),
            category(Res.string.suggested_dairy_desserts, due = listOf(fridge(14), opened(2)), unit = PIECE),
            category(Res.string.suggested_eggs, due = listOf(fridge(28)), unit = PIECE),
        ),
    ),
    category(
        Res.string.suggested_ready_to_eat,
        due = listOf(fridge(3), freezer(60), opened(2)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        children = listOf(
            category(Res.string.suggested_ready_meals),
            category(Res.string.suggested_soups_salads),
            category(Res.string.suggested_fresh_pasta, due = listOf(fridge(14), opened(3))),
            category(Res.string.suggested_tofu, due = listOf(fridge(30), opened(4)), unit = GRAM),
        ),
    ),
    category(
        Res.string.suggested_grocery,
        due = listOf(ambient(365), opened(90)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = KG,
        children = listOf(
            category(Res.string.suggested_rice),
            category(Res.string.suggested_pasta),
            category(Res.string.suggested_flour),
            category(Res.string.suggested_dried_legumes),
            category(Res.string.suggested_sugar, due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY))),
            category(Res.string.suggested_oils, due = listOf(opened(180)), unit = LITRE),
            category(Res.string.suggested_cereals, due = listOf(opened(60))),
            category(Res.string.suggested_nuts, due = listOf(opened(60)), unit = GRAM),
            category(Res.string.suggested_coffee_tea, unit = GRAM),
        ),
    ),
    category(
        Res.string.suggested_canned,
        due = listOf(ambient(730), opened(3)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        children = listOf(
            category(Res.string.suggested_canned_fish, due = listOf(ambient(1095), opened(2))),
            category(Res.string.suggested_tomato, due = listOf(opened(5))),
            category(Res.string.suggested_canned_vegetables),
            category(Res.string.suggested_canned_fruit, due = listOf(opened(5))),
            category(Res.string.suggested_olives, due = listOf(opened(30))),
        ),
    ),
    category(
        Res.string.suggested_sauces,
        due = listOf(ambient(365), opened(60)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        children = listOf(
            category(Res.string.suggested_condiments),
            // Ao contrário dos molhos, ficam onde estão depois de abertos.
            category(Res.string.suggested_stock, due = listOf(opened(180)), places = listOf(openedIn(null))),
            category(
                Res.string.suggested_spices,
                due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY)),
                places = listOf(openedIn(null)),
                stockMode = PRESENCE,
            ),
        ),
    ),
    category(
        Res.string.suggested_sweets,
        due = listOf(ambient(180), opened(30)),
        places = listOf(bought(Storage.AMBIENT)),
        children = listOf(
            category(Res.string.suggested_biscuits),
            category(Res.string.suggested_chocolate, due = listOf(opened(60))),
            category(Res.string.suggested_jam, places = listOf(openedIn(Storage.FRIDGE))),
            category(Res.string.suggested_salty_snacks, due = listOf(opened(7))),
        ),
    ),
    category(
        Res.string.suggested_drinks,
        due = listOf(ambient(365), opened(5)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        unit = LITRE,
        children = listOf(
            category(Res.string.suggested_water, due = listOf(opened(NO_EXPIRY)), places = listOf(openedIn(null))),
            category(Res.string.suggested_juice),
            category(Res.string.suggested_wine, due = listOf(ambient(NO_EXPIRY))),
            category(Res.string.suggested_beer, due = listOf(opened(1))),
            category(Res.string.suggested_spirits, due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY)), places = listOf(openedIn(null))),
        ),
    ),
    // No fim, porque são os últimos a entrar no carrinho. Os 2 dias no frigorífico são para o que se descongela.
    category(
        Res.string.suggested_frozen,
        due = listOf(fridge(2), freezer(180)),
        places = listOf(bought(Storage.FREEZER)),
        unit = KG,
        children = listOf(
            category(Res.string.suggested_frozen_vegetables, due = listOf(freezer(240))),
            category(Res.string.suggested_frozen_fish, due = listOf(fridge(1))),
            category(Res.string.suggested_frozen_meat),
            category(Res.string.suggested_frozen_meals),
            category(Res.string.suggested_ice_cream, due = listOf(freezer(90))),
        ),
    ),
)

@Composable
private fun category(
    name: StringResource,
    due: List<DueRuleInput> = emptyList(),
    places: List<Pair<String, String?>> = emptyList(),
    dueKind: String? = null,
    unit: String? = null,
    stockMode: String? = null,
    children: List<CategorySeed> = emptyList(),
) = CategorySeed(stringResource(name), due, places, dueKind, unit, stockMode, children)

/** Os dias a NULL querem dizer "sem validade", e não herdar: herdar é não trazer a regra. */
private val NO_EXPIRY: Int? = null

private fun ambient(days: Int?) = DueRuleInput(Storage.AMBIENT, days)
private fun fridge(days: Int?) = DueRuleInput(Storage.FRIDGE, days)
private fun freezer(days: Int?) = DueRuleInput(Storage.FREEZER, days)
private fun opened(days: Int?) = DueRuleInput(LotEvent.OPEN, days)

/** Onde se guarda ao comprar: o primeiro sítio desse tipo. */
private fun bought(storage: String) = LotEvent.PURCHASE to storage

/** Para onde vai depois de aberto; NULL fica onde está. */
private fun openedIn(storage: String?) = LotEvent.OPEN to storage

private const val USE_BY = "use_by"
private const val BEST_BEFORE = "best_before"
private const val PRESENCE = "presence"

// Os códigos das unidades do sistema (V2__unidades_do_sistema.sql).
private const val GRAM = "g"
private const val KG = "kg"
private const val LITRE = "l"
private const val PIECE = "pc"
