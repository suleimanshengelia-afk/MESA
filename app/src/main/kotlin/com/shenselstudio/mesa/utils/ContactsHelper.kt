package com.shenselstudio.mesa.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

data class DeviceContact(
    val name: String,
    val phoneNumber: String,
    val id: Long,
    val uniqueKey: String
)

/**
 * Читает все контакты с устройства (имя + телефон).
 * Возвращает пустой список, если нет разрешения или возникла ошибка.
 */
fun readDeviceContacts(context: Context): List<DeviceContact> {
    // Проверяем разрешение
    if (ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return emptyList()
    }

    val result = mutableListOf<DeviceContact>()

    try {
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID
            ),
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )

        cursor?.use { c ->
            val nameIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val idIdx = c.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)

            // Если хотя бы одна колонка недоступна — выходим
            if (nameIdx < 0 || numberIdx < 0 || idIdx < 0) {
                Log.e("ContactsHelper", "Одна из колонок недоступна")
                return emptyList()
            }

            while (c.moveToNext()) {
                try {
                    val name = c.getString(nameIdx)?.trim().orEmpty()
                    val rawNumber = c.getString(numberIdx).orEmpty()
                    val id = c.getLong(idIdx)
                    val number = normalizePhone(rawNumber)

                    // Пропускаем контакты без номера или с некорректным номером
                    if (number.isBlank() || number.length < 3) continue

                    // Формируем уникальный ключ
                    val uniqueKey = "${id}_${number}"
                    result.add(
                        DeviceContact(
                            name = if (name.isBlank()) number else name,
                            phoneNumber = number,
                            id = id,
                            uniqueKey = uniqueKey
                        )
                    )
                } catch (e: Exception) {
                    Log.e("ContactsHelper", "Ошибка чтения строки: ${e.message}")
                }
            }
        }
    } catch (e: Exception) {
        Log.e("ContactsHelper", "Ошибка чтения контактов: ${e.message}")
        return emptyList()
    }

    // Убираем дубликаты по номеру телефона
    return result.distinctBy { it.phoneNumber }
}

private fun normalizePhone(raw: String): String {
    return raw
        .replace(" ", "")
        .replace("-", "")
        .replace("(", "")
        .replace(")", "")
        .trim()
}