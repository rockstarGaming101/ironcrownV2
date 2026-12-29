package com.example.data.local

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "campaign_saves")
data class CampaignSaveEntity(
    @PrimaryKey val saveId: String,
    val campaignName: String,
    val heroName: String,
    val cultureName: String,
    val day: Int,
    val clanTier: Int,
    val gold: Int,
    val partyCount: Int,
    val updatedAt: Long,
    val payloadJson: String
)

@Dao
interface CampaignSaveDao {
    @Query("SELECT * FROM campaign_saves ORDER BY updatedAt DESC")
    fun observeAllSaves(): Flow<List<CampaignSaveEntity>>

    @Query("SELECT * FROM campaign_saves WHERE saveId = :saveId LIMIT 1")
    suspend fun getSaveById(saveId: String): CampaignSaveEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSave(save: CampaignSaveEntity)

    @Query("DELETE FROM campaign_saves WHERE saveId = :saveId")
    suspend fun deleteSave(saveId: String)
}

@Database(entities = [CampaignSaveEntity::class], version = 1, exportSchema = false)
abstract class CampaignDatabase : RoomDatabase() {
    abstract fun campaignSaveDao(): CampaignSaveDao

    companion object {
        @Volatile
        private var INSTANCE: CampaignDatabase? = null

        fun getInstance(context: Context): CampaignDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CampaignDatabase::class.java,
                    "ironcrown_campaigns.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
