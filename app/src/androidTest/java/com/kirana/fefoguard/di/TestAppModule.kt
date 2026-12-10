package com.kirana.fefoguard.di

import android.content.Context
import androidx.room.Room
import com.kirana.fefoguard.data.local.FefoGuardDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton

@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [AppModule::class],
)
object TestAppModule {
    @Provides
    @Singleton
    fun provideInMemoryDb(
        @ApplicationContext context: Context,
    ): FefoGuardDatabase =
        Room
            .inMemoryDatabaseBuilder(context, FefoGuardDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @Provides
    @Singleton
    fun provideProductRepository(
        db: FefoGuardDatabase,
    ): com.kirana.fefoguard.domain.repository.ProductRepository =
        com.kirana.fefoguard.data.repository
            .ProductRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideSalesRepository(
        db: FefoGuardDatabase,
    ): com.kirana.fefoguard.domain.repository.SalesRepository =
        com.kirana.fefoguard.data.repository
            .SalesRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideAdjustmentRepository(
        db: FefoGuardDatabase,
    ): com.kirana.fefoguard.domain.repository.AdjustmentRepository =
        com.kirana.fefoguard.data.repository
            .AdjustmentRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideAnalyticsRepository(
        db: FefoGuardDatabase,
    ): com.kirana.fefoguard.domain.repository.AnalyticsRepository =
        com.kirana.fefoguard.data.repository
            .AnalyticsRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideStoreProfileRepository(
        db: FefoGuardDatabase,
    ): com.kirana.fefoguard.domain.repository.StoreProfileRepository =
        com.kirana.fefoguard.data.repository
            .StoreProfileRepositoryImpl(db)
}
