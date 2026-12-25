package io.github.pintofi.beanbook.app

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The accounts file is written to only when the ledger reads it. */
class AccountsLedgerTest {

    private val project = Files.createTempDirectory("accounts-ledger").toFile()
    private val target = File(project, ACCOUNTS_FILE)

    @Test fun `open and close go to the accounts file unless another file is chosen`() {
        val main = File(project, "main.bean")
        assertEquals(File(project, ACCOUNTS_FILE), accountsTarget(project, project, null))
        assertEquals(File(project, "accounts/main.bean"), accountsTarget(project, project, "accounts/main.bean"))
        assertEquals(main, accountsTarget(project, project, "main.bean"))
    }

    @Test fun `a file the engine read last time is included`() {
        target.parentFile!!.mkdirs()
        target.writeText(ACCOUNTS_FILE_HEADER)
        assertTrue(isIncluded(target, "files/accounts.beancount", listOf(target.path), mainText = ""))
    }

    @Test fun `a file the main file includes is included even if the engine has not read it yet`() {
        val main = "option \"title\" \"x\"\ninclude \"files/accounts.beancount\"\n"
        assertTrue(isIncluded(target, "files/accounts.beancount", emptyList(), main))
    }

    @Test fun `a file nothing includes is not`() {
        val main = "option \"title\" \"x\"\ninclude \"files/transactions.beancount\"\n"
        assertFalse(isIncluded(target, "files/accounts.beancount", emptyList(), main))
        assertFalse(isIncluded(target, "files/accounts.beancount", listOf("/elsewhere/main.beancount"), main))
    }

    @Test fun `a commented out include line does not count`() {
        val main = "; include \"files/accounts.beancount\"\n"
        assertFalse(isIncluded(target, "files/accounts.beancount", emptyList(), main))
    }

    @Test fun `a similar name is not the same file`() {
        val main = "include \"files/accounts.beancount.bak\"\ninclude \"old/files/accounts.beancount\"\n"
        assertFalse(isIncluded(target, "files/accounts.beancount", emptyList(), main))
    }
}
