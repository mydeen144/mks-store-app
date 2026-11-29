package com.mks.store

import android.app.Application
import com.mks.store.data.AppDatabase
import com.mks.store.data.Repo
import com.mks.store.security.Secure

class MksApp : Application() {
    lateinit var db: AppDatabase
        private set
    lateinit var repo: Repo
        private set
    lateinit var secure: Secure
        private set

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.build(this)
        repo = Repo(db)
        secure = Secure(this)
    }
}
