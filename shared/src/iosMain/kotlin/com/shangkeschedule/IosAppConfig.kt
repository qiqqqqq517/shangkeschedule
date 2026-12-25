package com.shangkeschedule

import com.shangkeschedule.data.di.SharedModule
import org.koin.core.annotation.KoinApplication

@KoinApplication(modules = [SharedModule::class])
class IosAppConfig
