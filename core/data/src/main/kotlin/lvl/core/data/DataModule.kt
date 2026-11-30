package lvl.core.data

import android.content.Context
import java.time.Clock
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import lvl.core.data.db.LvlDatabase

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): LvlDatabase =
        Room.databaseBuilder(context, LvlDatabase::class.java, "lvl.db").build()

    @Provides @Singleton fun clock(): Clock = Clock.systemUTC()

    @Provides fun exerciseDao(db: LvlDatabase) = db.exercises()
    @Provides fun routineDao(db: LvlDatabase) = db.routines()
    @Provides fun sessionDao(db: LvlDatabase) = db.sessions()
    @Provides fun bodyDao(db: LvlDatabase) = db.body()
    @Provides fun activityDao(db: LvlDatabase) = db.activity()
}
