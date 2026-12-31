package io.github.leand12.grocy.client.di

import io.github.leand12.grocy.client.catalog.CatalogViewModel
import io.github.leand12.grocy.client.catalog.ProductEditViewModel
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.Catalog
import io.github.leand12.grocy.client.data.CatalogEditor
import io.github.leand12.grocy.client.data.HouseSettings
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Devices
import io.github.leand12.grocy.client.data.People
import io.github.leand12.grocy.client.data.Plan
import io.github.leand12.grocy.client.data.PutAway
import io.github.leand12.grocy.client.data.Recipes
import io.github.leand12.grocy.client.data.ShoppingLists
import io.github.leand12.grocy.client.data.Stock
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.SyncRunner
import io.github.leand12.grocy.client.list.ListViewModel
import io.github.leand12.grocy.client.plan.PlanViewModel
import io.github.leand12.grocy.client.plan.RotationViewModel
import io.github.leand12.grocy.client.plan.RotationsViewModel
import io.github.leand12.grocy.client.putaway.ArrivalViewModel
import io.github.leand12.grocy.client.recipes.RecipeEditViewModel
import io.github.leand12.grocy.client.recipes.RecipeViewModel
import io.github.leand12.grocy.client.recipes.RecipesViewModel
import io.github.leand12.grocy.client.scan.HomeScanViewModel
import io.github.leand12.grocy.client.scan.IdentifyViewModel
import io.github.leand12.grocy.client.settings.SettingsViewModel
import io.github.leand12.grocy.client.start.StartViewModel
import io.github.leand12.grocy.client.stock.HistoryViewModel
import io.github.leand12.grocy.client.stock.LastAction
import io.github.leand12.grocy.client.stock.PantryViewModel
import io.github.leand12.grocy.client.stock.ProductViewModel
import io.github.leand12.grocy.client.today.TodayViewModel
import io.github.leand12.grocy.client.ui.ProductImages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * O que é igual no Android e na web. Cada plataforma junta o seu módulo, com o cliente HTTP, o
 * [io.github.leand12.grocy.client.data.ClientKind], onde ficam a sessão e a casa, a [io.github.leand12.grocy.client.data.Connectivity]
 * e o [io.github.leand12.grocy.client.data.SyncScheduler].
 */
fun appModules(platform: Module): List<Module> = listOf(
    platform,
    module {
        // Vive tanto como a app: as sincronizações não param quando se muda de ecrã.
        single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
        single { HouseStore(get()) }
        single { Account(get(), get(), get(), get()) }
        single { Sync(get(), get()) }
        single(createdAtStart = true) { SyncRunner(get(), get(), get(), get(), get()) }
        single { ShoppingLists(get(), get(), get(), requestSync = get<SyncRunner>()::request) }
        single { PutAway(get(), get(), get()) }
        single { HouseSettings(get(), get()) }
        single { Stock(get(), get()) }
        single { LastAction() }
        single { Plan(get()) }
        single { Catalog(get(), get(), get(), get(), requestSync = get<SyncRunner>()::request) }
        single { Recipes(get(), get(), get(), get()) }
        single { People(get()) }
        single { Devices(get()) }
        single { ProductImages(get(), get()) }
        single { CatalogEditor(get(), get(), get(), get(), requestSync = get<SyncRunner>()::request) }
        viewModelOf(::StartViewModel)
        viewModelOf(::ListViewModel)
        viewModelOf(::ArrivalViewModel)
        viewModelOf(::SettingsViewModel)
        viewModelOf(::PantryViewModel)
        viewModelOf(::HistoryViewModel)
        viewModelOf(::TodayViewModel)
        viewModelOf(::HomeScanViewModel)
        viewModelOf(::RecipesViewModel)
        viewModelOf(::PlanViewModel)
        viewModelOf(::RotationsViewModel)
        viewModelOf(::RotationViewModel)
        viewModelOf(::CatalogViewModel)
        viewModelOf(::ProductEditViewModel)
        // A rota vem como parâmetro, como na ficha do produto.
        viewModelOf(::RecipeViewModel)
        viewModelOf(::RecipeEditViewModel)
        // O código vem como parâmetro: koinViewModel { parametersOf(IdentifyRequest(code)) }.
        viewModelOf(::IdentifyViewModel)
        // A rota vem como parâmetro: koinViewModel { parametersOf(route) }.
        viewModelOf(::ProductViewModel)
    },
)
