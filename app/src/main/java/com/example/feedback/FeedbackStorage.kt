package com.example.feedback

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.UUID

private val Context.feedbackDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "feedback_preferences"
)

interface FeedbackStorage {
    suspend fun getOrCreateSenderId(): String
    suspend fun loadDraft(): FeedbackDraft
    suspend fun saveDraft(draft: FeedbackDraft)
    suspend fun clearDraft()
    suspend fun getLastSubmittedAtMillis(): Long
    suspend fun setLastSubmittedAtMillis(timestampMillis: Long)
}

class DataStoreFeedbackStorage(
    private val context: Context,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() },
) : FeedbackStorage {

    private object Keys {
        val SENDER_ID = stringPreferencesKey("feedback_sender_id")
        val DRAFT_TYPE = stringPreferencesKey("feedback_draft_type")
        val DRAFT_MESSAGE = stringPreferencesKey("feedback_draft_message")
        val DRAFT_SENDER_NAME = stringPreferencesKey("feedback_draft_sender_name")
        val LAST_SUBMITTED_AT_MILLIS = longPreferencesKey("feedback_last_submitted_at_millis")
    }

    private val senderIdMutex = Mutex()

    private suspend fun readPrefs(): Preferences =
        context.feedbackDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()

    override suspend fun getOrCreateSenderId(): String {
        val existing = readPrefs()[Keys.SENDER_ID].orEmpty()
        if (existing.isNotBlank()) return existing

        return senderIdMutex.withLock {
            val rechecked = readPrefs()[Keys.SENDER_ID].orEmpty()
            if (rechecked.isNotBlank()) {
                rechecked
            } else {
                val created = uuidGenerator()
                context.feedbackDataStore.edit { prefs ->
                    prefs[Keys.SENDER_ID] = created
                }
                created
            }
        }
    }

    override suspend fun loadDraft(): FeedbackDraft {
        val prefs = readPrefs()
        return FeedbackDraft(
            typeCode = prefs[Keys.DRAFT_TYPE] ?: FeedbackType.BUG.code,
            message = prefs[Keys.DRAFT_MESSAGE].orEmpty(),
            senderName = prefs[Keys.DRAFT_SENDER_NAME].orEmpty(),
        )
    }

    override suspend fun saveDraft(draft: FeedbackDraft) {
        context.feedbackDataStore.edit { prefs ->
            prefs[Keys.DRAFT_TYPE] = draft.typeCode
            prefs[Keys.DRAFT_MESSAGE] = draft.message
            prefs[Keys.DRAFT_SENDER_NAME] = draft.senderName
        }
    }

    override suspend fun clearDraft() {
        context.feedbackDataStore.edit { prefs ->
            prefs.remove(Keys.DRAFT_TYPE)
            prefs.remove(Keys.DRAFT_MESSAGE)
            prefs.remove(Keys.DRAFT_SENDER_NAME)
        }
    }

    override suspend fun getLastSubmittedAtMillis(): Long =
        readPrefs()[Keys.LAST_SUBMITTED_AT_MILLIS] ?: 0L

    override suspend fun setLastSubmittedAtMillis(timestampMillis: Long) {
        context.feedbackDataStore.edit { prefs ->
            prefs[Keys.LAST_SUBMITTED_AT_MILLIS] = timestampMillis
        }
    }
}
