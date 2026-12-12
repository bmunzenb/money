package com.munzenberger.money.desktop.inject

import com.munzenberger.money.data.sqlite.ExistingFileSqliteMoneyRepositoryConnector
import com.munzenberger.money.data.sqlite.InMemorySqliteMoneyRepositoryConnector
import com.munzenberger.money.data.sqlite.NewFileSqliteMoneyRepositoryConnector
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.database.MoneyRepositoryConnectorFactory
import org.koin.dsl.module
import java.io.File

val dataModule = module {
    single<MoneyRepositoryConnectorFactory> {
        object : MoneyRepositoryConnectorFactory {
            override fun create(file: File) = NewFileSqliteMoneyRepositoryConnector(file)
            override fun open(file: File) = ExistingFileSqliteMoneyRepositoryConnector(file)
            // The in-memory database is the demo's, so it's named for the title as the demo.
            override fun createInMemory() =
                InMemorySqliteMoneyRepositoryConnector(name = strings.getString("demo_database_name"))
        }
    }
}
