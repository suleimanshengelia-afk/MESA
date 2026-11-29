package com.shenselstudio.mesa.data

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.provider.ContactsContract
import android.util.Log

/**
 * Синхронизирует MESA-контакты в системную телефонную книгу.
 * Создаёт RawContact в аккаунте com.shenselstudio.mesa.
 * Android агрегирует его с существующим контактом по номеру.
 */
object MesaContactsSyncHelper {
    private const val TAG = "MesaSync"
    private const val ACCOUNT_NAME = "MESA"
    private const val ACCOUNT_TYPE = "com.shenselstudio.mesa"
    private const val MIME_TYPE = "vnd.android.cursor.item/vnd.com.shenselstudio.mesa.profile"

    fun ensureAccount(context: Context) {
        try {
            val am = AccountManager.get(context)
            val account = Account(ACCOUNT_NAME, ACCOUNT_TYPE)
            if (am.getAccountsByType(ACCOUNT_TYPE).isEmpty()) {
                am.addAccountExplicitly(account, null, null)
                ContentResolver.setSyncAutomatically(account, ContactsContract.AUTHORITY, false)
                ContentResolver.setIsSyncable(account, ContactsContract.AUTHORITY, 0)
                Log.e(TAG, "account created")
            }
        } catch (e: Exception) {
            Log.e(TAG, "ensureAccount: ${e.message}")
        }
    }

    /**
     * Нормализует телефон к виду +7XXXXXXXXXX — как в БД MESA.
     */
    private fun normalizePhone(raw: String): String {
        var p = raw.replace(Regex("[^0-9+]"), "")
        if (p.length == 11 && p[0] == '8') p = "+7" + p.substring(1)
        else if (p.length == 10) p = "+7$p"
        return p
    }

    /**
     * Полностью заменяет список MESA-контактов в системной книге.
     * @param registeredPhones карта «телефон → имя в MESA»
     */
    fun syncMesaContacts(context: Context, registeredPhones: Map<String, String>) {
        Log.e(TAG, "syncMesaContacts: ${registeredPhones.size} entries")
        if (registeredPhones.isEmpty()) return

        ensureAccount(context)
        val resolver = context.contentResolver

        // Удаляем старые MESA-контакты
        try {
            val deleted = resolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.ACCOUNT_NAME} = ?",
                arrayOf(ACCOUNT_TYPE, ACCOUNT_NAME)
            )
            Log.e(TAG, "deleted old: $deleted")
        } catch (e: Exception) {
            Log.e(TAG, "delete: ${e.message}")
        }

        var ok = 0
        var fail = 0
        for ((rawPhone, name) in registeredPhones) {
            val phone = normalizePhone(rawPhone)
            if (phone.isBlank()) continue
            try {
                val ops = ArrayList<ContentProviderOperation>()
                val rawIdx = ops.size

                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, ACCOUNT_TYPE)
                        .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, ACCOUNT_NAME)
                        .withValue(ContactsContract.RawContacts.SYNC1, phone)
                        .build()
                )

                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
                        .build()
                )

                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                        .withValue(
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        )
                        .build()
                )

                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, rawIdx)
                        .withValue(ContactsContract.Data.MIMETYPE, MIME_TYPE)
                        .withValue(ContactsContract.Data.DATA1, name)
                        .withValue(ContactsContract.Data.DATA2, "MESA")
                        .withValue(ContactsContract.Data.DATA3, "Написать $name в MESA")
                        .build()
                )

                resolver.applyBatch(ContactsContract.AUTHORITY, ops)
                ok++
            } catch (e: Exception) {
                fail++
                Log.e(TAG, "sync $phone: ${e.message}")
            }
        }
        Log.e(TAG, "sync done: ok=$ok fail=$fail")
    }

    /**
     * Добавить MESA-запись к существующему контакту.
     * Используется в NewChatScreen.
     */
    fun addMesaToContact(
        context: Context,
        deviceContactId: Long,
        mesaUserId: Int,
        mesaUsername: String
    ) {
        try {
            val resolver = context.contentResolver
            val rawContactIds = mutableListOf<Long>()
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts._ID),
                "${ContactsContract.RawContacts.CONTACT_ID} = ?",
                arrayOf(deviceContactId.toString()),
                null
            )?.use {
                while (it.moveToNext()) rawContactIds.add(it.getLong(0))
            }
            if (rawContactIds.isEmpty()) return
            if (hasMesaData(resolver, rawContactIds)) return

            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactIds.first())
                    .withValue(ContactsContract.Data.MIMETYPE, MIME_TYPE)
                    .withValue(ContactsContract.Data.DATA1, mesaUserId.toString())
                    .withValue(ContactsContract.Data.DATA2, "MESA")
                    .withValue(ContactsContract.Data.DATA3, "Написать $mesaUsername в MESA")
                    .build()
            )
            resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        } catch (e: Exception) {
            Log.e(TAG, "addMesaToContact: ${e.message}")
        }
    }

    fun clear(context: Context) {
        try {
            val resolver = context.contentResolver
            resolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts.ACCOUNT_TYPE} = ? AND ${ContactsContract.RawContacts.ACCOUNT_NAME} = ?",
                arrayOf(ACCOUNT_TYPE, ACCOUNT_NAME)
            )
            val am = AccountManager.get(context)
            am.getAccountsByType(ACCOUNT_TYPE).forEach {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP_MR1) {
                    am.removeAccountExplicitly(it)
                } else {
                    @Suppress("DEPRECATION")
                    am.removeAccount(it, null, null)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "clear: ${e.message}")
        }
    }

    private fun hasMesaData(resolver: ContentResolver, rawContactIds: List<Long>): Boolean {
        if (rawContactIds.isEmpty()) return false
        val ids = rawContactIds.joinToString(",")
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            "${ContactsContract.Data.RAW_CONTACT_ID} IN ($ids) AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(MIME_TYPE),
            null
        )?.use { return it.count > 0 }
        return false
    }
}