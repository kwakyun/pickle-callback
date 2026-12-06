package com.picklecallback.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.picklecallback.domain.port.ContactLookup
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class AndroidContactLookup @Inject constructor(
    @ApplicationContext private val context: Context,
) : ContactLookup {

    override suspend fun isSavedInContacts(normalizedNumber: String): Boolean {
        if (normalizedNumber.isBlank()) return false

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return false

        return withContext(Dispatchers.IO) {
            try {
                val lookupUri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(normalizedNumber),
                )
                context.contentResolver.query(
                    lookupUri,
                    PROJECTION,
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    cursor.moveToFirst()
                } ?: false
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        }
    }

    private companion object {
        val PROJECTION = arrayOf(ContactsContract.PhoneLookup._ID)
    }
}
