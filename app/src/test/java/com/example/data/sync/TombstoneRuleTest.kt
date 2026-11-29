package com.example.data.sync

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/** Rules for users/{uid}/deletedNotes/{id}. Run against the local emulator only; the rules are not deployed anywhere. */
class TombstoneRuleTest : FirestoreEmulatorTestBase() {
    private fun denied(block: suspend () -> Unit) {
        val e = assertThrows(Throwable::class.java) { runBlocking { withTimeout(T) { block() } } }
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, e.unwrapFirestoreException()?.code)
    }
    private fun col(uid: String) = firestore.collection("users").document(uid).collection("deletedNotes")

    @Test fun ownerCanCreateAndReadThroughRepository() = runBlocking {
        signInTestUser(ALICE)
        val repo = FirestoreSyncRepository(firestore)
        assertTrue(repo.writeTombstone("tomb-own-1").isSuccess)
        assertTrue(repo.getTombstones().getOrThrow().contains("tomb-own-1"))
    }

    @Test fun otherUserCannotWriteOrReadSomeoneElsesTombstones() = runBlocking {
        val alice = signInTestUser(ALICE)
        assertTrue(FirestoreSyncRepository(firestore).writeTombstone("tomb-alice-2").isSuccess)
        signInTestUser(BOB)
        denied { col(alice).document("tomb-bob-writes").set(mapOf("userId" to alice, "deletedAt" to FieldValue.serverTimestamp())).await() }
        denied { col(alice).document("tomb-alice-2").get().await() }
        denied { col(alice).get().await() }
    }

    @Test fun invalidDocumentsAreRejected() = runBlocking {
        val alice = signInTestUser(ALICE)
        // client supplied time instead of the server time
        denied { col(alice).document("tomb-bad-time").set(mapOf("userId" to alice, "deletedAt" to Timestamp(1, 0))).await() }
        // userId of somebody else
        denied { col(alice).document("tomb-bad-user").set(mapOf("userId" to "someone-else", "deletedAt" to FieldValue.serverTimestamp())).await() }
        // extra field
        denied { col(alice).document("tomb-extra").set(mapOf("userId" to alice, "deletedAt" to FieldValue.serverTimestamp(), "x" to 1)).await() }
        // missing field
        denied { col(alice).document("tomb-missing").set(mapOf("userId" to alice)).await() }
        // invalid id characters
        denied { col(alice).document("bad id!").set(mapOf("userId" to alice, "deletedAt" to FieldValue.serverTimestamp())).await() }
    }

    @Test fun existingTombstonesCannotBeEditedOrRemoved() = runBlocking {
        val alice = signInTestUser(ALICE)
        assertTrue(FirestoreSyncRepository(firestore).writeTombstone("tomb-fixed-3").isSuccess)
        denied { col(alice).document("tomb-fixed-3").update(mapOf("deletedAt" to FieldValue.serverTimestamp())).await() }
        denied { col(alice).document("tomb-fixed-3").delete().await() }
    }

    @Test fun unauthenticatedCannotTouchTombstones() = runBlocking {
        auth.signOut()
        denied { col("any_uid").document("tomb-anon").set(mapOf("userId" to "any_uid", "deletedAt" to FieldValue.serverTimestamp())).await() }
        denied { col("any_uid").get().await() }
    }

    private companion object {
        const val ALICE = "alice_tomb@test.com"
        const val BOB = "bob_tomb@test.com"
        const val T = 5000L
    }
}
