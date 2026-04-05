package com.femexfut.android

import android.app.Application
import com.femexfut.android.di.appModule
import com.femexfut.di.sharedModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class FemexFutApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            androidContext(this@FemexFutApplication)
            modules(sharedModule, appModule)
        }
    }
}
