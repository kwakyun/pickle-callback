package com.picklecallback.domain.port

/**
 * Port for querying whether a phone number belongs to a saved device contact.
 */
interface ContactLookup {
    /**
     * Returns true if [normalizedNumber] matches any entry in the device's contacts directory.
     * Implementations must handle missing READ_CONTACTS permission gracefully by returning false.
     */
    suspend fun isSavedInContacts(normalizedNumber: String): Boolean
}
