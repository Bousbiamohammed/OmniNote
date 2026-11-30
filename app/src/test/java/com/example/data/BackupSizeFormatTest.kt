package com.example.data

import com.example.data.backup.BackupFiles
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupSizeFormatTest {
    @Test fun smallBackupsAreNeverShownAsZeroKb() {
        assertEquals("0 bytes", BackupFiles.formatSize(0))
        assertEquals("958 bytes", BackupFiles.formatSize(958))
        assertEquals("1023 bytes", BackupFiles.formatSize(1023))
    }
    @Test fun kilobytesAndMegabytesUseOneDecimal() {
        assertEquals("1.0 KB", BackupFiles.formatSize(1024))
        assertEquals("1.5 KB", BackupFiles.formatSize(1536))
        assertEquals("2.0 MB", BackupFiles.formatSize(2 * 1024 * 1024))
    }
}
