# ==========================================
# ГЛАВНОЕ ПРАВИЛО ДЛЯ COMPOSE
# ==========================================
# Оставляем -dontoptimize до полной проверки релизного AAB в CodeAssist,
# чтобы R8 не ломал compose-лямбды и рефлексию.
-dontoptimize

# ==========================================
# Базовые правила Android
# ==========================================
-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-keepattributes *Annotation*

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
