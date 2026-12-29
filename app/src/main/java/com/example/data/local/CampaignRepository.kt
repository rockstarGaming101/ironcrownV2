package com.example.data.local

import com.example.engine.CampaignEngine
import com.example.model.CampaignState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class CampaignRepository(private val dao: CampaignSaveDao) {

    private val moshi: Moshi by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val adapter by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        moshi.adapter(CampaignState::class.java)
    }

    val savedCampaigns: Flow<List<CampaignSaveEntity>> = dao.observeAllSaves()

    suspend fun saveCampaign(state: CampaignState) {
        withContext(Dispatchers.IO) {
            val json = adapter.toJson(state)
            val entity = CampaignSaveEntity(
                saveId = state.saveId,
                campaignName = state.campaignName,
                heroName = state.hero.name,
                cultureName = state.hero.culture.displayName,
                day = state.day,
                clanTier = state.clan.tier,
                gold = state.playerGold,
                partyCount = CampaignEngine.totalPartySize(state.playerTroops),
                updatedAt = System.currentTimeMillis(),
                payloadJson = json
            )
            dao.upsertSave(entity)
        }
    }

    suspend fun loadCampaign(saveId: String): CampaignState? = withContext(Dispatchers.IO) {
        val entity = dao.getSaveById(saveId) ?: return@withContext null
        runCatching { adapter.fromJson(entity.payloadJson) }.getOrNull()
    }

    suspend fun deleteCampaign(saveId: String) {
        withContext(Dispatchers.IO) {
            dao.deleteSave(saveId)
        }
    }
}
