package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MemoRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun createMemo_validPayload_createsDocumentAndReturnsId() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repository = MemoRepository(firestore)

        val createResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.createMemo(
                title = "编译原理实验报告",
                plainContent = "完成词法分析器与语法分析器设计",
                category = "课程作业",
                deadlineMillis = 1793000000000L
            )
        }
        assertTrue(createResult.isSuccess)
        val memoId = createResult.getOrThrow()
        assertTrue(memoId.isNotEmpty())
    }

    @Test
    fun observeMemos_authenticatedOwner_emitsRealtimeUpdates() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repository = MemoRepository(firestore)
        val memoId = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.createMemo(title = "大学物理期中考试", category = "考试复习").getOrThrow()
        }

        val emittedMemos = withTimeout(FLOW_TIMEOUT_MS) {
            repository.observeMemos(aliceUid).first { list -> list.any { it.id == memoId } }
        }
        assertTrue(emittedMemos.any { it.id == memoId })
    }

    @Test
    fun getMemoById_crossUserAccess_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val aliceRepo = MemoRepository(firestore)
        val memoId = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.createMemo(title = "Alice Private Memo").getOrThrow()
        }

        signInTestUser(BOB_EMAIL)
        val bobRepo = MemoRepository(firestore)
        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            bobRepo.getMemoById(aliceUid, memoId)
        }
        assertTrue(result.isFailure)
        val exception = result.exceptionOrNull() as? FirebaseFirestoreException
        assertNotNull(exception)
        assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, exception?.code)
    }

    @Test
    fun observeMemos_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        auth.signOut()
        val repository = MemoRepository(firestore)

        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repository.observeMemos(aliceUid).first()
            }
            fail("Expected exception for unauthenticated user")
        } catch (e: Exception) {
            val firestoreException = checkNotNull(e.unwrapFirestoreException()) {
                "Expected nested FirebaseFirestoreException, got $e"
            }
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, firestoreException.code)
        }
    }

    private companion object {
        const val ALICE_EMAIL = "alice@campus.edu"
        const val BOB_EMAIL = "bob@campus.edu"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3000L
    }
}
