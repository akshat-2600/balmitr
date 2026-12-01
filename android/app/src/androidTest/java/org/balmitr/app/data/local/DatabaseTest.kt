package org.balmitr.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: BalMitrDatabase

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), BalMitrDatabase::class.java).build()
    }
    @After fun close() = db.close()

    @Test fun emptyCentreHasNoChildren() = runBlocking {
        assertEquals(emptyList<ChildEntity>(), db.childDao().observeByCentre("synthetic-centre").first())
    }
}
