package org.balmitr.app.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AccountDatabaseFactoryTest {
    @Test fun separatesAccountsAndBackendEnvironments() {
        val first = AccountDatabaseFactory.databaseName("https://example.test/api/v1/", "1")
        assertEquals(first, AccountDatabaseFactory.databaseName("https://example.test/api/v1/", "1"))
        assertNotEquals(first, AccountDatabaseFactory.databaseName("https://example.test/api/v1/", "2"))
        assertNotEquals(first, AccountDatabaseFactory.databaseName("https://other.test/api/v1/", "1"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUntrustedAccountId() {
        AccountDatabaseFactory.databaseName("https://example.test/api/v1/", "../other")
    }
}
