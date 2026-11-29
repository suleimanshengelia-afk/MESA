package com.shenselstudio.mesa.utils

import android.accounts.Account
import android.app.Service
import android.content.AbstractThreadedSyncAdapter
import android.content.ContentProviderClient
import android.content.Context
import android.content.Intent
import android.content.SyncResult
import android.os.Bundle
import android.os.IBinder

/**
 * Пустой SyncAdapter. Нужен только для того,
 * чтобы Android показывал иконку MESA у контактов.
 * Реальная запись в ContactsContract происходит
 * в MesaContactsSyncHelper (по инициативе приложения).
 */
class MesaSyncService : Service() {
    private var syncAdapter: MesaSyncAdapter? = null

    override fun onCreate() {
        super.onCreate()
        syncAdapter = MesaSyncAdapter(applicationContext, true)
    }

    override fun onBind(intent: Intent?): IBinder {
        return syncAdapter!!.syncAdapterBinder
    }
}

class MesaSyncAdapter(context: Context, autoInitialize: Boolean) :
    AbstractThreadedSyncAdapter(context, autoInitialize) {

    override fun onPerformSync(
        account: Account?,
        extras: Bundle?,
        authority: String?,
        provider: ContentProviderClient?,
        syncResult: SyncResult?
    ) {
        // Ничего не делаем — синхронизация запускается из приложения.
    }
}