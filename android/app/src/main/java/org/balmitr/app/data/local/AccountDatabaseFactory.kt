package org.balmitr.app.data.local

import android.content.Context
import androidx.room.Room
import java.security.MessageDigest

/** The caller must obtain the user ID from the authenticated backend profile. */
class AccountDatabaseFactory(context: Context) {
    internal val appContext = context.applicationContext

    fun open(backend: String, userId: String): BalMitrDatabase =
        Room.databaseBuilder(appContext, BalMitrDatabase::class.java, databaseName(backend, userId))
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9).build()

    companion object {
        internal fun databaseName(backend: String, userId: String): String {
            require(backend.isNotBlank() && userId.matches(Regex("[1-9][0-9]*")))
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest("$backend\u0000$userId".toByteArray(Charsets.UTF_8))
            return "balmitr_account_" + bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) } + ".db"
        }
    }
}
