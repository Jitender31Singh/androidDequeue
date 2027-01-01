package com.appvendor.feature_pos.di

import com.appvendor.feature_pos.data.remote.PosApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PosModule {

    @Provides
    @Singleton
    fun providePosApiService(retrofit: Retrofit): PosApiService =
        retrofit.create(PosApiService::class.java)
}
