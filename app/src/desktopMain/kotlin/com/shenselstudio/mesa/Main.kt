package com.shenselstudio.mesa

/**
 * MESA — Android-мессенджер. Desktop-таргет в проекте не используется.
 *
 * Этот файл оставлен как безопасная заглушка, чтобы IDE/сборка не пыталась
 * компилировать Compose Desktop API (application / Window / rememberWindowState),
 * которые недоступны, т.к. зависимости `compose.desktop` не подключены.
 *
 * Если desktop-сборка действительно понадобится:
 *  1. Добавить в build.gradle.kts для desktopMain:
 *         implementation(compose.desktop.currentOs)
 *  2. Заменить тело main() на:
 *         application {
 *             Window(onCloseRequest = ::exitApplication) { /* UI */ }
 *         }
 */
fun main() {
    println("MESA desktop target is not supported. Use the Android app.")
}