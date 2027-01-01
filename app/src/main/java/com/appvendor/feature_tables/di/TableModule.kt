package com.appvendor.feature_tables.di

import com.appvendor.feature_tables.data.remote.TableSessionApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TableModule {

    @Provides
    @Singleton
    fun provideTableSessionApiService(retrofit: Retrofit): TableSessionApiService =
        retrofit.create(TableSessionApiService::class.java)
}
