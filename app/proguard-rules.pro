# ==========================================
# ГЛАВНОЕ ПРАВИЛО ДЛЯ COMPOSE
# ==========================================
# Запрещаем R8 агрессивно оптимизировать код (из-за этого падал интерфейс)
-dontoptimize

# ==========================================
# Базовые правила Android
# ==========================================
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses
-keepattributes SourceFile,LineNumberTable

-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.app.Application

# ==========================================
# ВАШИ КЛАССЫ (Чтобы ничего не удалилось)
# ==========================================
-keep class com.shenselstudio.mesa.** { *; }

# ==========================================
# Jetpack Compose
# ==========================================
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.compose.foundation.** { *; }
-keep class androidx.compose.material.** { *; }
-keep class androidx.compose.material3.** { *; }
-keep class androidx.compose.animation.** { *; }

# ==========================================
# Kotlin и Корутины
# ==========================================
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**

# ==========================================
# Сетевые библиотеки (OkHttp, Gson)
# ==========================================
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**

-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
-dontwarn com.google.gson.**

# ==========================================
# Firebase и Google Services
# ==========================================
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# ==========================================
# WebRTC (Для звонков)
# ==========================================
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**