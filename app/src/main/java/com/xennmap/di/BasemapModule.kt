package com.xennmap.di

import android.content.Context
import com.xennmap.data.maps.basemap.BasemapAssetProvisioner
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BasemapModule {
    @Provides
    @Singleton
    fun provideBasemapAssetProvisioner(
        @ApplicationContext context: Context,
    ): BasemapAssetProvisioner = BasemapAssetProvisioner(context)
}
