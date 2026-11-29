package com.shenselstudio.mesa.utils

import android.content.ContentProviderOperation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.ContactsContract
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONObject
import java.util.Hashtable

object QrCodeUtils {
    private const val TAG = "QrCodeUtils"
    const val QR_PREFIX = "MESA_USER:"

    /** Генерирует Bitmap с QR-кодом. */
    fun generateQr(content: String, size: Int = 512): Bitmap? {
        return try {
            val hints = Hashtable<EncodeHintType, Any>()
            hints[EncodeHintType.ERROR_CORRECTION] = ErrorCorrectionLevel.H
            hints[EncodeHintType.MARGIN] = 1
            val bits = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            for (x in 0 until size) {
                for (y in 0 until size) {
                    bitmap.setPixel(x, y, if (bits[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (e: Exception) {
            Log.e(TAG, "generateQr: ${e.message}")
            null
        }
    }

    /** Собирает JSON-строку с данными пользователя для QR-кода. */
    fun buildUserQr(
        firstName: String,
        lastName: String,
        phone: String,
        email: String
    ): String {
        val json = JSONObject().apply {
            put("type", "mesa_user")
            put("first", firstName)
            put("last", lastName)
            put("phone", phone)
            put("email", email)
        }
        return QR_PREFIX + json.toString()
    }

    /** Парсит данные, если это наш QR. Возвращает null, если формат не наш. */
    fun parseUserQr(raw: String): JSONObject? {
        return try {
            if (!raw.startsWith(QR_PREFIX)) return null
            val jsonStr = raw.removePrefix(QR_PREFIX)
            JSONObject(jsonStr)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Создаёт системный контакт из данных QR-кода.
     * Если контакт с таким номером уже есть — не создаёт дубликат.
     */
    fun addContactFromQr(context: Context, data: JSONObject): Boolean {
        return try {
            val firstName = data.optString("first").trim()
            val lastName = data.optString("last").trim()
            val phone = data.optString("phone").trim()
            val email = data.optString("email").trim()

            if (phone.isNotEmpty() && contactExists(context, phone)) {
                return false
            }

            val ops = ArrayList<ContentProviderOperation>()

            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, "com.shenselstudio.mesa")
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, "MESA")
                    .build()
            )

            // Имя
            if (firstName.isNotEmpty() || lastName.isNotEmpty()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, firstName)
                        .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, lastName)
                        .build()
                )
            }

            // Телефон
            if (phone.isNotEmpty()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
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
            }

            // Email
            if (email.isNotEmpty()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                        .withValue(
                            ContactsContract.CommonDataKinds.Email.TYPE,
                            ContactsContract.CommonDataKinds.Email.TYPE_HOME
                        )
                        .build()
                )
            }

            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        } catch (e: Exception) {
            Log.e(TAG, "addContactFromQr: ${e.message}")
            false
        }
    }

    private fun contactExists(context: Context, phone: String): Boolean {
        val normalized = phone.replace(Regex("[^0-9]"), "")
        if (normalized.length < 7) return false

        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )
        cursor?.use {
            while (it.moveToNext()) {
                val existing = it.getString(0).orEmpty().replace(Regex("[^0-9]"), "")
                if (existing.endsWith(normalized) || normalized.endsWith(existing)) {
                    return true
                }
            }
        }
        return false
    }
}