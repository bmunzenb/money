package com.munzenberger.money.desktop.inject

import com.munzenberger.money.data.sqlite.ExistingFileSqlMoneyRepositoryConnector
import com.munzenberger.money.data.sqlite.InMemorySqlMoneyRepositoryConnector
import com.munzenberger.money.data.sqlite.NewFileSqlMoneyRepositoryConnector
import com.munzenberger.money.desktop.strings
import com.munzenberger.money.presentation.database.MoneyRepositoryConnectorFactory
import org.koin.dsl.module
import java.io.File

val dataModule = module {
    single<MoneyRepositoryConnectorFactory> {
        object : MoneyRepositoryConnectorFactory {
            override fun create(file: File) = NewFileSqlMoneyRepositoryConnector(file)
            override fun open(file: File) = ExistingFileSqlMoneyRepositoryConnector(file)
            // The in-memory database is the demo's, so it's named for the title as the demo.
            override fun createInMemory() =
                InMemorySqlMoneyRepositoryConnector(name = strings.getString("demo_database_name"))
        }
    }
}
