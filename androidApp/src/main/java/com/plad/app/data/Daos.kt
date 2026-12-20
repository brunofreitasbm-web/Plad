package com.plad.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.plad.shared.model.TermStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Insert suspend fun insert(r: RecordingEntity): Long
    @Update suspend fun update(r: RecordingEntity)
    @Query("SELECT * FROM RecordingEntity WHERE id = :id") suspend fun get(id: Long): RecordingEntity?
    @Query("SELECT * FROM RecordingEntity ORDER BY startedAt DESC") fun observeAll(): Flow<List<RecordingEntity>>

    @Query("DELETE FROM RecordingEntity WHERE id = :id") suspend fun deleteRecording(id: Long)
    @Query("DELETE FROM HighlightEntity WHERE recordingId = :id") suspend fun deleteHighlights(id: Long)
    @Query("DELETE FROM ReportEntity WHERE recordingId = :id") suspend fun deleteReport(id: Long)

    @Insert suspend fun insertSegments(s: List<SegmentEntity>)
    @Query("DELETE FROM SegmentEntity WHERE recordingId = :id") suspend fun deleteSegments(id: Long)
    @Query("SELECT * FROM SegmentEntity WHERE recordingId = :id ORDER BY startMs") suspend fun segments(id: Long): List<SegmentEntity>
    @Query("""SELECT s.* FROM SegmentEntity s JOIN SegmentFts f ON s.id = f.rowid
              WHERE SegmentFts MATCH :match ORDER BY s.recordingId DESC, s.startMs LIMIT :limit""")
    suspend fun search(match: String, limit: Int): List<SegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveReport(r: ReportEntity)
    @Query("SELECT json FROM ReportEntity WHERE recordingId = :id") suspend fun report(id: Long): String?

    @Insert suspend fun addHighlight(h: HighlightEntity)
    @Query("SELECT * FROM HighlightEntity WHERE recordingId = :id ORDER BY atMs") suspend fun highlights(id: Long): List<HighlightEntity>
}

@Dao
interface GlossaryDao {
    // Sem REPLACE: ele não dispara os gatilhos que mantêm o índice FTS em dia.
    @Insert suspend fun insert(e: GlossaryEntity): Long
    @Update suspend fun update(e: GlossaryEntity)
    @Query("SELECT * FROM GlossaryEntity WHERE termKey = :key") suspend fun byKey(key: String): GlossaryEntity?
    @Query("SELECT * FROM GlossaryEntity WHERE id = :id") suspend fun get(id: Long): GlossaryEntity?
    @Query("""SELECT g.* FROM GlossaryEntity g JOIN GlossaryFts f ON g.id = f.rowid
              WHERE GlossaryFts MATCH :match ORDER BY g.seen DESC LIMIT :limit""")
    suspend fun find(match: String, limit: Int): List<GlossaryEntity>
    @Query("SELECT * FROM GlossaryEntity WHERE status = :s ORDER BY seen DESC") suspend fun byStatus(s: TermStatus): List<GlossaryEntity>
    @Query("""SELECT * FROM GlossaryEntity WHERE status = 'CONFIRMED'
              ORDER BY COALESCE(client = :client, 0) DESC, COALESCE(area = :area, 0) DESC, seen DESC LIMIT :limit""")
    suspend fun forContext(client: String?, area: String?, limit: Int): List<GlossaryEntity>
    @Query("SELECT * FROM GlossaryEntity WHERE status = 'SUGGESTED' OR question IS NOT NULL ORDER BY lastSeen DESC")
    fun observePending(): Flow<List<GlossaryEntity>>
    @Query("DELETE FROM GlossaryEntity") suspend fun clear()
}

@Database(
    entities = [RecordingEntity::class, SegmentEntity::class, SegmentFts::class, HighlightEntity::class, ReportEntity::class, GlossaryEntity::class, GlossaryFts::class],
    version = 3, exportSchema = false,
)
abstract class PladDatabase : RoomDatabase() {
    abstract fun recordings(): RecordingDao
    abstract fun glossary(): GlossaryDao

    companion object {
        /** Fixar, arquivar, favoritar e nomes dos falantes. Os nomes e os padrões são os mesmos de [RecordingEntity]. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE RecordingEntity ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE RecordingEntity ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE RecordingEntity ADD COLUMN starred INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE RecordingEntity ADD COLUMN speakerNames TEXT NOT NULL DEFAULT '{}'")
            }
        }

        // O app já está instalado: nunca apague o banco numa atualização. Mudou o esquema? Escreva a Migration.
        @Volatile private var instance: PladDatabase? = null
        fun get(ctx: android.content.Context): PladDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, PladDatabase::class.java, "plad.db").addMigrations(MIGRATION_2_3).build().also { instance = it }
        }
    }
}
