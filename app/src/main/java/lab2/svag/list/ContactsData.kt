package lab2.svag.list

import android.annotation.SuppressLint
import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import androidx.core.database.getStringOrNull

@SuppressLint("Range")
fun Context.fetchAllContacts(): List<Contact> {
    val emailById = mutableMapOf<Long, String?>()
    contentResolver.query(
        ContactsContract.CommonDataKinds.Email.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Email.CONTACT_ID,
            ContactsContract.CommonDataKinds.Email.ADDRESS
        ),
        null, null, null
    ).use { c: Cursor? ->
        if (c != null) {
            val idIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
            val emailIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            while (c.moveToNext()) {
                if (idIdx < 0) continue
                val id = c.getLong(idIdx)
                if (id !in emailById) {
                    emailById[id] = if (emailIdx >= 0) c.getStringOrNull(emailIdx) else null
                }
            }
        }
    }

    contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        ),
        null, null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
    ).use { c: Cursor? ->
        if (c == null) return emptyList()

        val idIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
        val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val phoneIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)

        return buildList {
            while (c.moveToNext()) {
                if (idIdx < 0) continue
                val id = c.getLong(idIdx)
                add(
                    Contact(
                        id = id,
                        name = if (nameIdx >= 0) c.getStringOrNull(nameIdx) else null,
                        phoneNumber = if (phoneIdx >= 0) c.getStringOrNull(phoneIdx) else null,
                        email = emailById[id]
                    )
                )
            }
        }
    }
}