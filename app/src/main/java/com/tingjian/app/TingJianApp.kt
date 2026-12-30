package com.tingjian.app

import android.app.Application
import com.tingjian.app.data.AppPreferences
import com.tingjian.app.data.ConversationStore
import com.tingjian.app.engine.SpeechEngineManager

class TingJianApp : Application() {
    lateinit var prefs: AppPreferences
        private set

    lateinit var speechEngine: SpeechEngineManager
        private set

    lateinit var conversationStore: ConversationStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = AppPreferences(this)
        conversationStore = ConversationStore()
        speechEngine = SpeechEngineManager(this, prefs)
        // Warm up the offline models immediately in the background on app launch
        speechEngine.ensureInitialized()
    }

    companion object {
        @Volatile
        lateinit var instance: TingJianApp
            private set
    }
}
