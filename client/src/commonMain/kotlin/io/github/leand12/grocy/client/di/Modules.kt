package io.github.leand12.grocy.client.di

import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.HouseStore
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.start.StartViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * O que é igual no Android e na web. Cada plataforma junta o seu módulo, com o cliente HTTP, o
 * [io.github.leand12.grocy.client.data.ClientKind], onde fica a sessão e onde fica a casa.
 */
fun appModules(platform: Module): List<Module> = listOf(
    platform,
    module {
        single { HouseStore(get()) }
        single { Account(get(), get(), get(), get()) }
        single { Sync(get(), get()) }
        viewModelOf(::StartViewModel)
    },
)
