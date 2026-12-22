package io.github.leand12.grocy.client.start

import androidx.compose.runtime.Composable
import io.github.leand12.grocy.catalog.DueRuleInput
import io.github.leand12.grocy.catalog.LotEvent
import io.github.leand12.grocy.catalog.Storage
import io.github.leand12.grocy.client.data.CategorySeed
import io.github.leand12.grocy.client.data.ProductSeed
import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.basic_apple
import io.github.leand12.grocy.client.resources.basic_banana
import io.github.leand12.grocy.client.resources.basic_bay_leaf
import io.github.leand12.grocy.client.resources.basic_beans
import io.github.leand12.grocy.client.resources.basic_bread
import io.github.leand12.grocy.client.resources.basic_butter
import io.github.leand12.grocy.client.resources.basic_carrot
import io.github.leand12.grocy.client.resources.basic_chickpeas
import io.github.leand12.grocy.client.resources.basic_coffee
import io.github.leand12.grocy.client.resources.basic_coriander
import io.github.leand12.grocy.client.resources.basic_cream
import io.github.leand12.grocy.client.resources.basic_eggs
import io.github.leand12.grocy.client.resources.basic_flour
import io.github.leand12.grocy.client.resources.basic_garlic
import io.github.leand12.grocy.client.resources.basic_ham
import io.github.leand12.grocy.client.resources.basic_lemon
import io.github.leand12.grocy.client.resources.basic_lettuce
import io.github.leand12.grocy.client.resources.basic_milk
import io.github.leand12.grocy.client.resources.basic_minced_meat
import io.github.leand12.grocy.client.resources.basic_mushrooms
import io.github.leand12.grocy.client.resources.basic_oil
import io.github.leand12.grocy.client.resources.basic_olive_oil
import io.github.leand12.grocy.client.resources.basic_onion
import io.github.leand12.grocy.client.resources.basic_orange
import io.github.leand12.grocy.client.resources.basic_paprika
import io.github.leand12.grocy.client.resources.basic_parsley
import io.github.leand12.grocy.client.resources.basic_pasta
import io.github.leand12.grocy.client.resources.basic_pepper
import io.github.leand12.grocy.client.resources.basic_potato
import io.github.leand12.grocy.client.resources.basic_rice
import io.github.leand12.grocy.client.resources.basic_salt
import io.github.leand12.grocy.client.resources.basic_salt_cod
import io.github.leand12.grocy.client.resources.basic_sliced_bread
import io.github.leand12.grocy.client.resources.basic_sugar
import io.github.leand12.grocy.client.resources.basic_tomato
import io.github.leand12.grocy.client.resources.basic_vinegar
import io.github.leand12.grocy.client.resources.basic_water
import io.github.leand12.grocy.client.resources.basic_yogurt
import io.github.leand12.grocy.client.resources.suggested_bakery
import io.github.leand12.grocy.client.resources.suggested_berries
import io.github.leand12.grocy.client.resources.suggested_bulbs_tubers
import io.github.leand12.grocy.client.resources.suggested_butcher
import io.github.leand12.grocy.client.resources.suggested_canned
import io.github.leand12.grocy.client.resources.suggested_cereals
import io.github.leand12.grocy.client.resources.suggested_coffee_tea
import io.github.leand12.grocy.client.resources.suggested_cured_cheese
import io.github.leand12.grocy.client.resources.suggested_dairy
import io.github.leand12.grocy.client.resources.suggested_deli
import io.github.leand12.grocy.client.resources.suggested_drinks
import io.github.leand12.grocy.client.resources.suggested_fishmonger
import io.github.leand12.grocy.client.resources.suggested_fresh_cheese
import io.github.leand12.grocy.client.resources.suggested_fresh_herbs
import io.github.leand12.grocy.client.resources.suggested_fresh_meals
import io.github.leand12.grocy.client.resources.suggested_fresh_pasta
import io.github.leand12.grocy.client.resources.suggested_frozen
import io.github.leand12.grocy.client.resources.suggested_greens
import io.github.leand12.grocy.client.resources.suggested_oils
import io.github.leand12.grocy.client.resources.suggested_olives
import io.github.leand12.grocy.client.resources.suggested_packaged_bread
import io.github.leand12.grocy.client.resources.suggested_produce
import io.github.leand12.grocy.client.resources.suggested_roots
import io.github.leand12.grocy.client.resources.suggested_salty_snacks
import io.github.leand12.grocy.client.resources.suggested_sauces
import io.github.leand12.grocy.client.resources.suggested_sausages
import io.github.leand12.grocy.client.resources.suggested_spices
import io.github.leand12.grocy.client.resources.suggested_spirits
import io.github.leand12.grocy.client.resources.suggested_sugar
import io.github.leand12.grocy.client.resources.suggested_sweets
import io.github.leand12.grocy.client.resources.suggested_uht_milk
import io.github.leand12.grocy.client.resources.suggested_wine
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * As categorias sugeridas ao preparar a casa, com os produtos básicos de cada uma (docs/fluxos.md, As
 * categorias sugeridas e Os produtos básicos): as secções da loja, pela ordem em que se percorre a loja.
 * Uma regra que não vem herda da categoria de cima, e um produto só traz as exceções à sua categoria.
 */
@Composable
internal fun suggestedCategories(): List<CategorySeed> = listOf(
    category(
        Res.string.suggested_produce,
        due = listOf(ambient(7), fridge(10), freezer(240), opened(3)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = KG,
        products = listOf(
            product(Res.string.basic_tomato, KG, perPiece = "120"),
            product(Res.string.basic_lemon, KG, perPiece = "100"),
            product(Res.string.basic_apple, KG, perPiece = "180"),
            product(Res.string.basic_banana, KG, perPiece = "150"),
            product(Res.string.basic_orange, KG, perPiece = "200"),
            // Uma família (brancos, castanhos, shiitake) com as regras das verduras, mas que não é verdura.
            product(Res.string.basic_mushrooms, GRAM, due = listOf(fridge(5), opened(2)), places = listOf(bought(Storage.FRIDGE))),
        ),
        children = listOf(
            category(Res.string.suggested_berries, due = listOf(fridge(4), opened(1)), places = listOf(bought(Storage.FRIDGE))),
            category(
                Res.string.suggested_bulbs_tubers,
                due = listOf(ambient(30), freezer(180)),
                products = listOf(
                    product(Res.string.basic_potato, KG, perPiece = "150"),
                    product(Res.string.basic_onion, KG, perPiece = "150"),
                    // Usa-se quase todos os dias, em pouca quantidade, e ninguém conta dentes.
                    product(Res.string.basic_garlic, GRAM, stockMode = PRESENCE),
                ),
            ),
            category(
                Res.string.suggested_roots,
                due = listOf(fridge(21)),
                places = listOf(bought(Storage.FRIDGE)),
                products = listOf(product(Res.string.basic_carrot, KG, perPiece = "80")),
            ),
            category(
                Res.string.suggested_greens,
                due = listOf(fridge(5), opened(2)),
                places = listOf(bought(Storage.FRIDGE)),
                products = listOf(product(Res.string.basic_lettuce, PIECE)),
            ),
            category(
                Res.string.suggested_fresh_herbs,
                due = listOf(fridge(7)),
                places = listOf(bought(Storage.FRIDGE)),
                stockMode = PRESENCE,
                products = listOf(
                    product(Res.string.basic_parsley, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_coriander, GRAM, stockMode = PRESENCE),
                ),
            ),
        ),
    ),
    category(
        Res.string.suggested_bakery,
        due = listOf(ambient(3), freezer(90)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = PIECE,
        products = listOf(product(Res.string.basic_bread, PIECE)),
        children = listOf(
            category(
                Res.string.suggested_packaged_bread,
                due = listOf(ambient(14), opened(5)),
                products = listOf(product(Res.string.basic_sliced_bread, PIECE)),
            ),
        ),
    ),
    category(
        Res.string.suggested_butcher,
        due = listOf(fridge(2), freezer(180)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        unit = KG,
        products = listOf(product(Res.string.basic_minced_meat, KG, due = listOf(fridge(1), freezer(90)))),
    ),
    category(
        Res.string.suggested_fishmonger,
        due = listOf(fridge(1), freezer(90)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        unit = KG,
        products = listOf(product(Res.string.basic_salt_cod, KG, due = listOf(fridge(90), freezer(180)), dueKind = BEST_BEFORE)),
    ),
    category(
        Res.string.suggested_deli,
        due = listOf(fridge(14), freezer(60), opened(5)),
        places = listOf(bought(Storage.FRIDGE)),
        unit = GRAM,
        products = listOf(product(Res.string.basic_ham, GRAM)),
        children = listOf(category(Res.string.suggested_sausages, due = listOf(fridge(60), opened(21)))),
    ),
    // O leite pasteurizado e as natas frescas ficam na raiz, que os manda para o frigorífico.
    category(
        Res.string.suggested_dairy,
        due = listOf(fridge(10), opened(3)),
        places = listOf(bought(Storage.FRIDGE)),
        products = listOf(
            product(Res.string.basic_eggs, PIECE, due = listOf(fridge(28))),
            product(Res.string.basic_yogurt, PIECE, due = listOf(fridge(21), opened(2))),
            product(Res.string.basic_butter, GRAM, due = listOf(fridge(60), freezer(180), opened(30))),
        ),
        children = listOf(
            category(
                Res.string.suggested_uht_milk,
                due = listOf(ambient(120), fridge(7)),
                places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
                unit = LITRE,
                products = listOf(product(Res.string.basic_milk, LITRE), product(Res.string.basic_cream, MILLILITRE)),
            ),
            category(Res.string.suggested_cured_cheese, due = listOf(fridge(30), opened(14)), unit = GRAM),
            category(Res.string.suggested_fresh_cheese, due = listOf(fridge(7), opened(3)), dueKind = USE_BY, unit = GRAM),
        ),
    ),
    category(
        Res.string.suggested_fresh_meals,
        due = listOf(fridge(3), freezer(60), opened(2)),
        places = listOf(bought(Storage.FRIDGE)),
        dueKind = USE_BY,
        children = listOf(category(Res.string.suggested_fresh_pasta, due = listOf(fridge(14), opened(3)))),
    ),
    category(
        Res.string.suggested_cereals,
        due = listOf(ambient(365), opened(90)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = KG,
        products = listOf(
            product(Res.string.basic_rice, KG),
            product(Res.string.basic_pasta, KG),
            product(Res.string.basic_flour, KG),
            // Os secos: os cozidos são outros produtos, porque 100 g de seco não são 100 g de cozido.
            product(Res.string.basic_chickpeas, KG),
            product(Res.string.basic_beans, KG),
        ),
    ),
    category(
        Res.string.suggested_oils,
        due = listOf(ambient(365), opened(180)),
        places = listOf(bought(Storage.AMBIENT)),
        unit = LITRE,
        products = listOf(product(Res.string.basic_olive_oil, LITRE), product(Res.string.basic_oil, LITRE), product(Res.string.basic_vinegar, LITRE)),
    ),
    category(
        Res.string.suggested_canned,
        due = listOf(ambient(730), opened(3)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        children = listOf(category(Res.string.suggested_olives, due = listOf(opened(30)))),
    ),
    category(
        Res.string.suggested_sauces,
        due = listOf(ambient(365), opened(60)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        children = listOf(
            // Ao contrário dos molhos, ficam onde estão depois de abertos.
            category(
                Res.string.suggested_spices,
                due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY)),
                places = listOf(openedIn(null)),
                stockMode = PRESENCE,
                products = listOf(
                    product(Res.string.basic_salt, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_pepper, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_bay_leaf, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_paprika, GRAM, stockMode = PRESENCE),
                ),
            ),
        ),
    ),
    category(
        Res.string.suggested_sweets,
        due = listOf(ambient(180), opened(30)),
        places = listOf(bought(Storage.AMBIENT)),
        children = listOf(
            category(
                Res.string.suggested_sugar,
                due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY)),
                products = listOf(product(Res.string.basic_sugar, KG)),
            ),
            category(Res.string.suggested_salty_snacks, due = listOf(opened(7))),
        ),
    ),
    category(
        Res.string.suggested_drinks,
        due = listOf(ambient(365), opened(5)),
        places = listOf(bought(Storage.AMBIENT), openedIn(Storage.FRIDGE)),
        unit = LITRE,
        products = listOf(product(Res.string.basic_water, LITRE, due = listOf(opened(NO_EXPIRY)), places = listOf(openedIn(null)))),
        children = listOf(
            // Ao contrário das outras bebidas, não vai para o frigorífico depois de aberto.
            category(
                Res.string.suggested_coffee_tea,
                due = listOf(opened(90)),
                places = listOf(openedIn(null)),
                unit = GRAM,
                products = listOf(product(Res.string.basic_coffee, GRAM)),
            ),
            category(Res.string.suggested_wine, due = listOf(ambient(NO_EXPIRY))),
            category(Res.string.suggested_spirits, due = listOf(ambient(NO_EXPIRY), opened(NO_EXPIRY)), places = listOf(openedIn(null))),
        ),
    ),
    // No fim, porque são os últimos a entrar no carrinho. Os 2 dias no frigorífico são para o que se descongela.
    category(
        Res.string.suggested_frozen,
        due = listOf(fridge(2), freezer(180)),
        places = listOf(bought(Storage.FREEZER)),
        unit = KG,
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
    products: List<ProductSeed> = emptyList(),
    children: List<CategorySeed> = emptyList(),
) = CategorySeed(stringResource(name), due, places, dueKind, unit, stockMode, products, children)

@Composable
private fun product(
    name: StringResource,
    unit: String,
    stockMode: String = QUANTITY,
    due: List<DueRuleInput> = emptyList(),
    places: List<Pair<String, String?>> = emptyList(),
    dueKind: String? = null,
    perPiece: String? = null,
) = ProductSeed(stringResource(name), unit, stockMode, dueKind, due, places, perPiece)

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
private const val QUANTITY = "quantity"
private const val PRESENCE = "presence"

// Os códigos das unidades do sistema (V2__unidades_do_sistema.sql).
private const val GRAM = "g"
private const val KG = "kg"
private const val MILLILITRE = "ml"
private const val LITRE = "l"
private const val PIECE = "pc"
