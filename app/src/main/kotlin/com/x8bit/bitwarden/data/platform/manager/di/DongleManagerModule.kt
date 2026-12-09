package com.x8bit.bitwarden.data.platform.manager.di

import android.content.Context
import com.bitwarden.core.data.manager.dispatcher.DispatcherManager
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleBleTransport
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleBleTransportImpl
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleSendManager
import com.x8bit.bitwarden.data.platform.manager.dongle.DongleSendManagerImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.security.SecureRandom
import java.time.Clock
import javax.inject.Singleton

/**
 * Provides the managers that send login fields to a T-Dongle-S3.
 */
@Module
@InstallIn(SingletonComponent::class)
object DongleManagerModule {

    @Provides
    @Singleton
    fun provideDongleBleTransport(
        @ApplicationContext context: Context,
    ): DongleBleTransport = DongleBleTransportImpl(context = context)

    @Provides
    @Singleton
    fun provideDongleSendManager(
        transport: DongleBleTransport,
        clock: Clock,
        dispatcherManager: DispatcherManager,
    ): DongleSendManager = DongleSendManagerImpl(
        transport = transport,
        clock = clock,
        secureRandom = SecureRandom(),
        dispatcherManager = dispatcherManager,
    )
}
