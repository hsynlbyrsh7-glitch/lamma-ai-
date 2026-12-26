package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalBackupStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalBackupStoreTest {

    @Test
    fun saveRotatingBackup_capsAtFiveFiles_andReadsLatest() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        var lastFileName = ""
        repeat(7) { idx ->
            val saved = LocalBackupStore.saveRotatingBackup(
                context,
                """{"format":"LAMMA_BRAIN","seq":$idx}""",
            )
            assertTrue(saved.isSuccess)
            lastFileName = saved.getOrThrow().fileName
            Thread.sleep(5)
        }

        val list = LocalBackupStore.listBackups(context)
        assertEquals(5, list.size)

        val content = LocalBackupStore.readBackup(context, lastFileName)
        assertTrue(content.isSuccess)
        assertTrue(content.getOrThrow().contains("\"seq\":6"))
    }

    @Test
    fun readBackup_rejectsPathTraversalNames() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertTrue(LocalBackupStore.readBackup(context, "../secret.json").isFailure)
        assertTrue(LocalBackupStore.readBackup(context, "sub/file.json").isFailure)
        assertTrue(LocalBackupStore.readBackup(context, "a\\b.json").isFailure)
    }
}
