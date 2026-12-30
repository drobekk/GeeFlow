package app.geeflow.app.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlin.test.Test
import kotlin.test.assertEquals

class BrewProfileMigrationTest {
    @Test
    fun `when upgrading a version three database then adding sync tables preserves existing profiles`() {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "CREATE TABLE devices (id INTEGER PRIMARY KEY)", 0)
            driver.execute(null, "CREATE TABLE users (id INTEGER PRIMARY KEY)", 0)
            driver.execute(null, "CREATE TABLE brew_profiles (id INTEGER PRIMARY KEY, name TEXT NOT NULL)", 0)
            driver.execute(null, "INSERT INTO users VALUES (7)", 0)
            driver.execute(null, "INSERT INTO brew_profiles VALUES (1, 'Espresso')", 0)

            AppDatabase.Schema.migrate(driver, oldVersion = 3, newVersion = 4)
            driver.execute(null, "INSERT INTO profile_sync_clients (userId, clientId) VALUES (7, 'phone')", 0)
            driver.execute(null, "INSERT INTO profile_sync VALUES (7, 'example', 1, 0, 'v1')", 0)
            val migrated = driver.executeQuery(
                null,
                """
                SELECT name, orderTime, orderRevision
                FROM brew_profiles
                JOIN profile_sync ON id = localId
                JOIN profile_sync_clients USING (userId)
                """.trimIndent(),
                { cursor ->
                    cursor.next()
                    QueryResult.Value(Triple(cursor.getString(0), cursor.getLong(1), cursor.getString(2)))
                },
                0,
            ).value

            assertEquals(Triple("Espresso", 0L, ""), migrated)
        }
    }

    @Test
    fun `when version one profiles migrate then Single Dose settings receive defaults`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.use { driver ->
            driver.execute(null, "CREATE TABLE brew_profiles (id INTEGER PRIMARY KEY, name TEXT NOT NULL)", 0)
            driver.execute(null, "CREATE TABLE devices (id INTEGER PRIMARY KEY, manufacturer TEXT NOT NULL)", 0)
            driver.execute(null, "INSERT INTO brew_profiles (id, name) VALUES (1, 'Espresso')", 0)

            AppDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = 2)
            val settings = driver.executeQuery(
                null,
                "SELECT singleDoseEnabled, singleDoseGrindingSize, singleDoseGrindingSpeed FROM brew_profiles WHERE id = 1",
                { cursor ->
                    cursor.next()
                    QueryResult.Value(
                        Triple(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2)),
                    )
                },
                0,
            ).value

            assertEquals(Triple(0L, 300L, 500L), settings)
        }
    }

    @Test
    fun `when existing devices migrate then assigns Data S only to Wendougee and preserves names`() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.use { driver ->
            driver.execute(null, "CREATE TABLE brew_profiles (id INTEGER PRIMARY KEY)", 0)
            driver.execute(
                null,
                "CREATE TABLE devices (id INTEGER PRIMARY KEY, manufacturer TEXT NOT NULL, name TEXT NOT NULL)",
                0,
            )
            driver.execute(
                null,
                "INSERT INTO devices VALUES (1, 'Wendougee', 'My coffee'), (2, 'GeeFlow', 'Demo'), (3, 'Other', 'Other')",
                0,
            )

            AppDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = 2)
            val devices = driver.executeQuery(
                null,
                "SELECT name, modelId, modelSource FROM devices ORDER BY id",
                { cursor ->
                    QueryResult.Value(
                        buildList {
                            while (cursor.next().value) {
                                add(Triple(cursor.getString(0), cursor.getString(1), cursor.getString(2)))
                            }
                        }
                    )
                },
                0,
            ).value

            assertEquals(
                listOf(
                    Triple("My coffee", "wendougee.data-s", "migration"),
                    Triple("Demo", null, null),
                    Triple("Other", null, null),
                ),
                devices,
            )
        }
    }
}
