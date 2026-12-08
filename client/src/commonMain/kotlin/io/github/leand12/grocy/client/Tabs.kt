package io.github.leand12.grocy.client

import io.github.leand12.grocy.client.resources.Res
import io.github.leand12.grocy.client.resources.ic_calendar_month
import io.github.leand12.grocy.client.resources.ic_calendar_month_fill1
import io.github.leand12.grocy.client.resources.ic_kitchen
import io.github.leand12.grocy.client.resources.ic_kitchen_fill1
import io.github.leand12.grocy.client.resources.ic_menu_book
import io.github.leand12.grocy.client.resources.ic_menu_book_fill1
import io.github.leand12.grocy.client.resources.ic_shopping_cart
import io.github.leand12.grocy.client.resources.ic_shopping_cart_fill1
import io.github.leand12.grocy.client.resources.ic_today
import io.github.leand12.grocy.client.resources.ic_today_fill1
import io.github.leand12.grocy.client.resources.tab_list
import io.github.leand12.grocy.client.resources.tab_pantry
import io.github.leand12.grocy.client.resources.tab_plan
import io.github.leand12.grocy.client.resources.tab_recipes
import io.github.leand12.grocy.client.resources.tab_today
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

// As rotas são objetos serializáveis: a navegação da androidx guarda-as e compara-as pelo tipo.
@Serializable data object TodayRoute
@Serializable data object PantryRoute
@Serializable data object ListRoute
@Serializable data object PlanRoute
@Serializable data object RecipesRoute
@Serializable data object SettingsRoute
@Serializable data object ArrivalRoute
@Serializable data object HistoryRoute

/** Os cinco separadores da barra de baixo (docs/fluxos.md, Navegação). O ícone cheio marca o separador atual. */
enum class Tab(val route: Any, val label: StringResource, val icon: DrawableResource, val selectedIcon: DrawableResource) {
    Today(TodayRoute, Res.string.tab_today, Res.drawable.ic_today, Res.drawable.ic_today_fill1),
    Pantry(PantryRoute, Res.string.tab_pantry, Res.drawable.ic_kitchen, Res.drawable.ic_kitchen_fill1),
    ShoppingList(ListRoute, Res.string.tab_list, Res.drawable.ic_shopping_cart, Res.drawable.ic_shopping_cart_fill1),
    Plan(PlanRoute, Res.string.tab_plan, Res.drawable.ic_calendar_month, Res.drawable.ic_calendar_month_fill1),
    Recipes(RecipesRoute, Res.string.tab_recipes, Res.drawable.ic_menu_book, Res.drawable.ic_menu_book_fill1),
}
