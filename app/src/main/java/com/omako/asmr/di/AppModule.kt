package com.omako.asmr.di

import android.content.Context
import androidx.room.Room
import com.omako.asmr.data.local.AudioFxPresetDao
import com.omako.asmr.data.local.CachedWorkDao
import com.omako.asmr.data.local.DownloadTaskDao
import com.omako.asmr.data.local.OmakoDatabase
import com.omako.asmr.data.local.PlaybackHistoryDao
import com.omako.asmr.data.remote.AuthAndHostInterceptor
import com.omako.asmr.data.remote.KikoeruApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    @Named("plainOkHttp")
    fun providePlainOkHttpClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    @Named("kikoeruOkHttp")
    fun provideKikoeruOkHttpClient(
        authAndHostInterceptor: AuthAndHostInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(authAndHostInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(
        @Named("kikoeruOkHttp") okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://dynamic.omako.local/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    @Provides
    @Singleton
    fun provideKikoeruApi(retrofit: Retrofit): KikoeruApi {
        return retrofit.create(KikoeruApi::class.java)
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OmakoDatabase {
        return Room.databaseBuilder(
            context,
            OmakoDatabase::class.java,
            "omako_asmr.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideHistoryDao(db: OmakoDatabase): PlaybackHistoryDao = db.playbackHistoryDao()

    @Provides
    fun provideDownloadDao(db: OmakoDatabase): DownloadTaskDao = db.downloadTaskDao()

    @Provides
    fun provideFxPresetDao(db: OmakoDatabase): AudioFxPresetDao = db.audioFxPresetDao()

    @Provides
    fun provideCachedWorkDao(db: OmakoDatabase): CachedWorkDao = db.cachedWorkDao()
}
