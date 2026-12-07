package app.focuszone.di

import android.content.Context
import androidx.room.Room
import app.focuszone.data.db.FocusSessionDao
import app.focuszone.data.db.FocusZoneDatabase
import app.focuszone.data.repository.FocusSessionRepositoryImpl
import app.focuszone.data.repository.SettingsRepositoryImpl
import app.focuszone.data.repository.StatisticsRepositoryImpl
import app.focuszone.domain.repository.FocusSessionRepository
import app.focuszone.domain.repository.SettingsRepository
import app.focuszone.domain.repository.StatisticsRepository
import app.focuszone.sensors.MotionDetectionEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusZoneDatabase =
        Room.databaseBuilder(
            context,
            FocusZoneDatabase::class.java,
            "focuszone.db",
        ).fallbackToDestructiveMigration(dropAllTables = true).build()

    @Provides
    fun provideFocusSessionDao(database: FocusZoneDatabase): FocusSessionDao =
        database.focusSessionDao()
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun provideMotionDetectionEngine(): MotionDetectionEngine = MotionDetectionEngine()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindFocusSessionRepository(
        impl: FocusSessionRepositoryImpl,
    ): FocusSessionRepository

    @Binds
    @Singleton
    abstract fun bindStatisticsRepository(impl: StatisticsRepositoryImpl): StatisticsRepository
}
