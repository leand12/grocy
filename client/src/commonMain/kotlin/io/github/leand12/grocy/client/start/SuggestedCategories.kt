package io.github.leand12.grocy.client.start

import androidx.compose.runtime.Composable
import io.github.leand12.grocy.catalog.BasicFood
import io.github.leand12.grocy.catalog.Profiles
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
import io.github.leand12.grocy.client.resources.suggested_alcohol
import io.github.leand12.grocy.client.resources.suggested_bakery
import io.github.leand12.grocy.client.resources.suggested_beef
import io.github.leand12.grocy.client.resources.suggested_biscuits
import io.github.leand12.grocy.client.resources.suggested_bread
import io.github.leand12.grocy.client.resources.suggested_breakfast_cereals
import io.github.leand12.grocy.client.resources.suggested_butcher
import io.github.leand12.grocy.client.resources.suggested_canned
import io.github.leand12.grocy.client.resources.suggested_cereals
import io.github.leand12.grocy.client.resources.suggested_cheese
import io.github.leand12.grocy.client.resources.suggested_coffee_tea
import io.github.leand12.grocy.client.resources.suggested_dairy
import io.github.leand12.grocy.client.resources.suggested_deli
import io.github.leand12.grocy.client.resources.suggested_drinks
import io.github.leand12.grocy.client.resources.suggested_fish
import io.github.leand12.grocy.client.resources.suggested_fishmonger
import io.github.leand12.grocy.client.resources.suggested_fresh_herbs
import io.github.leand12.grocy.client.resources.suggested_fresh_pasta
import io.github.leand12.grocy.client.resources.suggested_frozen
import io.github.leand12.grocy.client.resources.suggested_fruit
import io.github.leand12.grocy.client.resources.suggested_meals
import io.github.leand12.grocy.client.resources.suggested_milk_cream
import io.github.leand12.grocy.client.resources.suggested_mushrooms
import io.github.leand12.grocy.client.resources.suggested_nuts_seeds
import io.github.leand12.grocy.client.resources.suggested_oils
import io.github.leand12.grocy.client.resources.suggested_olives
import io.github.leand12.grocy.client.resources.suggested_pastry
import io.github.leand12.grocy.client.resources.suggested_pork
import io.github.leand12.grocy.client.resources.suggested_poultry
import io.github.leand12.grocy.client.resources.suggested_produce
import io.github.leand12.grocy.client.resources.suggested_pulses
import io.github.leand12.grocy.client.resources.suggested_ready_meals
import io.github.leand12.grocy.client.resources.suggested_salty_snacks
import io.github.leand12.grocy.client.resources.suggested_sauces
import io.github.leand12.grocy.client.resources.suggested_sausages
import io.github.leand12.grocy.client.resources.suggested_seafood
import io.github.leand12.grocy.client.resources.suggested_spices
import io.github.leand12.grocy.client.resources.suggested_sugar
import io.github.leand12.grocy.client.resources.suggested_sweets
import io.github.leand12.grocy.client.resources.suggested_vegetables
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * As secções da loja, pela ordem em que se percorrem. Cada categoria só sugere um perfil para
 * produtos novos. Os lembretes, quando há uma estimativa útil, ficam no próprio produto.
 * Os valores originais e as fontes estão em BasicFood e docs/conservacao.md.
 */
@Composable
internal fun suggestedCategories(): List<CategorySeed> = listOf(
    category(
        Res.string.suggested_produce,
        Profiles.WHOLE,
        unit = KG,
        children = listOf(
            category(
                Res.string.suggested_fruit,
                products = listOf(
                    product(Res.string.basic_lemon, BasicFood.LEMON, KG, perPiece = "100"),
                    product(Res.string.basic_apple, BasicFood.APPLE, KG, perPiece = "180"),
                    product(Res.string.basic_banana, BasicFood.BANANA, KG, perPiece = "150"),
                    product(Res.string.basic_orange, BasicFood.ORANGE, KG, perPiece = "200"),
                ),
            ),
            category(
                Res.string.suggested_vegetables,
                products = listOf(
                    product(Res.string.basic_tomato, BasicFood.TOMATO, KG, perPiece = "120"),
                    product(Res.string.basic_potato, BasicFood.POTATO, KG, perPiece = "150"),
                    product(Res.string.basic_onion, BasicFood.ONION, KG, perPiece = "150"),
                    product(Res.string.basic_garlic, BasicFood.GARLIC, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_carrot, BasicFood.CARROT, KG, perPiece = "80"),
                    product(Res.string.basic_lettuce, BasicFood.LETTUCE, PIECE),
                ),
            ),
            category(
                Res.string.suggested_fresh_herbs,
                Profiles.PRODUCE,
                stockMode = PRESENCE,
                products = listOf(
                    product(Res.string.basic_parsley, BasicFood.PARSLEY, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_coriander, BasicFood.CORIANDER, GRAM, stockMode = PRESENCE),
                ),
            ),
            category(
                Res.string.suggested_mushrooms,
                Profiles.PRODUCE,
                unit = GRAM,
                products = listOf(product(Res.string.basic_mushrooms, BasicFood.MUSHROOMS, GRAM)),
            ),
        ),
    ),
    category(
        Res.string.suggested_bakery,
        Profiles.PANTRY,
        unit = PIECE,
        children = listOf(
            category(
                Res.string.suggested_bread,
                products = listOf(
                    // Qualidade após congelação em casa a −18 °C. FSA, How to chill, freeze and defrost food safely, §2 (cerca de três meses).
                    product(Res.string.basic_bread, BasicFood.BREAD, PIECE),
                    product(Res.string.basic_sliced_bread, BasicFood.SLICED_BREAD, PIECE),
                ),
            ),
            category(Res.string.suggested_pastry, Profiles.MANUAL),
        ),
    ),
    category(
        Res.string.suggested_butcher,
        Profiles.COUNTER,
        unit = KG,
        // ASAE, Carne picada e preparados de carne. Avisar logo na compra, pois o frigorífico pode ultrapassar 2 °C.
        // Os 60 dias a −18 °C servem para planear o uso do que foi congelado em casa.
        products = listOf(product(Res.string.basic_minced_meat, BasicFood.MINCED_MEAT, KG)),
        children = listOf(
            category(Res.string.suggested_poultry),
            category(Res.string.suggested_beef),
            category(Res.string.suggested_pork),
        ),
    ),
    category(
        Res.string.suggested_fishmonger,
        Profiles.COUNTER,
        unit = KG,
        children = listOf(
            // O nome genérico não diz se o bacalhau é salgado seco, demolhado ou congelado.
            category(Res.string.suggested_fish, products = listOf(product(Res.string.basic_salt_cod, BasicFood.SALT_COD, KG))),
            category(Res.string.suggested_seafood),
        ),
    ),
    category(
        Res.string.suggested_deli,
        Profiles.CHILLED,
        unit = GRAM,
        products = listOf(product(Res.string.basic_ham, BasicFood.HAM, GRAM)),
        children = listOf(category(Res.string.suggested_sausages, Profiles.MANUAL)),
    ),
    category(
        Res.string.suggested_dairy,
        Profiles.CHILLED,
        products = listOf(
            product(Res.string.basic_eggs, BasicFood.EGGS, PIECE),
            product(Res.string.basic_yogurt, BasicFood.YOGURT, PIECE),
            product(Res.string.basic_butter, BasicFood.BUTTER, GRAM),
        ),
        children = listOf(
            category(Res.string.suggested_cheese, unit = GRAM),
            category(
                Res.string.suggested_milk_cream,
                unit = LITRE,
                // Só os dois básicos são UHT. A categoria também recebe leite e natas frescos.
                products = listOf(
                    product(Res.string.basic_milk, BasicFood.MILK, LITRE),
                    product(Res.string.basic_cream, BasicFood.CREAM, MILLILITRE),
                ),
            ),
        ),
    ),
    category(
        Res.string.suggested_meals,
        Profiles.CHILLED,
        children = listOf(
            category(Res.string.suggested_fresh_pasta),
            category(Res.string.suggested_ready_meals),
        ),
    ),
    category(
        Res.string.suggested_cereals,
        Profiles.PANTRY,
        unit = KG,
        products = listOf(
            product(Res.string.basic_rice, BasicFood.RICE, KG),
            product(Res.string.basic_pasta, BasicFood.PASTA, KG),
            product(Res.string.basic_flour, BasicFood.FLOUR, KG),
        ),
        children = listOf(
            category(
                Res.string.suggested_pulses,
                // Os secos. Os cozidos são outros produtos, porque 100 g de seco não são 100 g de cozido.
                products = listOf(product(Res.string.basic_chickpeas, BasicFood.CHICKPEAS, KG), product(Res.string.basic_beans, BasicFood.BEANS, KG)),
            ),
            category(Res.string.suggested_breakfast_cereals, unit = GRAM),
            category(Res.string.suggested_nuts_seeds, unit = GRAM),
        ),
    ),
    category(
        Res.string.suggested_oils,
        Profiles.PANTRY,
        unit = LITRE,
        products = listOf(product(Res.string.basic_olive_oil, BasicFood.OLIVE_OIL, LITRE), product(Res.string.basic_oil, BasicFood.OIL, LITRE), product(Res.string.basic_vinegar, BasicFood.VINEGAR, LITRE)),
    ),
    category(
        Res.string.suggested_canned,
        Profiles.AFTER_OPEN,
        children = listOf(category(Res.string.suggested_olives)),
    ),
    category(
        Res.string.suggested_sauces,
        Profiles.MANUAL,
        children = listOf(
            category(
                Res.string.suggested_spices,
                Profiles.PANTRY,
                stockMode = PRESENCE,
                products = listOf(
                    product(Res.string.basic_salt, BasicFood.SALT, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_pepper, BasicFood.PEPPER, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_bay_leaf, BasicFood.BAY_LEAF, GRAM, stockMode = PRESENCE),
                    product(Res.string.basic_paprika, BasicFood.PAPRIKA, GRAM, stockMode = PRESENCE),
                ),
            ),
        ),
    ),
    category(
        Res.string.suggested_sweets,
        Profiles.PANTRY,
        children = listOf(
            category(Res.string.suggested_biscuits),
            category(Res.string.suggested_salty_snacks),
            category(Res.string.suggested_sugar, products = listOf(product(Res.string.basic_sugar, BasicFood.SUGAR, KG))),
        ),
    ),
    category(
        Res.string.suggested_drinks,
        Profiles.AFTER_OPEN,
        unit = LITRE,
        products = listOf(product(Res.string.basic_water, BasicFood.WATER, LITRE)),
        children = listOf(
            category(Res.string.suggested_coffee_tea, Profiles.PANTRY, unit = GRAM, products = listOf(product(Res.string.basic_coffee, BasicFood.COFFEE, GRAM))),
            category(Res.string.suggested_alcohol, Profiles.MANUAL),
        ),
    ),
    category(Res.string.suggested_frozen, Profiles.FROZEN, unit = KG),
)

@Composable
private fun category(
    name: StringResource,
    profile: String? = null,
    unit: String? = null,
    stockMode: String? = null,
    products: List<ProductSeed> = emptyList(),
    children: List<CategorySeed> = emptyList(),
) = CategorySeed(stringResource(name), profileKey = profile, displayUnit = unit, stockMode = stockMode, products = products, children = children)

@Composable
private fun product(
    name: StringResource,
    food: BasicFood,
    unit: String,
    stockMode: String = "quantity",
    perPiece: String? = null,
) = ProductSeed(
    stringResource(name),
    unit,
    stockMode,
    profileKey = food.profileKey,
    basicKey = food.key,
    perPiece = perPiece,
)

private const val PRESENCE = "presence"

// Os códigos das unidades do sistema (V2__unidades_do_sistema.sql).
private const val GRAM = "g"
private const val KG = "kg"
private const val LITRE = "l"
private const val MILLILITRE = "ml"
private const val PIECE = "pc"
