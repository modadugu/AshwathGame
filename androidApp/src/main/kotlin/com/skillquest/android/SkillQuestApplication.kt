package com.skillquest.android

import android.app.Application
import com.skillquest.android.enforcement.AndroidPlayControlAdapter
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.platform.AndroidAuthorityFactory

class SkillQuestApplication : Application() {
    lateinit var authority: LocalAuthority
        private set

    override fun onCreate() {
        super.onCreate()
        authority = AndroidAuthorityFactory.create(this) { clock ->
            AndroidPlayControlAdapter(
                context = this,
                clock = clock,
                hardwareVerifiedFlag = false // Remains false until HW-01...HW-10 pass on physical device
            )
        }
        runCatching {
            val packJson = assets.open("packs/starter-v1/pack.json")
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
            authority.contentInstaller.installBundledPackJson(packJson)
        }
    }
}
