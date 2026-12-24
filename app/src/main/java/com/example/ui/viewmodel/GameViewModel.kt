package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.MusicMode
import com.example.audio.SoundManager
import com.example.data.CalradiaNavGraph
import com.example.data.WorldCatalog
import com.example.data.local.CampaignDatabase
import com.example.data.local.CampaignRepository
import com.example.data.local.CampaignSaveEntity
import com.example.engine.BannerlordProgressionEngine
import com.example.engine.BattleEngine
import com.example.engine.CampaignEngine
import com.example.engine.CommanderAndPrisonerEngine
import com.example.engine.DiplomacyEngine
import com.example.engine.EconomyEngine
import com.example.engine.LegacyAndPoliticsEngine
import com.example.engine.QuestAndStoryEngine
import com.example.engine.SmithingEngine
import com.example.engine.WorkshopAndCaravanEngine
import com.example.model.*
import com.example.ui.render3d.CampaignMap3DRenderer
import com.example.ui.render3d.MedievalModelLibrary
import com.example.ui.render3d.PbrMaterialBank
import com.example.ui.render3d.SkinnedModelBank
import com.example.ui.render3d.WorldMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AppScreen {
    TITLE,
    CHARACTER_CREATION,
    CAMPAIGN_MAP,
    SETTLEMENT,
    PARTY_AND_CLAN,
    TOURNAMENT,
    BATTLE,
    ENCYCLOPEDIA
}

data class GameUiState(
    val screen: AppScreen = AppScreen.TITLE,
    val savedCampaigns: List<CampaignSaveEntity> = emptyList(),
    val campaign: CampaignState? = null,
    val activeSettlementId: String? = null,
    val activeProfession: ProfessionKind? = null,
    val selectedPartyId: String? = null,
    val pendingBriefing: BattleBriefing? = null,
    val activeBattle: BattleState? = null,
    val activeTournament: TournamentSession? = null,
    val lastBattleResult: BattleResult? = null,
    val statusMessage: String? = null,
    val initialRosterTab: Int = 0,
    val activeSmithySettlementId: String? = null,
    val lastSmithyResultMessage: String? = null,
    val pendingFocusCoords: Pair<Float, Float>? = null,
    val activeConversationNobleId: String? = null,
    val activeConversationPartyId: String? = null,
    val activeConversationCompanionId: String? = null,
    val showBannerCustomizer: Boolean = false
)

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CampaignRepository(
        CampaignDatabase.getInstance(application).campaignSaveDao()
    )

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var campaignLoopJob: Job? = null
    private var battleLoopJob: Job? = null

    @Volatile
    private var lastAutoSaveDay: Int = 0

    @Volatile
    private var mapJoystickDx: Float = 0f

    @Volatile
    private var mapJoystickDy: Float = 0f

    @Volatile
    private var battleJoystickDx: Float = 0f

    @Volatile
    private var battleJoystickDy: Float = 0f

    @Volatile
    private var battleAimAngle: Float? = null

    @Volatile
    private var battleBlocking: Boolean = false

    private val battleDiscreteEpoch = AtomicLong(0L)

    @Volatile
    private var pendingPartyIntent: String? = null

    @Volatile
    private var pendingIntentPartyId: String? = null

    @Volatile
    private var isCreatingCampaign: Boolean = false

    @Volatile
    private var isLaunchingBattle: Boolean = false

    init {
        SoundManager.init(application)
        viewModelScope.launch(Dispatchers.IO) {
            delay(500L)
            if (SoundManager.desiredMode == MusicMode.NONE) {
                SoundManager.setMusicMode(MusicMode.TITLE)
            }
            delay(3000L)
            try {
                CalradiaNavGraph.isWalkableLand(1600f, 1000f)
                delay(120L)
                WorldMath.prewarmCampaignTerrain()
                delay(150L)
                try { CampaignMap3DRenderer.prewarm() } catch (_: Throwable) {}
                delay(150L)
                try { PbrMaterialBank.prewarm(application) } catch (_: Throwable) {}
                delay(150L)
                try { MedievalModelLibrary.prewarm(application) } catch (_: Throwable) {}
                delay(150L)
                try { SkinnedModelBank.prewarmCommon(application) } catch (_: Throwable) {}
            } catch (_: Throwable) {
            }
        }
        viewModelScope.launch {
            repository.savedCampaigns.collect { saves ->
                _uiState.update { it.copy(savedCampaigns = saves) }
            }
        }
    }

    fun playUiClick() {
        SoundManager.playUiClick()
    }

    fun playTabSwitch() {
        SoundManager.playTabSwitch()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun toggleSoundMute() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val nextMute = !camp.soundMuted
            SoundManager.isMuted = nextMute
            state.copy(
                campaign = camp.copy(soundMuted = nextMute),
                statusMessage = if (nextMute) "Battle & UI sounds muted." else "Battle & UI sounds enabled."
            )
        }
    }

    fun goToTitle() {
        SoundManager.playUiClick()
        SoundManager.isPlayerMarching = false
        SoundManager.isInsideSettlement = false
        SoundManager.setMusicMode(MusicMode.TITLE)
        stopCampaignLoop()
        stopBattleLoop()
        mapJoystickDx = 0f
        mapJoystickDy = 0f
        _uiState.update {
            it.copy(
                screen = AppScreen.TITLE,
                activeSettlementId = null,
                activeProfession = null,
                pendingBriefing = null,
                activeBattle = null,
                activeTournament = null,
                lastBattleResult = null,
                activeSmithySettlementId = null,
                lastSmithyResultMessage = null,
                activeConversationNobleId = null,
                activeConversationPartyId = null,
                activeConversationCompanionId = null,
                showBannerCustomizer = false
            )
        }
    }

    fun openCharacterCreation() {
        SoundManager.playUiClick()
        _uiState.update { it.copy(screen = AppScreen.CHARACTER_CREATION) }
    }

    fun startNewCampaign(
        heroName: String,
        culture: CultureId,
        background: HeroBackground,
        sigil: BannerSigil,
        bannerColorHex: Long,
        stageIds: List<String> = emptyList(),
        age: Int = 22,
        isFemale: Boolean = false,
        skipTutorial: Boolean = false
    ) {
        if (isCreatingCampaign) return
        isCreatingCampaign = true
        viewModelScope.launch {
            try {
                val initial = withContext(Dispatchers.Default) {
                    val saveId = "camp_${UUID.randomUUID().toString().take(8)}"
                    val campaignName = "${heroName.ifBlank { "Alden" }}'s Chronicle"
                    WorldCatalog.createInitialCampaign(
                        saveId = saveId,
                        campaignName = campaignName,
                        heroName = heroName,
                        culture = culture,
                        background = background,
                        sigil = sigil,
                        bannerColorHex = bannerColorHex,
                        stageIds = stageIds,
                        startingAge = age,
                        isFemale = isFemale,
                        skipTutorial = skipTutorial
                    )
                }
                SoundManager.isMuted = initial.soundMuted
                SoundManager.isInsideSettlement = false
                SoundManager.isPlayerMarching = false
                SoundManager.playWarHorn()
                SoundManager.setMusicMode(MusicMode.CAMPAIGN)
                lastAutoSaveDay = initial.day
                _uiState.update {
                    it.copy(
                        screen = AppScreen.CAMPAIGN_MAP,
                        campaign = initial,
                        activeSettlementId = null,
                        activeProfession = null,
                        selectedPartyId = null,
                        pendingBriefing = null,
                        activeTournament = null,
                        lastBattleResult = null,
                        statusMessage = "Your banner is raised in ${culture.displayName}."
                    )
                }
                viewModelScope.launch { repository.saveCampaign(initial) }
                startCampaignLoop()
            } finally {
                isCreatingCampaign = false
            }
        }
    }

    fun loadSavedCampaign(saveId: String) {
        viewModelScope.launch {
            val loaded = repository.loadCampaign(saveId)
            if (loaded != null) {
                SoundManager.isMuted = loaded.soundMuted
                SoundManager.playUiClick()
                SoundManager.setMusicMode(MusicMode.CAMPAIGN)
                lastAutoSaveDay = loaded.day
                _uiState.update {
                    it.copy(
                        screen = AppScreen.CAMPAIGN_MAP,
                        campaign = loaded.copy(isPaused = false),
                        activeSettlementId = null,
                        pendingBriefing = null,
                        activeTournament = null,
                        lastBattleResult = null,
                        statusMessage = "Loaded ${loaded.campaignName} (Day ${loaded.day})."
                    )
                }
                startCampaignLoop()
            } else {
                _uiState.update { it.copy(statusMessage = "Failed to load saved chronicle.") }
            }
        }
    }

    fun deleteSavedCampaign(saveId: String) {
        viewModelScope.launch {
            repository.deleteCampaign(saveId)
        }
    }

    fun saveCurrentCampaign() {
        val current = _uiState.value.campaign ?: return
        viewModelScope.launch {
            repository.saveCampaign(current)
            SoundManager.playCoins()
            _uiState.update { it.copy(statusMessage = "Chronicle saved locally (Day ${current.day}).") }
        }
    }

    // ---- Cheat Button in Inventory ----

    fun cheatAddDenars(amount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            SoundManager.playCoins()
            val nextCamp = camp.copy(playerGold = camp.playerGold + amount)
            state.copy(
                campaign = nextCamp,
                statusMessage = "Cheat applied: +$amount Denars added to your treasury!"
            )
        }
    }

    // ---- Campaign Map Controls ----

    fun togglePause() {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(campaign = camp.copy(isPaused = !camp.isPaused, waitingInSettlementId = null))
        }
    }

    fun setTimeSpeed(speed: Int) {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(campaign = camp.copy(timeSpeed = speed, isPaused = false))
        }
    }

    fun updateMapJoystick(dx: Float, dy: Float) {
        mapJoystickDx = dx
        mapJoystickDy = dy
        val mag = hypot(dx, dy)
        val cur = _uiState.value
        val camp = cur.campaign ?: return
        if (mag > 0.12f) {
            pendingPartyIntent = null
            pendingIntentPartyId = null
            if (camp.isPaused || cur.selectedPartyId != null || camp.targetSettlementId != null || camp.targetPartyId != null || camp.waitingInSettlementId != null) {
                val (tx, ty) = CalradiaNavGraph.stepLandSafe(camp.playerX, camp.playerY, dx * 120f, dy * 120f)
                _uiState.update { state ->
                    val c = state.campaign ?: return@update state
                    state.copy(
                        selectedPartyId = null,
                        campaign = c.copy(
                            targetX = tx,
                            targetY = ty,
                            targetWaypoints = emptyList(),
                            targetSettlementId = null,
                            targetPartyId = null,
                            waitingInSettlementId = null,
                            isPaused = false
                        )
                    )
                }
            }
        } else if (camp.targetWaypoints.isEmpty() && camp.targetSettlementId == null && camp.targetPartyId == null) {
            _uiState.update { state ->
                val c = state.campaign ?: return@update state
                state.copy(
                    campaign = c.copy(
                        targetX = c.playerX,
                        targetY = c.playerY,
                        targetWaypoints = emptyList()
                    )
                )
            }
        }
    }

    fun marchToPoint(x: Float, y: Float) {
        SoundManager.playMapMarch()
        pendingPartyIntent = null
        pendingIntentPartyId = null
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, x, y)
            val endPt = route.lastOrNull() ?: MapWaypoint(x, y)
            state.copy(
                selectedPartyId = null,
                campaign = camp.copy(
                    targetX = endPt.x,
                    targetY = endPt.y,
                    targetWaypoints = route,
                    targetSettlementId = null,
                    targetPartyId = null,
                    waitingInSettlementId = null,
                    isPaused = false
                )
            )
        }
    }

    fun marchToSettlement(settlementId: String) {
        SoundManager.playMapMarch()
        pendingPartyIntent = null
        pendingIntentPartyId = null
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val s = camp.settlements.firstOrNull { it.id == settlementId } ?: return@update state
            if (hypot(camp.playerX - s.x, camp.playerY - s.y) < 46f) {
                SoundManager.playTabSwitch()
                SoundManager.isInsideSettlement = true
                SoundManager.isPlayerMarching = false
                val (cargoCamp, cargoMsg) = QuestAndStoryEngine.checkCargoArrival(camp, s.id)
                return@update state.copy(
                    screen = AppScreen.SETTLEMENT,
                    activeSettlementId = s.id,
                    campaign = cargoCamp.copy(isPaused = true, waitingInSettlementId = null),
                    statusMessage = cargoMsg ?: state.statusMessage
                )
            }
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, s.x, s.y)
            val endPt = route.lastOrNull() ?: MapWaypoint(s.x, s.y)
            state.copy(
                selectedPartyId = null,
                campaign = camp.copy(
                    targetX = endPt.x,
                    targetY = endPt.y,
                    targetWaypoints = route,
                    targetSettlementId = s.id,
                    targetPartyId = null,
                    waitingInSettlementId = null,
                    isPaused = false
                )
            )
        }
    }

    fun enterSettlementDirectly(settlementId: String) {
        SoundManager.playTabSwitch()
        SoundManager.isInsideSettlement = true
        SoundManager.isPlayerMarching = false
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (cargoCamp, cargoMsg) = QuestAndStoryEngine.checkCargoArrival(camp, settlementId)
            if (cargoMsg != null) SoundManager.playCoins()
            state.copy(
                screen = AppScreen.SETTLEMENT,
                activeSettlementId = settlementId,
                selectedPartyId = null,
                campaign = cargoCamp.copy(isPaused = true, waitingInSettlementId = null),
                statusMessage = cargoMsg ?: state.statusMessage
            )
        }
    }

    fun toggleRestInSettlement(settlementId: String) {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val isRestingNow = camp.waitingInSettlementId == settlementId && !camp.isPaused
            if (isRestingNow) {
                state.copy(
                    campaign = camp.copy(isPaused = true, waitingInSettlementId = null),
                    statusMessage = "Resting paused — settlement time is stopped."
                )
            } else {
                state.copy(
                    campaign = camp.copy(
                        isPaused = false,
                        waitingInSettlementId = settlementId,
                        timeSpeed = camp.timeSpeed.coerceAtLeast(2)
                    ),
                    statusMessage = "Resting in settlement — time runs while your party heals."
                )
            }
        }
    }

    fun selectOrChaseParty(partyId: String) {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val p = camp.worldParties.firstOrNull { it.id == partyId } ?: return@update state
            state.copy(selectedPartyId = p.id)
        }
    }

    fun clearSelectedParty() {
        SoundManager.playUiClick()
        _uiState.update { it.copy(selectedPartyId = null) }
    }

    fun chaseParty(partyId: String) {
        SoundManager.playMapMarch()
        pendingPartyIntent = null
        pendingIntentPartyId = null
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val p = camp.worldParties.firstOrNull { it.id == partyId } ?: return@update state
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, p.x, p.y)
            state.copy(
                selectedPartyId = null,
                campaign = camp.copy(
                    targetX = p.x,
                    targetY = p.y,
                    targetWaypoints = route,
                    targetPartyId = p.id,
                    targetSettlementId = null,
                    waitingInSettlementId = null,
                    isPaused = false
                )
            )
        }
    }

    fun waitInSettlement(settlementId: String) {
        SoundManager.isInsideSettlement = true
        SoundManager.isPlayerMarching = false
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(
                screen = AppScreen.CAMPAIGN_MAP,
                activeSettlementId = null,
                activeProfession = null,
                campaign = camp.copy(
                    waitingInSettlementId = settlementId,
                    isPaused = false,
                    timeSpeed = 3
                ),
                statusMessage = "Waiting in settlement to heal wounded & pass time..."
            )
        }
    }

    fun closeSubScreenToMap() {
        SoundManager.playUiClick()
        SoundManager.isInsideSettlement = false
        SoundManager.setMusicMode(MusicMode.CAMPAIGN)
        _uiState.update { state ->
            val camp = state.campaign
            state.copy(
                screen = AppScreen.CAMPAIGN_MAP,
                activeSettlementId = null,
                activeProfession = null,
                pendingBriefing = null,
                activeTournament = null,
                lastBattleResult = null,
                activeSmithySettlementId = null,
                lastSmithyResultMessage = null,
                activeConversationNobleId = null,
                activeConversationPartyId = null,
                activeConversationCompanionId = null,
                showBannerCustomizer = false,
                campaign = camp?.copy(isPaused = false, waitingInSettlementId = null)
            )
        }
    }

    fun openPartyAndClan(tabIndex: Int = 0) {
        SoundManager.playTabSwitch()
        SoundManager.isInsideSettlement = false
        SoundManager.isPlayerMarching = false
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(
                screen = AppScreen.PARTY_AND_CLAN,
                initialRosterTab = tabIndex,
                campaign = camp.copy(isPaused = false)
            )
        }
    }

    fun openEncyclopedia() {
        SoundManager.playTabSwitch()
        SoundManager.isInsideSettlement = false
        SoundManager.isPlayerMarching = false
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(
                screen = AppScreen.ENCYCLOPEDIA,
                campaign = camp.copy(isPaused = false)
            )
        }
    }

    fun locatePointOnMap(x: Float, y: Float) {
        SoundManager.playUiClick()
        SoundManager.isInsideSettlement = false
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(
                screen = AppScreen.CAMPAIGN_MAP,
                activeSettlementId = null,
                pendingFocusCoords = x to y,
                campaign = camp.copy(isPaused = false)
            )
        }
    }

    fun clearPendingFocusCoords() {
        _uiState.update { it.copy(pendingFocusCoords = null) }
    }

    // ---- Settlement Actions ----

    fun buyTradeGood(settlementId: String, good: TradeGoodId, qty: Int = 1) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val sIdx = camp.settlements.indexOfFirst { it.id == settlementId }
            if (sIdx < 0) return@update state
            val s = camp.settlements[sIdx]
            val entry = s.market[good.name] ?: return@update state
            val rel = camp.clan.relationWithFactions[s.factionId] ?: 0
            val unitPrice = EconomyEngine.calculateBuyPrice(entry, camp.hero.trade, camp.hero.culture, rel)
            val actualQty = minOf(qty, entry.stock, camp.playerGold / unitPrice.coerceAtLeast(1))
            if (actualQty <= 0) {
                return@update state.copy(statusMessage = "Not enough Denars or stock!")
            }

            SoundManager.playCoins()
            val updatedMarket = s.market.toMutableMap()
            updatedMarket[good.name] = entry.copy(stock = entry.stock - actualQty)
            val updatedSettlement = EconomyEngine.recalculateMarketPrices(s.copy(market = updatedMarket))
            val nextSettlements = camp.settlements.toMutableList().also { it[sIdx] = updatedSettlement }

            val nextGoods = camp.inventoryGoods.toMutableMap()
            nextGoods[good.name] = (nextGoods[good.name] ?: 0) + actualQty

            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold - actualQty * unitPrice,
                    inventoryGoods = nextGoods,
                    settlements = nextSettlements
                )
            )
        }
    }

    fun sellTradeGood(settlementId: String, good: TradeGoodId, qty: Int = 1) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val sIdx = camp.settlements.indexOfFirst { it.id == settlementId }
            if (sIdx < 0) return@update state
            val s = camp.settlements[sIdx]
            val entry = s.market[good.name] ?: return@update state
            val owned = campaignOwned(camp, good)
            val actualQty = minOf(qty, owned)
            if (actualQty <= 0) return@update state

            SoundManager.playCoins()
            val rel = camp.clan.relationWithFactions[s.factionId] ?: 0
            val unitPrice = EconomyEngine.calculateSellPrice(entry, camp.hero.trade, camp.hero.culture, rel)

            val updatedMarket = s.market.toMutableMap()
            updatedMarket[good.name] = entry.copy(stock = entry.stock + actualQty)
            val updatedSettlement = EconomyEngine.recalculateMarketPrices(s.copy(market = updatedMarket))
            val nextSettlements = camp.settlements.toMutableList().also { it[sIdx] = updatedSettlement }

            val nextGoods = camp.inventoryGoods.toMutableMap()
            val left = owned - actualQty
            if (left <= 0) nextGoods.remove(good.name) else nextGoods[good.name] = left

            var bonusGold = 0
            var bonusRenown = 0
            var completedNobleIds = emptySet<String>()
            var boostedSettlementIds = emptySet<String>()
            val nextQuests = camp.activeQuests.mapNotNull { q ->
                if (q.type == QuestType.DELIVER_GRAIN && q.giverSettlementId == settlementId && good.name == q.targetFactionOrGoodId) {
                    val newProg = q.progress + actualQty
                    if (newProg >= q.targetCount) {
                        bonusGold += q.rewardGold
                        bonusRenown += q.rewardRenown
                        q.giverNobleId?.let { completedNobleIds = completedNobleIds + it }
                        if (q.giverNotableName != null) boostedSettlementIds = boostedSettlementIds + settlementId
                        null
                    } else q.copy(progress = newProg)
                } else q
            }

            val finalNobles = if (completedNobleIds.isEmpty()) camp.nobles else camp.nobles.map { n ->
                if (n.id in completedNobleIds) n.copy(favorWithPlayer = (n.favorWithPlayer + 14).coerceAtMost(100)) else n
            }
            val finalSettlements = if (boostedSettlementIds.isEmpty()) nextSettlements else nextSettlements.map { st ->
                if (st.id in boostedSettlementIds) st.copy(prosperity = st.prosperity + 15, loyalty = (st.loyalty + 4).coerceAtMost(100)) else st
            }

            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold + actualQty * unitPrice + bonusGold,
                    inventoryGoods = nextGoods,
                    settlements = finalSettlements,
                    nobles = finalNobles,
                    activeQuests = nextQuests,
                    hero = camp.hero.copy(fame = camp.hero.fame + bonusRenown),
                    clan = camp.clan.copy(renown = camp.clan.renown + bonusRenown)
                ),
                statusMessage = if (bonusGold > 0) "Quest completed! +$bonusGold Denars, +$bonusRenown Fame!" else null
            )
        }
    }

    private fun campaignOwned(camp: CampaignState, good: TradeGoodId): Int =
        camp.inventoryGoods[good.name] ?: 0

    fun buyAndEquipItem(itemId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val item = WorldCatalog.findEquipment(camp, itemId) ?: return@update state
            if (itemId in camp.ownedEquipmentIds) {
                SoundManager.playUiClick()
                return@update state.copy(campaign = equipOwnedItem(camp, item), statusMessage = "Equipped ${item.name}!")
            }
            if (camp.playerGold < item.price) {
                return@update state.copy(statusMessage = "Need ${item.price} Denars for ${item.name}.")
            }
            SoundManager.playCoins()
            val updated = equipOwnedItem(
                camp.copy(
                    playerGold = camp.playerGold - item.price,
                    ownedEquipmentIds = camp.ownedEquipmentIds + itemId
                ),
                item
            )
            state.copy(campaign = updated, statusMessage = "Equipped ${item.name}!")
        }
    }

    private fun equipOwnedItem(camp: CampaignState, item: EquipmentItem): CampaignState {
        val h = camp.hero
        val nextHero = when (item.slot) {
            EquipmentSlot.WEAPON -> h.copy(weaponId = item.id)
            EquipmentSlot.ARMOR -> h.copy(armorId = item.id)
            EquipmentSlot.SHIELD -> h.copy(shieldId = item.id)
            EquipmentSlot.MOUNT -> h.copy(mountId = item.id)
        }
        return camp.copy(hero = nextHero)
    }

    fun recruitTroop(settlementId: String, troopId: String, fromMercenaries: Boolean = false) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val troop = WorldCatalog.troops[troopId] ?: return@update state
            val currentSize = CampaignEngine.totalPartySize(camp.playerTroops)
            val limit = CampaignEngine.calculatePartyLimit(camp)
            if (currentSize >= limit) {
                return@update state.copy(statusMessage = "Party is at max capacity ($limit)!")
            }
            if (camp.playerGold < troop.recruitCost) {
                return@update state.copy(statusMessage = "Need ${troop.recruitCost} Denars to recruit ${troop.name}.")
            }
            val sIdx = camp.settlements.indexOfFirst { it.id == settlementId }
            if (sIdx < 0) return@update state
            val s = camp.settlements[sIdx]

            val updatedSettlement = if (fromMercenaries) {
                val mercs = s.tavernMercenaries.mapNotNull { st ->
                    if (st.troopId == troopId && st.healthyCount > 0) {
                        if (st.healthyCount - 1 <= 0) null else st.copy(healthyCount = st.healthyCount - 1)
                    } else st
                }
                s.copy(tavernMercenaries = mercs)
            } else {
                val pool = s.recruitPool.toMutableMap()
                val avail = pool[troopId] ?: 0
                if (avail <= 0) return@update state
                pool[troopId] = avail - 1
                s.copy(recruitPool = pool)
            }

            SoundManager.playOrderDrum()
            val nextSettlements = camp.settlements.toMutableList().also { it[sIdx] = updatedSettlement }
            val troopMap = camp.playerTroops.associateBy { it.troopId }.toMutableMap()
            val ex = troopMap[troopId]
            troopMap[troopId] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + 1) else PartyTroopStack(troopId, 1)

            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold - troop.recruitCost,
                    playerTroops = troopMap.values.toList(),
                    settlements = nextSettlements
                )
            )
        }
    }

    fun hireCompanion(settlementId: String, companionId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val comp = WorldCatalog.findCommander(camp, companionId) ?: return@update state
            if (companionId in camp.clan.companionIds) {
                return@update state.copy(statusMessage = "${comp.name} is already under your banner.")
            }
            val maxCompanions = CampaignEngine.maxCompanionLimit(camp)
            if (camp.clan.companionIds.size >= maxCompanions) {
                return@update state.copy(statusMessage = "Current limit is $maxCompanions commander(s). Raise Clan Tier or Charisma!")
            }
            val settlement = camp.settlements.firstOrNull { it.id == settlementId } ?: return@update state
            if (companionId !in settlement.tavernCompanionIds) {
                return@update state.copy(statusMessage = "${comp.name} is not currently staying in ${settlement.name}'s Tavern.")
            }
            val cost = comp.hireCost
            if (camp.playerGold < cost) {
                return@update state.copy(statusMessage = "Need $cost Denars to hire ${comp.name}.")
            }
            SoundManager.playCoins()
            val nextSettlements = camp.settlements.map { s ->
                s.copy(tavernCompanionIds = s.tavernCompanionIds - companionId)
            }
            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold - cost,
                    settlements = nextSettlements,
                    clan = camp.clan.copy(companionIds = camp.clan.companionIds + companionId)
                ),
                statusMessage = "${comp.name} ${comp.epithet} joined as an NPC Commander!"
            )
        }
    }

    fun ransomAllPrisoners() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            if (camp.playerPrisoners.isEmpty()) return@update state
            SoundManager.playCoins()
            val chaMult = 1f + camp.hero.charisma * 0.04f
            val ransom = (camp.playerPrisoners.sumOf { p ->
                val tier = WorldCatalog.troops[p.troopId]?.tier ?: 1
                p.count * (18 + tier * 16)
            } * chaMult).roundToInt()
            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold + ransom,
                    playerPrisoners = emptyList()
                ),
                statusMessage = "Ransomed prisoners for +$ransom Denars."
            )
        }
    }

    fun recruitPrisoner(troopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            if (CampaignEngine.totalPartySize(camp.playerTroops) >= CampaignEngine.calculatePartyLimit(camp)) {
                return@update state.copy(statusMessage = "Party capacity full!")
            }
            camp.playerPrisoners.firstOrNull { it.troopId == troopId } ?: return@update state
            val nextPrisoners = camp.playerPrisoners.mapNotNull {
                if (it.troopId == troopId) {
                    if (it.count - 1 <= 0) null else it.copy(count = it.count - 1)
                } else it
            }
            val troopMap = camp.playerTroops.associateBy { it.troopId }.toMutableMap()
            val ex = troopMap[troopId]
            troopMap[troopId] = if (ex != null) ex.copy(healthyCount = ex.healthyCount + 1) else PartyTroopStack(troopId, 1)

            state.copy(
                campaign = camp.copy(
                    playerTroops = troopMap.values.toList(),
                    playerPrisoners = nextPrisoners,
                    playerMorale = (camp.playerMorale - 2).coerceAtLeast(10)
                ),
                statusMessage = "Recruited prisoner into your ranks."
            )
        }
    }

    fun buyWorkshop(settlementId: String, type: WorkshopType) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val s = camp.settlements.firstOrNull { it.id == settlementId } ?: return@update state
            val maxWorkshops = 1 + camp.clan.tier
            if (camp.clan.workshops.size >= maxWorkshops) {
                return@update state.copy(statusMessage = "Max $maxWorkshops workshop(s) at Clan Tier ${camp.clan.tier}.")
            }
            if (camp.playerGold < type.cost) {
                return@update state.copy(statusMessage = "Need ${type.cost} Denars to open a ${type.label}.")
            }
            SoundManager.playCoins()
            val ws = Workshop(
                id = "ws_${UUID.randomUUID().toString().take(6)}",
                type = type,
                townId = s.id,
                townName = s.name,
                dailyProfit = type.baseDailyProfit + (s.prosperity / 180)
            )
            state.copy(
                campaign = camp.copy(
                    playerGold = camp.playerGold - type.cost,
                    clan = camp.clan.copy(workshops = camp.clan.workshops + ws)
                ),
                statusMessage = "Opened ${type.label} in ${s.name} (+${ws.dailyProfit} Denars/day)!"
            )
        }
    }

    fun acceptTownQuest(settlementId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.acceptRichSettlementQuest(camp, settlementId)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun acceptTypedQuest(settlementId: String, type: QuestType) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.acceptRichSettlementQuest(camp, settlementId, type)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun gatherStoryClue(settlementId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.gatherStoryClueAtSettlement(camp, settlementId)
            if (out.success) SoundManager.playLevelUp() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun claimQuestReward(questId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.claimQuestReward(camp, questId)
            if (out.success) SoundManager.playCoins()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun completeOrSkipTutorial(skip: Boolean) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.completeTutorialStep(camp, skip)
            if (out.success) SoundManager.playLevelUp() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun establishClan() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.establishClanFromWanderer(camp)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun grantFiefToCompanion(settlementId: String, companionId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = DiplomacyEngine.grantFiefToCompanion(camp, settlementId, companionId)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    // ---- Dedicated Professions & Minigames ----

    fun openProfessionWork(kind: ProfessionKind) {
        SoundManager.playUiClick()
        _uiState.update { it.copy(activeProfession = kind) }
    }

    fun dismissProfessionWork() {
        _uiState.update { it.copy(activeProfession = null) }
    }

    fun completeProfessionWork(kind: ProfessionKind, goldEarned: Int, skill: BannerSkill, xpAmount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            SoundManager.playCoins()
            val rogCut = if (BannerlordProgressionEngine.hasPerk(camp.hero, "perk_rog_extort")) 1.20f else 1f
            val tradeCut = if (kind == ProfessionKind.CARGO_HAULER && BannerlordProgressionEngine.hasPerk(camp.hero, "perk_trd_artisan")) 1.25f else 1f
            val finalGold = (goldEarned * rogCut * tradeCut).roundToInt()
            val log = CampaignLogEntry(camp.day, "Worked as ${kind.title}: +${finalGold}g & +$xpAmount ${skill.title} XP.", LogCategory.TRADE)
            val withGold = camp.copy(
                playerGold = camp.playerGold + finalGold,
                hero = camp.hero.copy(fame = camp.hero.fame + 2),
                chronicle = (listOf(log) + camp.chronicle).take(40)
            )
            val afterXp = BannerlordProgressionEngine.grantSkillXp(withGold, skill, xpAmount, alsoHeroXp = xpAmount / 2)
            state.copy(
                campaign = afterXp,
                activeProfession = null,
                statusMessage = "${kind.title}: Earned +${finalGold} Denars & +${xpAmount} ${skill.title} XP!"
            )
        }
    }

    // ---- Troop Promotion & Bannerlord RPG Progression ----

    fun promoteTroop(fromId: String, toId: String, count: Int = 1) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            SoundManager.playOrderDrum()
            state.copy(campaign = CampaignEngine.promoteTroop(camp, fromId, toId, count))
        }
    }

    fun investAttribute(attribute: BannerAttribute) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val next = BannerlordProgressionEngine.investAttribute(camp, attribute)
            if (next != camp) SoundManager.playLevelUp()
            state.copy(campaign = next)
        }
    }

    fun investFocus(skill: BannerSkill) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val next = BannerlordProgressionEngine.investFocus(camp, skill)
            if (next != camp) SoundManager.playUiClick()
            state.copy(campaign = next)
        }
    }

    fun unlockPerk(perkId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = BannerlordProgressionEngine.unlockPerk(camp, perkId)
            if (next != camp) SoundManager.playLevelUp() else SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    fun assignClanRole(role: ClanRole, memberId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            SoundManager.playOrderDrum()
            state.copy(campaign = BannerlordProgressionEngine.assignClanRole(camp, role, memberId))
        }
    }

    // ---- Legacy, Marriage, Royal Elections & Noble Defections ----

    fun giftNoble(nobleId: String, gold: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.giftNoble(camp, nobleId, gold)
            if (out.success) SoundManager.playCoins()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun proposeMarriage(nobleId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.proposeMarriage(camp, nobleId)
            if (out.success) SoundManager.playMarriageBells() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun proposeMarriageWithTerms(
        nobleId: String,
        dowryGold: Int,
        subjectId: String,
        transferMode: MarriageTransferMode
    ) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.proposeMarriage(
                state = camp,
                targetNobleId = nobleId,
                dowryGold = dowryGold,
                subjectId = subjectId,
                transferMode = transferMode
            )
            if (out.success) SoundManager.playMarriageBells() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun resolveFiefDistribution(candidateId: String, influenceSpent: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (nextCamp, msg) = CampaignEngine.resolveFiefDistribution(camp, candidateId, influenceSpent)
            SoundManager.playVictoryFanfare()
            state.copy(campaign = nextCamp, statusMessage = msg)
        }
    }

    fun payCaptivityBribe() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (nextCamp, msg) = CampaignEngine.payCaptivityBribe(camp)
            SoundManager.playCoins()
            state.copy(campaign = nextCamp, statusMessage = msg)
        }
    }

    fun endureCaptivityEscape() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (nextCamp, msg) = CampaignEngine.endureCaptivityEscape(camp)
            SoundManager.playMapMarch()
            state.copy(campaign = nextCamp, statusMessage = msg)
        }
    }

    fun awaitCaptiveRescue() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (nextCamp, msg) = CampaignEngine.awaitCaptiveRescue(camp)
            if (nextCamp.pendingCaptivity == null) SoundManager.playVictoryFanfare() else SoundManager.playOrderDrum()
            state.copy(campaign = nextCamp, statusMessage = msg)
        }
    }

    fun attemptCaptiveEscape() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (nextCamp, msg) = CampaignEngine.attemptCaptiveEscape(camp)
            if (nextCamp.pendingCaptivity == null) SoundManager.playMapMarch() else SoundManager.playUiClick()
            state.copy(campaign = nextCamp, statusMessage = msg)
        }
    }

    fun openBannerCustomizer() {
        SoundManager.playUiClick()
        _uiState.update { it.copy(showBannerCustomizer = true) }
    }

    fun dismissBannerCustomizer() {
        SoundManager.playUiClick()
        _uiState.update { it.copy(showBannerCustomizer = false) }
    }

    fun customizeClanBanner(clanName: String, sigil: BannerSigil, primaryHex: Long, secondaryHex: Long) {
        SoundManager.playOrderDrum()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val cleanedName = clanName.trim().ifEmpty { camp.clan.clanName }
            val nextCamp = camp.copy(
                hero = camp.hero.copy(
                    sigil = sigil,
                    bannerColorHex = primaryHex,
                    bannerSecondaryColorHex = secondaryHex
                ),
                clan = camp.clan.copy(
                    clanName = cleanedName,
                    bannerSigil = sigil,
                    bannerSecondaryColorHex = secondaryHex
                )
            )
            state.copy(
                campaign = nextCamp,
                showBannerCustomizer = false,
                statusMessage = "Updated $cleanedName heraldry and clan banner!"
            )
        }
    }

    private fun checkNoblePhysicalPresence(
        st: GameUiState,
        camp: CampaignState,
        noble: NoblePerson,
        partyId: String?
    ): Pair<Boolean, String?> {
        if (noble.spouseNobleId == "PLAYER_HERO") return true to null
        val activeParty = (partyId ?: noble.partyId)?.let { pid ->
            camp.worldParties.firstOrNull { it.id == pid && it.defeatedUntilDay <= camp.day && it.totalHealthy > 0 }
        }
        if (activeParty != null && hypot(activeParty.x - camp.playerX, activeParty.y - camp.playerY) <= 105f) {
            return true to null
        }
        if (st.screen == AppScreen.SETTLEMENT && st.activeSettlementId != null && noble.currentLocationId == st.activeSettlementId) {
            return true to null
        }
        val captured = camp.aiHeldPrisoners.firstOrNull { it.prisonerNobleId == noble.id }
        if (captured != null) {
            return false to "${noble.title} ${noble.name} is held captive by ${captured.captorName}. Rescue them in battle first!"
        }
        val refSettlementId = noble.currentLocationId ?: noble.lastSeenSettlementId ?: noble.homeSettlementId
        val refSettlementName = camp.settlements.firstOrNull { it.id == refSettlementId }?.name ?: "Calradia"
        val msg = if (noble.currentLocationId != null) {
            "${noble.title} ${noble.name} is resting in $refSettlementName's Great Hall. Travel there to speak in person!"
        } else {
            "${noble.title} ${noble.name} is riding on campaign (last seen near $refSettlementName, Day ${noble.lastSeenDay}). Meet them in person!"
        }
        return false to msg
    }

    fun openConversationWithNoble(nobleId: String, partyId: String? = null) {
        val st = _uiState.value
        val camp = st.campaign ?: return
        val noble = camp.nobles.firstOrNull { it.id == nobleId } ?: return
        val (reachable, reason) = checkNoblePhysicalPresence(st, camp, noble, partyId)
        if (!reachable) {
            SoundManager.playUiClick()
            _uiState.update { it.copy(statusMessage = reason ?: "Must meet ${noble.name} in person to speak.") }
            return
        }
        SoundManager.playUiClick()
        _uiState.update { state ->
            state.copy(
                campaign = state.campaign?.copy(isPaused = true),
                activeConversationNobleId = nobleId,
                activeConversationPartyId = partyId,
                activeConversationCompanionId = null
            )
        }
    }

    fun openConversationWithCompanion(companionId: String) {
        val st = _uiState.value
        val camp = st.campaign ?: return
        val comp = WorldCatalog.findCommander(camp, companionId) ?: return
        val inSquad = companionId in camp.clan.companionIds
        val inCurrentTavern = st.screen == AppScreen.SETTLEMENT &&
            st.activeSettlementId != null &&
            camp.settlements.firstOrNull { it.id == st.activeSettlementId }?.tavernCompanionIds?.contains(companionId) == true
        if (!inSquad && !inCurrentTavern) {
            SoundManager.playUiClick()
            val locName = camp.settlements.firstOrNull { companionId in it.tavernCompanionIds }?.name
            val msg = if (locName != null) {
                "${comp.name} is staying at $locName's Tavern. Visit that town to speak with them."
            } else {
                "${comp.name} is traveling elsewhere across Calradia."
            }
            _uiState.update { it.copy(statusMessage = msg) }
            return
        }
        SoundManager.playUiClick()
        _uiState.update { state ->
            state.copy(
                campaign = state.campaign?.copy(isPaused = true),
                activeConversationNobleId = null,
                activeConversationPartyId = null,
                activeConversationCompanionId = companionId
            )
        }
    }

    fun openConversationWithWorldParty(partyId: String) {
        val camp = _uiState.value.campaign ?: return
        val party = camp.worldParties.firstOrNull { it.id == partyId } ?: return
        val dist = hypot(party.x - camp.playerX, party.y - camp.playerY)
        if (dist > 105f) {
            SoundManager.playMapMarch()
            pendingPartyIntent = "PARLEY"
            pendingIntentPartyId = party.id
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, party.x, party.y)
            _uiState.update {
                it.copy(
                    selectedPartyId = null,
                    campaign = camp.copy(
                        targetX = party.x,
                        targetY = party.y,
                        targetWaypoints = route,
                        targetPartyId = party.id,
                        targetSettlementId = null,
                        waitingInSettlementId = null,
                        isPaused = false
                    ),
                    statusMessage = "Riding up to parley with ${party.name}..."
                )
            }
            return
        }
        val cleanName = party.name.removeSuffix("'s Host").trim()
        val noble = camp.nobles.firstOrNull {
            it.alive && (it.partyId == party.id || it.name.equals(cleanName, ignoreCase = true) ||
                (it.factionId == party.factionId && cleanName.contains(it.name.split(" ").last(), ignoreCase = true)))
        } ?: camp.nobles.firstOrNull { it.alive && it.factionId == party.factionId }
        if (noble != null) {
            openConversationWithNoble(noble.id, party.id)
        } else {
            _uiState.update { it.copy(statusMessage = "${party.name} declines parley.") }
        }
    }

    fun dismissConversation() {
        SoundManager.playUiClick()
        _uiState.update {
            it.copy(
                activeConversationNobleId = null,
                activeConversationPartyId = null,
                activeConversationCompanionId = null
            )
        }
    }

    fun acceptQuestForNoble(nobleId: String, questType: QuestType) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.acceptQuestFromNoble(camp, nobleId, questType)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun acceptQuestFromNotable(settlementId: String, notable: SettlementNotable, questType: QuestType) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = QuestAndStoryEngine.acceptQuestFromNotable(camp, settlementId, notable, questType)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun acceptIncomingMarriageProposal() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.acceptIncomingMarriageProposal(camp)
            if (out.success) SoundManager.playMarriageBells() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun declineIncomingMarriageProposal() {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(campaign = LegacyAndPoliticsEngine.declineIncomingMarriageProposal(camp))
        }
    }

    fun dismissWeddingAnnouncement() {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            state.copy(campaign = LegacyAndPoliticsEngine.dismissWeddingAnnouncement(camp))
        }
    }

    fun persuadeNobleToDefect(nobleId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.persuadeNobleToDefect(camp, nobleId)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun castRoyalElectionVote(candidateId: String, influenceSpent: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.castRoyalElectionVote(camp, candidateId, influenceSpent)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playOrderDrum()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun continueAsHeir(heirId: String?) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.continueCampaignAsHeir(camp, heirId)
            SoundManager.playWarHorn()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    // ---- Bannerlord Smithy ----

    fun openSmithy(settlementId: String) {
        SoundManager.playUiClick()
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val prepared = SmithingEngine.ensureOrdersForTown(camp, settlementId)
            state.copy(
                campaign = prepared.copy(isPaused = true),
                activeSmithySettlementId = settlementId,
                lastSmithyResultMessage = null
            )
        }
    }

    fun dismissSmithy() {
        SoundManager.playUiClick()
        _uiState.update { it.copy(activeSmithySettlementId = null, lastSmithyResultMessage = null) }
    }

    fun buySmithingSupplies(material: SmithingMaterial, qty: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = SmithingEngine.buySmithingSupplies(camp, material, qty)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, lastSmithyResultMessage = out.message)
        }
    }

    fun refineSmithingMaterial(charId: String, recipeId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = SmithingEngine.refineMaterial(camp, charId, recipeId)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, lastSmithyResultMessage = out.message)
        }
    }

    fun smeltWeaponAtSmithy(charId: String, weaponId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = SmithingEngine.smeltWeapon(camp, charId, weaponId)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, lastSmithyResultMessage = out.message)
        }
    }

    fun forgeWeaponAtSmithy(
        charId: String,
        weaponClass: SmithingWeaponClass,
        partIds: List<String>,
        customName: String,
        sizeScale: Float
    ) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = SmithingEngine.forgeWeapon(camp, charId, weaponClass, partIds, customName, sizeScale)
            if (out.success) {
                if ((out.forgedQuality?.ordinal ?: 0) >= 3) SoundManager.playVictoryFanfare()
                else SoundManager.playLevelUp()
            } else {
                SoundManager.playUiClick()
            }
            state.copy(campaign = out.state, lastSmithyResultMessage = out.message)
        }
    }

    fun fulfillSmithingOrder(
        charId: String,
        townId: String,
        orderId: String,
        partIds: List<String>
    ) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = SmithingEngine.fulfillSmithingOrder(camp, charId, townId, orderId, partIds)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, lastSmithyResultMessage = out.message)
        }
    }

    // ---- Bannerlord Settlement Workshops & Caravans ----

    fun buyWorkshopPlot(townId: String, workshopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.buyWorkshopPlot(camp, townId, workshopId)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun convertWorkshopType(townId: String, workshopId: String, newType: WorkshopType) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.convertWorkshopType(camp, townId, workshopId, newType)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun toggleWorkshopWarehouse(townId: String, workshopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.toggleWorkshopWarehouseMode(camp, townId, workshopId)
            SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun depositWorkshopInput(townId: String, workshopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.depositInputToWarehouse(camp, townId, workshopId)
            if (out.success) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun collectWorkshopOutput(townId: String, workshopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.collectWarehouseOutput(camp, townId, workshopId)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun sellWorkshopPlot(townId: String, workshopId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.sellWorkshopPlot(camp, townId, workshopId)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun formCaravan(townId: String, companionId: String, isElite: Boolean) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.formCaravan(camp, townId, companionId, isElite)
            if (out.success) SoundManager.playMapMarch() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun recallCaravan(caravanId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = WorkshopAndCaravanEngine.recallCaravan(camp, caravanId)
            if (out.success) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    // ---- Serious Diplomacy & Kingdom Management ----

    fun joinFactionAsMercenary(factionId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val fac = camp.factions.firstOrNull { it.id == factionId } ?: return@update state
            SoundManager.playWarHorn()
            state.copy(
                campaign = camp.copy(
                    clan = camp.clan.copy(
                        allegianceType = AllegianceType.MERCENARY,
                        allegianceFactionId = fac.id
                    ),
                    chronicle = listOf(
                        CampaignLogEntry(camp.day, "${camp.clan.clanName} signed a mercenary banner with ${fac.name}.", LogCategory.POLITICS)
                    ) + camp.chronicle
                ),
                statusMessage = "Sworn as Mercenary Captain for ${fac.name}!"
            )
        }
    }

    fun swearVassalage(factionId: String) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            if (camp.clan.tier < 1 && camp.hero.fame < 60) {
                return@update state.copy(statusMessage = "Reach Clan Tier 1 or 60 Fame to swear Vassalage!")
            }
            val fac = camp.factions.firstOrNull { it.id == factionId } ?: return@update state
            SoundManager.playWarHorn()
            state.copy(
                campaign = camp.copy(
                    clan = camp.clan.copy(
                        allegianceType = AllegianceType.VASSAL,
                        allegianceFactionId = fac.id,
                        influence = camp.clan.influence + 25
                    ),
                    chronicle = listOf(
                        CampaignLogEntry(camp.day, "${camp.hero.name} swore fealty to ${fac.rulerName} of ${fac.name}.", LogCategory.POLITICS)
                    ) + camp.chronicle
                ),
                statusMessage = "You are now a Vassal of ${fac.name}!"
            )
        }
    }

    fun declareIndependenceOrFoundKingdom() {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            if (camp.clan.tier < 2 && camp.settlements.none { it.ownedByPlayer } && camp.hero.fame < 120) {
                return@update state.copy(statusMessage = "Reach Clan Tier 2, 120 Fame, or hold a Fief to proclaim your Kingdom!")
            }
            val playerKingdomId = "player_kingdom"
            val existing = camp.factions.any { it.id == playerKingdomId }
            val nextFactions = if (!existing) {
                camp.factions + Faction(
                    id = playerKingdomId,
                    name = "Kingdom of ${camp.hero.name}",
                    culture = camp.hero.culture,
                    colorHex = camp.hero.bannerColorHex,
                    rulerName = camp.hero.name,
                    sigil = camp.hero.sigil,
                    treasury = camp.playerGold
                )
            } else camp.factions

            SoundManager.playVictoryFanfare()
            state.copy(
                campaign = camp.copy(
                    factions = nextFactions,
                    hero = camp.hero.copy(fame = camp.hero.fame + 25),
                    clan = camp.clan.copy(
                        allegianceType = AllegianceType.RULER,
                        allegianceFactionId = playerKingdomId,
                        influence = camp.clan.influence + 35
                    ),
                    chronicle = listOf(
                        CampaignLogEntry(camp.day, "A new Sovereign Kingdom rises: Kingdom of ${camp.hero.name}!", LogCategory.POLITICS)
                    ) + camp.chronicle
                ),
                statusMessage = "Proclaimed the Kingdom of ${camp.hero.name}!"
            )
        }
    }

    fun sendDiplomaticGift(targetFactionId: String, goldAmount: Int) {
        applyDiplomacyOutcome { DiplomacyEngine.sendGift(it, targetFactionId, goldAmount) }
    }

    fun declareWarOnFaction(targetFactionId: String) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.dispatchDiplomaticEnvoy(it, targetFactionId, EnvoyPurpose.DECLARE_WAR)
            if (out.success) SoundManager.playWarHorn() else SoundManager.playUiClick()
            out
        }
    }

    fun proposePeaceWithFaction(targetFactionId: String) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.dispatchDiplomaticEnvoy(
                it,
                targetFactionId,
                EnvoyPurpose.PROPOSE_PEACE,
                com.example.engine.NegotiationDeal(pactRequest = com.example.engine.DiplomaticPactRequest.PEACE)
            )
            if (out.success) SoundManager.playMapMarch() else SoundManager.playUiClick()
            out
        }
    }

    fun proposeTreatyWithFaction(targetFactionId: String, stance: DiplomaticStance) {
        val req = when (stance) {
            DiplomaticStance.NON_AGGRESSION -> com.example.engine.DiplomaticPactRequest.NON_AGGRESSION
            DiplomaticStance.TRADE_PACT -> com.example.engine.DiplomaticPactRequest.TRADE_PACT
            DiplomaticStance.ALLIANCE -> com.example.engine.DiplomaticPactRequest.ALLIANCE
            DiplomaticStance.COALITION -> com.example.engine.DiplomaticPactRequest.COALITION
            DiplomaticStance.VASSAL -> com.example.engine.DiplomaticPactRequest.VASSALIZE
            DiplomaticStance.WAR -> com.example.engine.DiplomaticPactRequest.NONE
            DiplomaticStance.NEUTRAL -> com.example.engine.DiplomaticPactRequest.NONE
        }
        val purpose = if (stance == DiplomaticStance.WAR) EnvoyPurpose.DECLARE_WAR else EnvoyPurpose.TREATY_DEAL
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.dispatchDiplomaticEnvoy(
                it,
                targetFactionId,
                purpose,
                com.example.engine.NegotiationDeal(pactRequest = req)
            )
            if (out.success) SoundManager.playMapMarch() else SoundManager.playUiClick()
            out
        }
    }

    fun recruitRivalNoble(sourceFactionId: String) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.recruitRivalNoble(it, sourceFactionId)
            if (out.success) SoundManager.playVictoryFanfare()
            out
        }
    }

    fun toggleKingdomPolicy(policy: KingdomPolicy) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.toggleKingdomPolicy(it, policy)
            if (out.success) SoundManager.playOrderDrum()
            out
        }
    }

    fun assembleRoyalArmy() {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.assembleRoyalArmy(it)
            if (out.success) SoundManager.playWarHorn()
            out
        }
    }

    fun executeNegotiationDeal(targetFactionId: String, deal: com.example.engine.NegotiationDeal) {
        applyDiplomacyOutcome {
            val purpose = if (deal.pactRequest == com.example.engine.DiplomaticPactRequest.PEACE) {
                EnvoyPurpose.PROPOSE_PEACE
            } else {
                EnvoyPurpose.TREATY_DEAL
            }
            val out = DiplomacyEngine.dispatchDiplomaticEnvoy(it, targetFactionId, purpose, deal)
            if (out.success) SoundManager.playMapMarch() else SoundManager.playUiClick()
            out
        }
    }

    fun hireKingdomDiplomat(candidateId: String) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.hireKingdomDiplomat(it, candidateId)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            out
        }
    }

    fun resolveEnvoyResponse(accept: Boolean) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.resolveEnvoyResponse(it, accept)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playOrderDrum()
            out
        }
    }

    fun persuadeSovereignPolicy(
        nobleId: String,
        targetFactionId: String,
        intent: com.example.engine.SovereignPolicyIntent,
        giftGold: Int
    ) {
        applyDiplomacyOutcome {
            val out = DiplomacyEngine.persuadeSovereignPolicy(it, nobleId, targetFactionId, intent, giftGold)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            out
        }
    }

    fun castMarshalElectionVote(candidateId: String, influenceSpent: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.castMarshalElectionVote(camp, candidateId, influenceSpent)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playOrderDrum()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    fun issueStrategicOrder(
        orderType: StrategicOrderType,
        settlementId: String? = null,
        targetX: Float? = null,
        targetY: Float? = null
    ) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val out = LegacyAndPoliticsEngine.issueStrategicOrder(camp, orderType, settlementId, targetX, targetY)
            if (out.success) SoundManager.playWarHorn() else SoundManager.playUiClick()
            state.copy(campaign = out.state, statusMessage = out.message)
        }
    }

    // ---- Multi-Tier Treasury Management ----

    fun transferClanTreasury(toClan: Boolean, amount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = CampaignEngine.transferClanTreasury(camp, toClan, amount)
            if (next != camp) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    fun manageKingdomTreasury(deposit: Boolean, amount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = CampaignEngine.manageKingdomTreasury(camp, deposit, amount)
            if (next != camp) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    fun contributeToFactionTreasury(factionId: String, amount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = CampaignEngine.contributeToFactionTreasury(camp, factionId, amount)
            if (next != camp) SoundManager.playCoins() else SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    fun setKingdomTaxRate(pct: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = CampaignEngine.setKingdomTaxRate(camp, pct)
            SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    fun allocateTreasuryStipend(partyId: String, amount: Int) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val (next, msg) = CampaignEngine.allocateTreasuryStipend(camp, partyId, amount)
            if (next != camp) SoundManager.playOrderDrum() else SoundManager.playUiClick()
            state.copy(campaign = next, statusMessage = msg)
        }
    }

    private fun applyDiplomacyOutcome(block: (CampaignState) -> DiplomacyEngine.DiplomacyOutcome) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val outcome = block(camp)
            state.copy(
                campaign = outcome.state,
                statusMessage = outcome.message
            )
        }
    }

    // ---- NPC Commanders & Captured Lords (Bannerlord Strategic Depth) ----

    fun assignFormationCaptain(companionId: String, formation: TroopFormation?) {
        SoundManager.playOrderDrum()
        applyCommanderOutcome { CommanderAndPrisonerEngine.assignFormationCaptain(it, companionId, formation) }
    }

    fun dispatchCommanderParty(companionId: String) {
        SoundManager.playWarHorn()
        applyCommanderOutcome { CommanderAndPrisonerEngine.dispatchCommanderParty(it, companionId) }
    }

    fun recallCommanderParty(companionId: String) {
        SoundManager.playMapMarch()
        applyCommanderOutcome { CommanderAndPrisonerEngine.recallCommanderParty(it, companionId) }
    }

    fun ransomCapturedLord(lordId: String) {
        SoundManager.playCoins()
        applyCommanderOutcome { CommanderAndPrisonerEngine.ransomCapturedLord(it, lordId) }
    }

    fun releaseCapturedLord(lordId: String) {
        SoundManager.playVictoryFanfare()
        applyCommanderOutcome { CommanderAndPrisonerEngine.releaseCapturedLord(it, lordId) }
    }

    fun persuadeCapturedLord(lordId: String) {
        applyCommanderOutcome {
            val out = CommanderAndPrisonerEngine.persuadeCapturedLord(it, lordId)
            if (out.success) SoundManager.playVictoryFanfare() else SoundManager.playUiClick()
            out
        }
    }

    fun executeCapturedLord(lordId: String) {
        SoundManager.playDefeatToll()
        applyCommanderOutcome { CommanderAndPrisonerEngine.executeCapturedLord(it, lordId) }
    }

    private fun applyCommanderOutcome(block: (CampaignState) -> CommanderAndPrisonerEngine.ActionOutcome) {
        _uiState.update { state ->
            val camp = state.campaign ?: return@update state
            val outcome = block(camp)
            state.copy(
                campaign = outcome.state,
                statusMessage = outcome.message
            )
        }
    }

    // ---- Bannerlord Multi-Round Arena Tournaments ----

    fun openTournamentLobby(settlementId: String) {
        val camp = _uiState.value.campaign ?: return
        val town = camp.settlements.firstOrNull { it.id == settlementId } ?: return
        val prizes = listOf("ar_noble_plate", "wp_imperial_lance", "mt_royal_destrier", "wp_highland_bow", "ar_lamellar")
        val prizeId = prizes.random()
        val session = TournamentSession(
            townId = town.id,
            townName = town.name,
            round = 1,
            loadout = TournamentLoadout.entries.random(),
            prizeItemId = prizeId,
            prizeGold = 1200 + camp.hero.fame / 3,
            prizeFame = 24
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.TOURNAMENT,
                activeTournament = session,
                campaign = camp.copy(isPaused = true)
            )
        }
    }

    fun setTournamentBet(amount: Int) {
        _uiState.update { state ->
            val session = state.activeTournament ?: return@update state
            val camp = state.campaign ?: return@update state
            val clamped = amount.coerceIn(0, camp.playerGold)
            state.copy(activeTournament = session.copy(currentBet = clamped))
        }
    }

    fun startTournamentRound() {
        val st = _uiState.value
        val camp = st.campaign ?: return
        val session = st.activeTournament ?: return
        if (camp.playerGold < session.currentBet) {
            _uiState.update { it.copy(statusMessage = "Not enough Denars for that wager!") }
            return
        }
        SoundManager.playWarHorn()
        SoundManager.setMusicMode(MusicMode.BATTLE)
        battleJoystickDx = 0f
        battleJoystickDy = 0f
        battleAimAngle = null
        battleBlocking = false
        battleDiscreteEpoch.incrementAndGet()
        val updatedCamp = camp.copy(playerGold = camp.playerGold - session.currentBet)
        val battle = BattleEngine.createTournamentRoundBattle(updatedCamp, session)
        _uiState.update {
            it.copy(
                screen = AppScreen.BATTLE,
                campaign = updatedCamp,
                activeTournament = session.copy(awaitingRoundStart = false),
                activeBattle = battle,
                lastBattleResult = null
            )
        }
        startBattleLoop()
    }

    fun exitTournamentLobby() {
        SoundManager.playUiClick()
        val session = _uiState.value.activeTournament
        _uiState.update {
            it.copy(
                screen = if (session != null) AppScreen.SETTLEMENT else AppScreen.CAMPAIGN_MAP,
                activeSettlementId = session?.townId,
                activeTournament = null
            )
        }
    }

    // ---- Battles & Sieges ----

    fun startSiegeAssault(settlementId: String) {
        val camp = _uiState.value.campaign ?: return
        val s = camp.settlements.firstOrNull { it.id == settlementId } ?: return
        val (allyTroops, allyNames) = CampaignEngine.gatherNearbyAlliedReinforcements(camp, extraRadius = 50f)
        val allyPower = CampaignEngine.calculatePartyPower(allyTroops)
        val briefing = BattleBriefing(
            battleType = BattleType.SIEGE_ASSAULT,
            enemyName = "Garrison of ${s.name}",
            enemyPartyId = null,
            settlementId = s.id,
            enemyFactionId = s.factionId,
            enemyTroops = s.garrison,
            enemyTotalPower = (CampaignEngine.calculatePartyPower(s.garrison) * 1.15f).toInt(),
            playerTotalPower = CampaignEngine.calculatePartyPower(camp.playerTroops) +
                CampaignEngine.calculateHeroPower(camp.hero, camp.forgedWeapons) + allyPower,
            canRetreat = true,
            alliedTroops = allyTroops,
            alliedLordNames = allyNames,
            biome = WorldMath.resolveBattleBiome(s.x, s.y),
            terrainSeed = WorldMath.terrainSeedForLocation(s.x, s.y)
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.CAMPAIGN_MAP,
                activeSettlementId = null,
                activeProfession = null,
                pendingBriefing = briefing
            )
        }
    }

    fun launchSiegeDefense(settlementId: String) {
        val camp = _uiState.value.campaign ?: return
        val s = camp.settlements.firstOrNull { it.id == settlementId } ?: return
        val enemyFac = camp.factions.firstOrNull { it.id == s.besiegerFactionId }
        val cul = enemyFac?.culture ?: CultureId.VLANDIR
        val besiegers = WorldCatalog.buildCultureGarrrison(cul, 55)
        val (allyTroops, allyNames) = CampaignEngine.gatherNearbyAlliedReinforcements(camp, extraRadius = 50f)
        val allyPower = CampaignEngine.calculatePartyPower(allyTroops)
        val briefing = BattleBriefing(
            battleType = BattleType.SIEGE_DEFENSE,
            enemyName = "${enemyFac?.name ?: "Besieging Host"} outside ${s.name}",
            enemyPartyId = null,
            settlementId = s.id,
            enemyFactionId = s.besiegerFactionId,
            enemyTroops = besiegers,
            enemyTotalPower = CampaignEngine.calculatePartyPower(besiegers),
            playerTotalPower = CampaignEngine.calculatePartyPower(camp.playerTroops) +
                CampaignEngine.calculatePartyPower(s.garrison) +
                CampaignEngine.calculateHeroPower(camp.hero, camp.forgedWeapons) + allyPower,
            canRetreat = true,
            alliedTroops = allyTroops,
            alliedLordNames = allyNames,
            biome = WorldMath.resolveBattleBiome(s.x, s.y),
            terrainSeed = WorldMath.terrainSeedForLocation(s.x, s.y)
        )
        SoundManager.playWarHorn()
        _uiState.update {
            it.copy(
                campaign = camp.copy(isPaused = true),
                pendingBriefing = briefing
            )
        }
    }

    fun engageSelectedWorldParty(partyId: String) {
        raidOrAttackParty(partyId)
    }

    fun raidOrAttackParty(partyId: String) {
        val camp = _uiState.value.campaign ?: return
        val p = camp.worldParties.firstOrNull { it.id == partyId } ?: return
        val dist = hypot(p.x - camp.playerX, p.y - camp.playerY)
        if (dist > 95f) {
            SoundManager.playMapMarch()
            pendingPartyIntent = "RAID"
            pendingIntentPartyId = p.id
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, p.x, p.y)
            _uiState.update {
                it.copy(
                    selectedPartyId = null,
                    campaign = camp.copy(
                        targetX = p.x,
                        targetY = p.y,
                        targetWaypoints = route,
                        targetPartyId = p.id,
                        targetSettlementId = null,
                        waitingInSettlementId = null,
                        isPaused = false
                    ),
                    statusMessage = "Marching to intercept & engage ${p.name}..."
                )
            }
            return
        }
        SoundManager.playWarHorn()
        val hostile = CampaignEngine.isHostileToFaction(camp, p.factionId)
        val updatedCamp = if (!hostile && p.factionId != null) {
            val actDesc = if (p.type == WorldPartyType.CARAVAN) "Raided ${p.name}" else "Attacked ${p.name}"
            CampaignEngine.applyHostileActOnFaction(camp, p.factionId, actDesc)
        } else camp
        val (allyTroops, allyNames) = CampaignEngine.gatherNearbyAlliedReinforcements(updatedCamp)
        val allyPower = CampaignEngine.calculatePartyPower(allyTroops)

        val briefing = BattleBriefing(
            battleType = if (p.type == WorldPartyType.BANDIT) BattleType.BANDIT_AMBUSH else BattleType.FIELD_BATTLE,
            enemyName = p.name,
            enemyPartyId = p.id,
            settlementId = null,
            enemyFactionId = p.factionId,
            enemyTroops = p.troops,
            enemyTotalPower = CampaignEngine.calculatePartyPower(p.troops),
            playerTotalPower = CampaignEngine.calculatePartyPower(updatedCamp.playerTroops) +
                CampaignEngine.calculateHeroPower(updatedCamp.hero, updatedCamp.forgedWeapons) + allyPower,
            alliedTroops = allyTroops,
            alliedLordNames = allyNames,
            biome = WorldMath.resolveBattleBiome(p.x, p.y),
            terrainSeed = WorldMath.terrainSeedForLocation(p.x, p.y)
        )
        _uiState.update {
            it.copy(
                campaign = updatedCamp.copy(isPaused = true),
                pendingBriefing = briefing,
                selectedPartyId = null
            )
        }
    }

    fun extortCaravan(partyId: String) {
        val camp = _uiState.value.campaign ?: return
        val p = camp.worldParties.firstOrNull { it.id == partyId } ?: return
        val dist = hypot(p.x - camp.playerX, p.y - camp.playerY)
        if (dist > 95f) {
            SoundManager.playMapMarch()
            pendingPartyIntent = "EXTORT"
            pendingIntentPartyId = p.id
            val route = CalradiaNavGraph.findLandRoute(camp.playerX, camp.playerY, p.x, p.y)
            _uiState.update {
                it.copy(
                    selectedPartyId = null,
                    campaign = camp.copy(
                        targetX = p.x,
                        targetY = p.y,
                        targetWaypoints = route,
                        targetPartyId = p.id,
                        targetSettlementId = null,
                        waitingInSettlementId = null,
                        isPaused = false
                    ),
                    statusMessage = "Pursuing ${p.name} to demand a road toll..."
                )
            }
            return
        }
        val outcome = CampaignEngine.extortCaravan(camp, partyId)
        if (outcome.succeeded) {
            SoundManager.playCoins()
        } else {
            SoundManager.playWarHorn()
        }
        _uiState.update {
            it.copy(
                campaign = outcome.state,
                selectedPartyId = null,
                pendingBriefing = outcome.fallbackBriefing,
                statusMessage = outcome.message
            )
        }
    }

    fun launchLiveBattle(briefing: BattleBriefing) {
        val camp = _uiState.value.campaign ?: return
        if (isLaunchingBattle) return
        isLaunchingBattle = true
        SoundManager.playWarHorn()
        SoundManager.setMusicMode(MusicMode.BATTLE)
        battleJoystickDx = 0f
        battleJoystickDy = 0f
        battleAimAngle = null
        battleBlocking = false
        battleDiscreteEpoch.incrementAndGet()
        val pausedCamp = camp.copy(isPaused = true)
        viewModelScope.launch {
            try {
                val battle = withContext(Dispatchers.Default) {
                    BattleEngine.createBattle(pausedCamp, briefing)
                }
                _uiState.update {
                    it.copy(
                        screen = AppScreen.BATTLE,
                        activeSettlementId = null,
                        pendingBriefing = null,
                        lastBattleResult = null,
                        activeBattle = battle,
                        campaign = pausedCamp
                    )
                }
                startBattleLoop()
            } finally {
                isLaunchingBattle = false
            }
        }
    }

    fun autoResolvePendingBattle() {
        val state = _uiState.value
        val camp = state.campaign ?: return
        val briefing = state.pendingBriefing ?: return
        val result = CampaignEngine.autoResolveBattle(camp, briefing)
        if (result.victory) SoundManager.playVictoryFanfare() else SoundManager.playDefeatToll()
        val updatedCamp = CampaignEngine.applyBattleResult(camp, result)
        _uiState.update {
            it.copy(
                campaign = updatedCamp,
                pendingBriefing = null,
                lastBattleResult = result
            )
        }
        viewModelScope.launch { repository.saveCampaign(updatedCamp) }
    }

    fun dismissBattleResult() {
        SoundManager.playUiClick()
        SoundManager.setMusicMode(MusicMode.CAMPAIGN)
        _uiState.update {
            it.copy(
                screen = AppScreen.CAMPAIGN_MAP,
                activeBattle = null,
                lastBattleResult = null
            )
        }
    }

    // ---- Real-Time 2D Battle Controls ----

    fun updateBattleJoystick(dx: Float, dy: Float) {
        battleJoystickDx = dx
        battleJoystickDy = dy
        val b = _uiState.value.activeBattle ?: return
        if (b.isPaused || b.isDeploymentPhase) {
            _uiState.update { state ->
                val cur = state.activeBattle ?: return@update state
                state.copy(activeBattle = cur.copy(joystickDx = dx, joystickDy = dy))
            }
        }
    }

    fun updateBattleAimAngle(aimAngleRad: Float?) {
        if (battleAimAngle == aimAngleRad) return
        battleAimAngle = aimAngleRad
        val b = _uiState.value.activeBattle ?: return
        if (b.isPaused || b.isDeploymentPhase) {
            _uiState.update { state ->
                val cur = state.activeBattle ?: return@update state
                if (cur.heroAimAngle == aimAngleRad) return@update state
                state.copy(activeBattle = cur.copy(heroAimAngle = aimAngleRad))
            }
        }
    }

    fun setBattleBlocking(blocking: Boolean) {
        battleBlocking = blocking
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = b.copy(heroBlocking = blocking))
        }
    }

    fun playerBattleAttack() {
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = BattleEngine.triggerPlayerAttack(b.copy(heroAimAngle = battleAimAngle, joystickDx = battleJoystickDx, joystickDy = battleJoystickDy)))
        }
    }

    fun playerBattlePowerStrike() {
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = BattleEngine.triggerPlayerPowerStrike(b.copy(heroAimAngle = battleAimAngle, joystickDx = battleJoystickDx, joystickDy = battleJoystickDy)))
        }
    }

    fun playerBattleRally() {
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = BattleEngine.triggerRallyHorn(b))
        }
    }

    fun selectFormation(selection: FormationSelection) {
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = b.copy(selectedFormation = selection))
        }
    }

    fun issueFormationOrder(order: FormationOrder) {
        SoundManager.playOrderDrum()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            val updatedOrders = b.orders.toMutableMap()
            when (b.selectedFormation) {
                FormationSelection.ALL -> TroopFormation.entries.forEach { updatedOrders[it] = order }
                FormationSelection.INFANTRY -> updatedOrders[TroopFormation.INFANTRY] = order
                FormationSelection.ARCHERS -> updatedOrders[TroopFormation.ARCHERS] = order
                FormationSelection.CAVALRY -> updatedOrders[TroopFormation.CAVALRY] = order
                FormationSelection.HORSE_ARCHERS -> updatedOrders[TroopFormation.HORSE_ARCHERS] = order
            }
            state.copy(activeBattle = b.copy(orders = updatedOrders))
        }
    }

    fun placeFormationHoldPoint(arenaX: Float, arenaY: Float) {
        SoundManager.playOrderDrum()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = BattleEngine.deployFormationAt(b, b.selectedFormation, arenaX, arenaY))
        }
    }

    fun applyBattleTacticalPreset(preset: TacticalPreset) {
        SoundManager.playOrderDrum()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = BattleEngine.applyTacticalPreset(b, preset))
        }
    }

    fun beginBattleDeployment() {
        SoundManager.playWarHorn()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(
                activeBattle = b.copy(
                    isDeploymentPhase = false,
                    isPaused = false,
                    killFeed = (listOf("Armies clash across the field!") + b.killFeed).take(6)
                )
            )
        }
    }

    fun skipBattleDeployment() {
        SoundManager.playUiClick()
        SoundManager.playWarHorn()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = b.copy(isDeploymentPhase = false, isPaused = false))
        }
    }

    fun toggleBattlePause() {
        val cur = _uiState.value.activeBattle ?: return
        if (cur.battleType == BattleType.TOURNAMENT) return
        SoundManager.playUiClick()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            if (b.battleType == BattleType.TOURNAMENT) return@update state
            state.copy(activeBattle = b.copy(isPaused = !b.isPaused))
        }
    }

    fun toggleBattleSpeed() {
        SoundManager.playUiClick()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = b.copy(battleSpeed = if (b.battleSpeed == 1) 2 else 1))
        }
    }

    fun toggleBattleOverview() {
        SoundManager.playUiClick()
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            state.copy(activeBattle = b.copy(tacticalOverview = !b.tacticalOverview))
        }
    }

    fun retreatFromBattle() {
        stopBattleLoop()
        battleJoystickDx = 0f
        battleJoystickDy = 0f
        battleAimAngle = null
        battleBlocking = false
        battleDiscreteEpoch.incrementAndGet()
        _uiState.update { state ->
            val b = state.activeBattle ?: return@update state
            val camp = state.campaign ?: return@update state
            val tourney = state.activeTournament
            if (b.battleType == BattleType.TOURNAMENT && tourney != null) {
                SoundManager.playDefeatToll()
                return@update state.copy(
                    screen = AppScreen.TOURNAMENT,
                    activeBattle = null,
                    activeTournament = tourney.copy(
                        eliminated = true,
                        roundSummary = "Forfeited in ${tourney.roundTitle}."
                    )
                )
            }
            val finished = b.copy(isFinished = true, playerWon = false)
            val result = BattleEngine.buildResultFromBattle(camp, finished)
            val nextCamp = CampaignEngine.applyBattleResult(camp, result)
            SoundManager.playDefeatToll()
            state.copy(
                campaign = nextCamp,
                activeBattle = finished,
                lastBattleResult = result
            )
        }
    }

    // ---- Simulation Loops ----

    private fun startCampaignLoop() {
        if (campaignLoopJob?.isActive == true) return
        campaignLoopJob = viewModelScope.launch(Dispatchers.Default) {
            var lastNs = System.nanoTime()
            while (true) {
                val stepStartNs = System.nanoTime()
                val currentState = _uiState.value
                val rawCamp = currentState.campaign
                val activeSimulation = (currentState.screen == AppScreen.CAMPAIGN_MAP || currentState.screen == AppScreen.SETTLEMENT) &&
                    rawCamp != null &&
                    !rawCamp.isPaused &&
                    currentState.pendingBriefing == null &&
                    currentState.lastBattleResult == null &&
                    rawCamp.pendingCaptivity == null &&
                    rawCamp.pendingEnvoyResponse == null &&
                    rawCamp.pendingMarshalElection == null &&
                    rawCamp.pendingElection == null &&
                    rawCamp.pendingFiefDistribution == null
                if (!activeSimulation) {
                    SoundManager.isPlayerMarching = false
                    delay(150L)
                    lastNs = System.nanoTime()
                    continue
                }

                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.010f, 0.05f)
                lastNs = nowNs

                val joyMag = hypot(mapJoystickDx, mapJoystickDy)
                val stepInputCamp = if (joyMag > 0.12f) {
                    val (tx, ty) = CalradiaNavGraph.stepLandSafe(rawCamp.playerX, rawCamp.playerY, mapJoystickDx * 120f, mapJoystickDy * 120f)
                    rawCamp.copy(
                        targetX = tx,
                        targetY = ty,
                        targetWaypoints = emptyList()
                    )
                } else rawCamp

                val sim = CampaignEngine.stepCampaign(stepInputCamp, dt)
                val arrivedParty = sim.arrivedAtPartyId
                val intentPartySnapshot = pendingIntentPartyId
                val intentActionSnapshot = pendingPartyIntent
                val isIntentArrival = arrivedParty != null && arrivedParty == intentPartySnapshot

                var committed = false
                var cargoToastMsg: String? = null
                _uiState.update { st ->
                    if ((st.screen != AppScreen.CAMPAIGN_MAP && st.screen != AppScreen.SETTLEMENT) ||
                        st.campaign !== rawCamp ||
                        st.pendingBriefing != null ||
                        st.lastBattleResult != null ||
                        st.campaign.isPaused
                    ) {
                        st
                    } else {
                        committed = true
                        if (isIntentArrival) {
                            st.copy(campaign = sim.state)
                        } else {
                            val eventNotice = when {
                                sim.state.pendingEnvoyResponse != null -> "Envoy returned from ${sim.state.pendingEnvoyResponse.targetFactionName}!"
                                sim.state.pendingMarshalElection != null -> "Chief of War Council summoned!"
                                else -> st.statusMessage
                            }
                            when {
                                sim.triggeredEncounter != null -> {
                                    st.copy(
                                        campaign = sim.state,
                                        pendingBriefing = sim.triggeredEncounter,
                                        statusMessage = eventNotice
                                    )
                                }
                                sim.arrivedAtSettlementId != null -> {
                                    val (cargoState, cargoMsg) = QuestAndStoryEngine.checkCargoArrival(sim.state, sim.arrivedAtSettlementId)
                                    cargoToastMsg = cargoMsg
                                    st.copy(
                                        campaign = cargoState.copy(isPaused = true, waitingInSettlementId = null),
                                        screen = AppScreen.SETTLEMENT,
                                        activeSettlementId = sim.arrivedAtSettlementId,
                                        statusMessage = cargoMsg ?: eventNotice
                                    )
                                }
                                arrivedParty != null -> {
                                    st.copy(
                                        campaign = sim.state,
                                        selectedPartyId = arrivedParty,
                                        statusMessage = eventNotice
                                    )
                                }
                                else -> {
                                    st.copy(campaign = sim.state, statusMessage = eventNotice)
                                }
                            }
                        }
                    }
                }

                if (committed) {
                    val arrivedEnvoy = sim.state.pendingEnvoyResponse
                    val newMarshalCouncil = sim.state.pendingMarshalElection != null
                    if (arrivedEnvoy != null) SoundManager.playOrderDrum()
                    else if (newMarshalCouncil) SoundManager.playWarHorn()

                    if (sim.state.day > lastAutoSaveDay && sim.state.day % 3 == 0) {
                        lastAutoSaveDay = sim.state.day
                        viewModelScope.launch { repository.saveCampaign(sim.state) }
                    }

                    if (isIntentArrival) {
                        pendingPartyIntent = null
                        pendingIntentPartyId = null
                        SoundManager.isPlayerMarching = false
                        withContext(Dispatchers.Main) {
                            when (intentActionSnapshot) {
                                "RAID" -> raidOrAttackParty(arrivedParty)
                                "EXTORT" -> extortCaravan(arrivedParty)
                                "PARLEY" -> openConversationWithWorldParty(arrivedParty)
                            }
                        }
                    } else if (sim.triggeredEncounter != null) {
                        SoundManager.isPlayerMarching = false
                        SoundManager.playWarHorn()
                    } else if (sim.arrivedAtSettlementId != null) {
                        SoundManager.isPlayerMarching = false
                        SoundManager.isInsideSettlement = true
                        SoundManager.playTabSwitch()
                        if (cargoToastMsg != null) SoundManager.playCoins()
                    } else if (arrivedParty != null) {
                        SoundManager.isPlayerMarching = false
                        SoundManager.playUiClick()
                    } else {
                        val isMarchingNow = !sim.state.isPaused &&
                            sim.state.waitingInSettlementId == null &&
                            sim.state.hero.alive &&
                            hypot(sim.state.targetX - sim.state.playerX, sim.state.targetY - sim.state.playerY) > 3f
                        SoundManager.isPlayerMarching = isMarchingNow
                    }
                }

                val workMs = (System.nanoTime() - stepStartNs) / 1_000_000L
                delay(if (committed) (33L - workMs).coerceAtLeast(10L) else 16L)
            }
        }
    }

    private fun stopCampaignLoop() {
        campaignLoopJob?.cancel()
        campaignLoopJob = null
    }

    private fun startBattleLoop() {
        battleLoopJob?.cancel()
        battleLoopJob = viewModelScope.launch(Dispatchers.Default) {
            var lastNs = System.nanoTime()
            while (true) {
                val stepStartNs = System.nanoTime()
                val epochBefore = battleDiscreteEpoch.get()
                val st = _uiState.value
                val b = st.activeBattle ?: break
                if (b.isFinished) {
                    val camp = st.campaign
                    val tourney = st.activeTournament
                    if (b.battleType == BattleType.TOURNAMENT && tourney != null && camp != null) {
                        withContext(Dispatchers.Main) {
                            handleTournamentRoundEnd(camp, tourney, b.playerWon)
                        }
                    } else if (camp != null && st.lastBattleResult == null) {
                        val result = BattleEngine.buildResultFromBattle(camp, b)
                        if (result.victory) SoundManager.playVictoryFanfare() else SoundManager.playDefeatToll()
                        val nextCamp = CampaignEngine.applyBattleResult(camp, result)
                        viewModelScope.launch { repository.saveCampaign(nextCamp) }
                        _uiState.update {
                            if (it.lastBattleResult != null || it.activeBattle == null) it
                            else it.copy(
                                campaign = nextCamp,
                                lastBattleResult = result
                            )
                        }
                    }
                    break
                }
                if (b.isDeploymentPhase || b.isPaused || st.screen != AppScreen.BATTLE) {
                    delay(120L)
                    lastNs = System.nanoTime()
                    continue
                }
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.010f, 0.033f)
                lastNs = nowNs
                val inputBattle = b.copy(
                    joystickDx = battleJoystickDx,
                    joystickDy = battleJoystickDy,
                    heroAimAngle = battleAimAngle,
                    heroBlocking = battleBlocking
                )
                val stepped = BattleEngine.stepBattle(inputBattle, dt)
                var committed = false
                _uiState.update { cur ->
                    if (cur.screen != AppScreen.BATTLE ||
                        cur.activeBattle == null ||
                        cur.activeBattle.isPaused ||
                        cur.activeBattle.isDeploymentPhase ||
                        battleDiscreteEpoch.get() != epochBefore
                    ) {
                        cur
                    } else {
                        committed = true
                        cur.copy(
                            activeBattle = stepped.copy(
                                joystickDx = battleJoystickDx,
                                joystickDy = battleJoystickDy,
                                heroAimAngle = battleAimAngle,
                                heroBlocking = battleBlocking
                            )
                        )
                    }
                }
                val workMs = (System.nanoTime() - stepStartNs) / 1_000_000L
                delay(if (committed) (16L - workMs).coerceAtLeast(1L) else 1L)
            }
        }
    }

    private fun handleTournamentRoundEnd(camp: CampaignState, session: TournamentSession, won: Boolean) {
        if (won) {
            SoundManager.playVictoryFanfare()
            val payout = (session.currentBet * session.betOddsMultiplier).roundToInt()
            val newBetProfit = session.totalBetProfit + payout - session.currentBet
            SoundManager.setMusicMode(MusicMode.CAMPAIGN)
            if (session.round >= session.maxRounds) {
                // Crowned Tournament Champion!
                val alreadyOwned = session.prizeItemId in camp.ownedEquipmentIds
                val fameInfo = CampaignEngine.fameTierInfo(camp.hero.fame)
                val purseBonus = fameInfo.tournamentPurseBonus
                val totalGoldReward = session.prizeGold + purseBonus + payout + (if (alreadyOwned) 650 else 0)
                val nextOwned = if (alreadyOwned) camp.ownedEquipmentIds else camp.ownedEquipmentIds + session.prizeItemId
                val nextHero = camp.hero.copy(
                    fame = camp.hero.fame + session.prizeFame,
                    tournamentWins = camp.hero.tournamentWins + 1,
                    xp = camp.hero.xp + 90
                )
                val nextRenown = camp.clan.renown + session.prizeFame
                var nextTier = camp.clan.tier
                while (nextTier < 6 && nextRenown >= CampaignEngine.renownForNextClanTier(nextTier)) {
                    nextTier++
                }
                val log = CampaignLogEntry(camp.day, "${camp.hero.name} won the ${session.townName} Grand Tournament (+${session.prizeFame} Fame)!", LogCategory.CLAN)
                val nextCamp = camp.copy(
                    playerGold = camp.playerGold + totalGoldReward,
                    hero = nextHero,
                    ownedEquipmentIds = nextOwned,
                    clan = camp.clan.copy(renown = nextRenown, tier = nextTier, influence = camp.clan.influence + 10),
                    chronicle = (listOf(log) + camp.chronicle).take(40)
                )
                viewModelScope.launch { repository.saveCampaign(nextCamp) }
                _uiState.update {
                    it.copy(
                        screen = AppScreen.TOURNAMENT,
                        campaign = nextCamp,
                        activeBattle = null,
                        activeTournament = session.copy(
                            champion = true,
                            awaitingRoundStart = false,
                            totalBetProfit = newBetProfit,
                            roundSummary = "Victory! Earned ${payout}g wager + ${session.prizeGold + purseBonus}g purse (+${session.prizeFame} Fame)!"
                        )
                    )
                }
            } else {
                val roundFame = if (session.round == 1) 8 else 12
                val nextCamp = camp.copy(
                    playerGold = camp.playerGold + payout,
                    hero = camp.hero.copy(fame = camp.hero.fame + roundFame, xp = camp.hero.xp + 35),
                    clan = camp.clan.copy(renown = camp.clan.renown + roundFame)
                )
                _uiState.update {
                    it.copy(
                        screen = AppScreen.TOURNAMENT,
                        campaign = nextCamp,
                        activeBattle = null,
                        activeTournament = session.copy(
                            round = session.round + 1,
                            currentBet = 0,
                            totalBetProfit = newBetProfit,
                            loadout = TournamentLoadout.entries.random(),
                            awaitingRoundStart = true,
                            roundSummary = "Won ${session.roundTitle}! Payout: +${payout}g, +${roundFame} Fame."
                        )
                    )
                }
            }
        } else {
            SoundManager.playDefeatToll()
            SoundManager.setMusicMode(MusicMode.CAMPAIGN)
            val nextCamp = camp.copy(hero = camp.hero.copy(fame = camp.hero.fame + 2, xp = camp.hero.xp + 15))
            _uiState.update {
                it.copy(
                    screen = AppScreen.TOURNAMENT,
                    campaign = nextCamp,
                    activeBattle = null,
                    activeTournament = session.copy(
                        eliminated = true,
                        awaitingRoundStart = false,
                        roundSummary = "Knocked out in ${session.roundTitle}. +2 Fame earned."
                    )
                )
            }
        }
    }

    private fun stopBattleLoop() {
        battleLoopJob?.cancel()
        battleLoopJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopCampaignLoop()
        stopBattleLoop()
    }
}
