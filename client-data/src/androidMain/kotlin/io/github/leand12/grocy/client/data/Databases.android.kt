package io.github.leand12.grocy.client.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/** A casa guardada no telemóvel, com o SQLite incluído no Room: o mesmo que corre nos testes na JVM. */
fun houseDatabase(context: Context): HouseDatabase =
    Room.databaseBuilder(context, context.getDatabasePath("house.db").absolutePath) { HouseDatabaseConstructor.initialize() }
        .setDriver(BundledSQLiteDriver())
        .fallbackToDestructiveMigration(dropAllTables = true)
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
