package io.github.leand12.grocy.client.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** Na JVM só há testes: a base fica no ficheiro [path], ou em memória. */
fun houseDatabase(path: String? = null): HouseDatabase {
    val builder = if (path == null) {
        Room.inMemoryDatabaseBuilder { HouseDatabaseConstructor.initialize() }
    } else {
        Room.databaseBuilder(path) { HouseDatabaseConstructor.initialize() }
    }
    return builder.setDriver(BundledSQLiteDriver()).fallbackToDestructiveMigration(dropAllTables = true).build()
}
