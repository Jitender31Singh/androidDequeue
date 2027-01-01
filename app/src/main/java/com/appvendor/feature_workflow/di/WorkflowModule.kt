package com.appvendor.feature_workflow.di

import com.appvendor.feature_workflow.data.remote.WorkflowApiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WorkflowModule {

    @Provides
    @Singleton
    fun provideWorkflowApiService(retrofit: Retrofit): WorkflowApiService =
        retrofit.create(WorkflowApiService::class.java)
}
