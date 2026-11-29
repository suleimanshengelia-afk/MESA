package com.shenselstudio.mesa.utils

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.util.Base64
import android.util.Log
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Arrays

/**
 * Вспомогательный класс для генерации хэша приложения.
 * Без правильного хэша приложение не получит колбэк SMS Retriever API.
 * Этот код нужно запустить один раз при отладке, чтобы узнать хэш,
 * а затем указать его на сервере.
 */
class AppSignatureHelper(context: Context) : ContextWrapper(context) {

    companion object {
        private val TAG = AppSignatureHelper::class.java.simpleName
        private const val HASH_TYPE = "SHA-256"
        private const val NUM_HASHED_BYTES = 9
        private const val NUM_BASE64_CHAR = 11

        private fun hash(packageName: String, signature: String): String? {
            val appInfo = "$packageName $signature"
            return try {
                val messageDigest = MessageDigest.getInstance(HASH_TYPE)
                messageDigest.update(appInfo.toByteArray(StandardCharsets.UTF_8))
                var hashSignature = messageDigest.digest()

                // Обрезаем до NUM_HASHED_BYTES
                hashSignature = Arrays.copyOfRange(hashSignature, 0, NUM_HASHED_BYTES)

                // Кодируем в Base64
                var base64Hash = Base64.encodeToString(
                    hashSignature,
                    Base64.NO_PADDING or Base64.NO_WRAP
                )
                base64Hash = base64Hash.substring(0, NUM_BASE64_CHAR)

                Log.d(TAG, String.format("pkg: %s -- hash: %s", packageName, base64Hash))
                base64Hash
            } catch (e: NoSuchAlgorithmException) {
                Log.e(TAG, "hash:NoSuchAlgorithm", e)
                null
            }
        }
    }

    /** Возвращает все хэши для текущего пакета (может быть несколько подписей). */
    val appSignatures: ArrayList<String>
        get() {
            val appCodes = ArrayList<String>()
            try {
                val packageName = packageName
                val packageManager = packageManager

                val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val signingInfo = packageManager.getPackageInfo(
                        packageName,
                        PackageManager.GET_SIGNING_CERTIFICATES
                    ).signingInfo
                    if (signingInfo != null && signingInfo.hasMultipleSigners()) {
                        signingInfo.apkContentsSigners ?: emptyArray()
                    } else {
                        signingInfo?.signingCertificateHistory ?: emptyArray()
                    }
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(
                        packageName,
                        PackageManager.GET_SIGNATURES
                    ).signatures ?: emptyArray()
                }

                for (signature in signatures) {
                    val hash = hash(packageName, signature.toCharsString())
                    if (hash != null) {
                        appCodes.add(hash)
                    }
                }
            } catch (e: PackageManager.NameNotFoundException) {
                Log.e(TAG, "Не удалось найти пакет для вычисления хэша", e)
            }
            return appCodes
        }
}