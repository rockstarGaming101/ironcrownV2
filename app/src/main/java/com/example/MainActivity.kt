package com.example

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.SoundManager
import com.example.model.CampaignState
import com.example.model.CultureId
import com.example.model.HeirMember
import com.example.model.IncomingMarriageProposal
import com.example.ui.components.ClanBannerCustomizerDialog
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    private val hideBarsRunnable = Runnable {
        if (!isFinishing && !isDestroyed) {
            hideSystemBarsIfVisible()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        setContent {
            IroncrownTheme {
                IroncrownApp()
            }
        }
    }

    private fun applyImmersiveMode() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun hideSystemBarsIfVisible() {
        val rootInsets = ViewCompat.getRootWindowInsets(window.decorView) ?: return
        val barsVisible = rootInsets.isVisible(WindowInsetsCompat.Type.navigationBars()) ||
            rootInsets.isVisible(WindowInsetsCompat.Type.statusBars())
        if (barsVisible) {
            applyImmersiveMode()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        window.decorView.removeCallbacks(hideBarsRunnable)
        if (!hasFocus || isFinishing || isDestroyed) return
        window.decorView.postDelayed(hideBarsRunnable, 250L)
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(hideBarsRunnable)
        super.onDestroy()
    }
}

@Composable
fun IroncrownApp(viewModel: GameViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> SoundManager.onAppResumed()
                Lifecycle.Event.ON_PAUSE -> SoundManager.onAppPaused()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activity = androidx.compose.ui.platform.LocalContext.current as? ComponentActivity
    val keepScreenAwake = (uiState.screen == AppScreen.BATTLE && uiState.activeBattle?.isPaused == false) ||
        (uiState.screen == AppScreen.CAMPAIGN_MAP && uiState.campaign?.isPaused == false)
    DisposableEffect(activity, keepScreenAwake) {
        if (keepScreenAwake) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (uiState.screen) {
            AppScreen.TITLE -> {
                TitleScreen(
                    savedCampaigns = uiState.savedCampaigns,
                    onNewCampaign = viewModel::openCharacterCreation,
                    onLoadCampaign = viewModel::loadSavedCampaign,
                    onDeleteCampaign = viewModel::deleteSavedCampaign
                )
            }

            AppScreen.CHARACTER_CREATION -> {
                BannerlordCreationScreen(
                    onBack = viewModel::goToTitle,
                    onConfirmCreate = { name, culture, background, sigil, colorHex, stageIds, age, isFemale, skipTutorial ->
                        viewModel.startNewCampaign(
                            heroName = name,
                            culture = culture,
                            background = background,
                            sigil = sigil,
                            bannerColorHex = colorHex,
                            stageIds = stageIds,
                            age = age,
                            isFemale = isFemale,
                            skipTutorial = skipTutorial
                        )
                    }
                )
            }

            AppScreen.CAMPAIGN_MAP -> {
                val camp = uiState.campaign
                if (camp != null) {
                    CampaignMapScreen(
                        campaign = camp,
                        selectedPartyId = uiState.selectedPartyId,
                        pendingBriefing = uiState.pendingBriefing,
                        lastBattleResult = uiState.lastBattleResult,
                        onMarchToPoint = viewModel::marchToPoint,
                        onJoystickMove = viewModel::updateMapJoystick,
                        onSelectSettlement = viewModel::marchToSettlement,
                        onEnterSettlement = viewModel::enterSettlementDirectly,
                        onSelectParty = viewModel::selectOrChaseParty,
                        onClearSelectedParty = viewModel::clearSelectedParty,
                        onChaseParty = viewModel::chaseParty,
                        onRaidOrAttackParty = viewModel::raidOrAttackParty,
                        onExtortCaravan = viewModel::extortCaravan,
                        onRecallCommander = viewModel::recallCommanderParty,
                        onSendGift = viewModel::sendDiplomaticGift,
                        onProposePeace = viewModel::proposePeaceWithFaction,
                        onDeclareWar = viewModel::declareWarOnFaction,
                        onTogglePause = viewModel::togglePause,
                        onSetTimeSpeed = viewModel::setTimeSpeed,
                        onOpenPartyAndClan = viewModel::openPartyAndClan,
                        onToggleSoundMute = viewModel::toggleSoundMute,
                        onSaveCampaign = viewModel::saveCurrentCampaign,
                        onLaunchLiveBattle = viewModel::launchLiveBattle,
                        onAutoResolveBattle = viewModel::autoResolvePendingBattle,
                        onLaunchSiegeDefense = viewModel::launchSiegeDefense,
                        onCastRoyalVote = viewModel::castRoyalElectionVote,
                        onContinueAsHeir = viewModel::continueAsHeir,
                        onClaimQuest = viewModel::claimQuestReward,
                        onDismissBriefing = viewModel::closeSubScreenToMap,
                        onDismissBattleResult = viewModel::dismissBattleResult,
                        pendingFocusCoords = uiState.pendingFocusCoords,
                        onClearFocusCoords = viewModel::clearPendingFocusCoords,
                        onOpenEncyclopedia = viewModel::openEncyclopedia,
                        onTalkToParty = viewModel::openConversationWithWorldParty,
                        onOpenBannerCustomizer = viewModel::openBannerCustomizer,
                        onSkipTutorial = { viewModel.completeOrSkipTutorial(true) },
                        onEstablishClan = viewModel::establishClan,
                        onExitToTitle = viewModel::goToTitle
                    )
                }
            }

            AppScreen.SETTLEMENT -> {
                val camp = uiState.campaign
                val sid = uiState.activeSettlementId
                if (camp != null && sid != null) {
                    val activeSettlement = camp.settlements.firstOrNull { it.id == sid }
                    SettlementScreen(
                        campaign = camp,
                        settlementId = sid,
                        onBackToMap = viewModel::closeSubScreenToMap,
                        onWaitInSettlement = viewModel::waitInSettlement,
                        onBesiegeSettlement = viewModel::startSiegeAssault,
                        onBuyGood = viewModel::buyTradeGood,
                        onSellGood = viewModel::sellTradeGood,
                        onBuyGear = viewModel::buyAndEquipItem,
                        onRecruitTroop = viewModel::recruitTroop,
                        onHireCompanion = viewModel::hireCompanion,
                        onRansomPrisoners = viewModel::ransomAllPrisoners,
                        onBuyWorkshop = viewModel::buyWorkshop,
                        onOpenSmithy = viewModel::openSmithy,
                        onBuyWorkshopPlot = viewModel::buyWorkshopPlot,
                        onConvertWorkshopType = viewModel::convertWorkshopType,
                        onToggleWorkshopWarehouse = viewModel::toggleWorkshopWarehouse,
                        onDepositWorkshopInput = viewModel::depositWorkshopInput,
                        onCollectWorkshopOutput = viewModel::collectWorkshopOutput,
                        onSellWorkshopPlot = viewModel::sellWorkshopPlot,
                        onFormCaravan = viewModel::formCaravan,
                        onAcceptQuest = viewModel::acceptTownQuest,
                        onAcceptTypedQuest = viewModel::acceptTypedQuest,
                        onGatherStoryClue = viewModel::gatherStoryClue,
                        onOpenProfession = viewModel::openProfessionWork,
                        onClaimQuest = viewModel::claimQuestReward,
                        onStartTournament = viewModel::openTournamentLobby,
                        onJoinMercenary = viewModel::joinFactionAsMercenary,
                        onSwearVassal = viewModel::swearVassalage,
                        onTalkToNoble = { viewModel.openConversationWithNoble(it) },
                        onAcceptNotableQuest = viewModel::acceptQuestFromNotable,
                        onTalkToCompanion = viewModel::openConversationWithCompanion,
                        onToggleRestInSettlement = viewModel::toggleRestInSettlement
                    )

                    val prof = uiState.activeProfession
                    if (prof != null && activeSettlement != null) {
                        ProfessionWorkDialog(
                            profession = prof,
                            settlementName = activeSettlement.name,
                            campaign = camp,
                            onDismiss = viewModel::dismissProfessionWork,
                            onCompleteWork = viewModel::completeProfessionWork,
                            onStartCargoHaul = {
                                viewModel.acceptTypedQuest(sid, com.example.model.QuestType.ESCORT_CARGO)
                            }
                        )
                    }

                    val smithySid = uiState.activeSmithySettlementId
                    if (smithySid != null && activeSettlement != null) {
                        SmithyDialog(
                            campaign = camp,
                            settlementId = smithySid,
                            settlementName = activeSettlement.name,
                            lastResultBanner = uiState.lastSmithyResultMessage,
                            onDismiss = viewModel::dismissSmithy,
                            onBuySupplies = viewModel::buySmithingSupplies,
                            onRefine = viewModel::refineSmithingMaterial,
                            onSmelt = viewModel::smeltWeaponAtSmithy,
                            onForge = viewModel::forgeWeaponAtSmithy,
                            onFulfillOrder = viewModel::fulfillSmithingOrder
                        )
                    }
                }
            }

            AppScreen.PARTY_AND_CLAN -> {
                val camp = uiState.campaign
                if (camp != null) {
                    PartyAndClanScreen(
                        campaign = camp,
                        initialTab = uiState.initialRosterTab,
                        onBack = viewModel::closeSubScreenToMap,
                        onPromoteTroop = viewModel::promoteTroop,
                        onRecruitPrisoner = viewModel::recruitPrisoner,
                        onCheatAddDenars = viewModel::cheatAddDenars,
                        onInvestAttribute = viewModel::investAttribute,
                        onInvestFocus = viewModel::investFocus,
                        onUnlockPerk = viewModel::unlockPerk,
                        onAssignClanRole = viewModel::assignClanRole,
                        onRecallCaravan = viewModel::recallCaravan,
                        onEquipOwnedGear = viewModel::buyAndEquipItem,
                        onClaimQuest = viewModel::claimQuestReward,
                        onAssignCaptain = viewModel::assignFormationCaptain,
                        onDispatchCommander = viewModel::dispatchCommanderParty,
                        onRecallCommander = viewModel::recallCommanderParty,
                        onRansomLord = viewModel::ransomCapturedLord,
                        onReleaseLord = viewModel::releaseCapturedLord,
                        onPersuadeLord = viewModel::persuadeCapturedLord,
                        onExecuteLord = viewModel::executeCapturedLord,
                        onGiftNoble = viewModel::giftNoble,
                        onProposeMarriage = viewModel::proposeMarriage,
                        onPersuadeDefection = viewModel::persuadeNobleToDefect,
                        onJoinMercenary = viewModel::joinFactionAsMercenary,
                        onSwearVassal = viewModel::swearVassalage,
                        onDeclareKingdom = viewModel::declareIndependenceOrFoundKingdom,
                        onSendGift = viewModel::sendDiplomaticGift,
                        onDeclareWar = viewModel::declareWarOnFaction,
                        onProposePeace = viewModel::proposePeaceWithFaction,
                        onProposeTreaty = viewModel::proposeTreatyWithFaction,
                        onRecruitNoble = viewModel::recruitRivalNoble,
                        onTogglePolicy = viewModel::toggleKingdomPolicy,
                        onAssembleArmy = viewModel::assembleRoyalArmy,
                        onOpenBannerCustomizer = viewModel::openBannerCustomizer,
                        onTalkToNoble = { viewModel.openConversationWithNoble(it) },
                        onEstablishClan = viewModel::establishClan,
                        onGrantFiefToCompanion = viewModel::grantFiefToCompanion,
                        onExecuteNegotiationDeal = viewModel::executeNegotiationDeal,
                        onTalkToCompanion = viewModel::openConversationWithCompanion,
                        onTransferClanTreasury = viewModel::transferClanTreasury,
                        onManageKingdomTreasury = viewModel::manageKingdomTreasury,
                        onContributeToFactionTreasury = viewModel::contributeToFactionTreasury,
                        onSetKingdomTaxRate = viewModel::setKingdomTaxRate,
                        onAllocateTreasuryStipend = viewModel::allocateTreasuryStipend,
                        onHireDiplomat = viewModel::hireKingdomDiplomat,
                        onIssueStrategicOrder = viewModel::issueStrategicOrder
                    )
                }
            }

            AppScreen.TOURNAMENT -> {
                val camp = uiState.campaign
                val session = uiState.activeTournament
                if (camp != null && session != null) {
                    TournamentScreen(
                        campaign = camp,
                        session = session,
                        onSetBet = viewModel::setTournamentBet,
                        onFightRound = viewModel::startTournamentRound,
                        onExitTournament = viewModel::exitTournamentLobby
                    )
                }
            }

            AppScreen.BATTLE -> {
                val battle = uiState.activeBattle
                if (battle != null) {
                    BattleScreen(
                        battle = battle,
                        lastResult = uiState.lastBattleResult,
                        onJoystickMove = viewModel::updateBattleJoystick,
                        onAimAngleChange = viewModel::updateBattleAimAngle,
                        onAttack = viewModel::playerBattleAttack,
                        onPowerStrike = viewModel::playerBattlePowerStrike,
                        onSetBlocking = viewModel::setBattleBlocking,
                        onRally = viewModel::playerBattleRally,
                        onSelectFormation = viewModel::selectFormation,
                        onIssueOrder = viewModel::issueFormationOrder,
                        onTapBattlefield = viewModel::placeFormationHoldPoint,
                        onApplyPreset = viewModel::applyBattleTacticalPreset,
                        onBeginBattle = viewModel::beginBattleDeployment,
                        onSkipDeployment = viewModel::skipBattleDeployment,
                        onTogglePause = viewModel::toggleBattlePause,
                        onToggleSpeed = viewModel::toggleBattleSpeed,
                        onToggleOverview = viewModel::toggleBattleOverview,
                        onRetreat = viewModel::retreatFromBattle,
                        onDismissResult = viewModel::dismissBattleResult
                    )
                }
            }
            AppScreen.ENCYCLOPEDIA -> {
                val camp = uiState.campaign
                if (camp != null) {
                    EncyclopediaScreen(
                        campaign = camp,
                        onBack = viewModel::closeSubScreenToMap,
                        onLocateOnMap = viewModel::locatePointOnMap
                    )
                }
            }
        }

        val activeCampaign = uiState.campaign
        if (activeCampaign != null && uiState.screen != AppScreen.BATTLE && uiState.screen != AppScreen.TITLE) {
            val captivity = activeCampaign.pendingCaptivity
            val fiefVote = activeCampaign.pendingFiefDistribution
            val envoyResponse = activeCampaign.pendingEnvoyResponse
            val marshalElection = activeCampaign.pendingMarshalElection
            val incomingProposal = activeCampaign.pendingMarriageProposal
            val weddingMessage = activeCampaign.lastWeddingMessage
            val talkNobleId = uiState.activeConversationNobleId
            val talkCompanionId = uiState.activeConversationCompanionId

            when {
                captivity != null -> {
                    CaptiveBribeDialog(
                        captivity = captivity,
                        playerGold = activeCampaign.playerGold,
                        onPayBribe = viewModel::payCaptivityBribe,
                        onAwaitRescue = viewModel::awaitCaptiveRescue,
                        onAttemptEscape = viewModel::attemptCaptiveEscape,
                        onEndureEscape = viewModel::endureCaptivityEscape
                    )
                }
                envoyResponse != null -> {
                    EnvoyResponseDialog(
                        offer = envoyResponse,
                        playerGold = activeCampaign.playerGold,
                        onAccept = { viewModel.resolveEnvoyResponse(true) },
                        onDecline = { viewModel.resolveEnvoyResponse(false) }
                    )
                }
                marshalElection != null -> {
                    MarshalElectionDialog(
                        election = marshalElection,
                        playerInfluence = activeCampaign.clan.influence,
                        onCastVote = viewModel::castMarshalElectionVote
                    )
                }
                weddingMessage != null -> {
                    ChurchWeddingDialog(
                        message = weddingMessage,
                        spouse = activeCampaign.clan.spouse,
                        onDismiss = viewModel::dismissWeddingAnnouncement
                    )
                }
                fiefVote != null -> {
                    FiefDistributionDialog(
                        vote = fiefVote,
                        playerInfluence = activeCampaign.clan.influence,
                        onVoteCandidate = viewModel::resolveFiefDistribution
                    )
                }
                incomingProposal != null -> {
                    IncomingMarriageProposalDialog(
                        proposal = incomingProposal,
                        campaign = activeCampaign,
                        onAccept = viewModel::acceptIncomingMarriageProposal,
                        onDecline = viewModel::declineIncomingMarriageProposal
                    )
                }
                talkNobleId != null -> {
                    NpcConversationDialog(
                        campaign = activeCampaign,
                        nobleId = talkNobleId,
                        partyId = uiState.activeConversationPartyId,
                        onDismiss = viewModel::dismissConversation,
                        onGiftNoble = viewModel::giftNoble,
                        onAcceptQuestForNoble = viewModel::acceptQuestForNoble,
                        onClaimQuest = viewModel::claimQuestReward,
                        onProposeMarriageTerms = viewModel::proposeMarriageWithTerms,
                        onPersuadeDefection = viewModel::persuadeNobleToDefect,
                        onJoinMercenary = viewModel::joinFactionAsMercenary,
                        onSwearVassal = viewModel::swearVassalage,
                        onAttackParty = viewModel::raidOrAttackParty,
                        onProposePeace = viewModel::proposePeaceWithFaction,
                        onPersuadeSovereign = viewModel::persuadeSovereignPolicy
                    )
                }
                talkCompanionId != null -> {
                    CompanionConversationDialog(
                        campaign = activeCampaign,
                        companionId = talkCompanionId,
                        activeSettlementId = uiState.activeSettlementId,
                        onDismiss = viewModel::dismissConversation,
                        onHireCompanion = viewModel::hireCompanion
                    )
                }
                uiState.showBannerCustomizer -> {
                    ClanBannerCustomizerDialog(
                        initialClanName = activeCampaign.clan.clanName,
                        initialSigil = activeCampaign.clan.bannerSigil ?: activeCampaign.hero.sigil,
                        initialPrimaryHex = activeCampaign.hero.bannerColorHex,
                        initialSecondaryHex = activeCampaign.hero.bannerSecondaryColorHex,
                        onDismiss = viewModel::dismissBannerCustomizer,
                        onSave = viewModel::customizeClanBanner
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 72.dp, start = 16.dp, end = 16.dp)
        )
    }
}

@Composable
private fun IncomingMarriageProposalDialog(
    proposal: IncomingMarriageProposal,
    campaign: CampaignState,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val noble = campaign.nobles.firstOrNull { it.id == proposal.proposerNobleId }
    val fac = campaign.factions.firstOrNull { it.id == proposal.factionId }

    AlertDialog(
        onDismissRequest = onDecline,
        containerColor = ForgedIron,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = CrimsonBanner)
                Text("Noble marriage proposal", color = PaleGold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (noble != null) {
                        LowPolyNoblePortrait(
                            noble = noble,
                            bannerColorHex = fac?.colorHex,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                        )
                    } else {
                        LowPolyPortrait(
                            culture = fac?.culture ?: CultureId.EMPIRE,
                            isFemale = !campaign.hero.isFemale,
                            age = proposal.age,
                            seed = proposal.proposerName.hashCode(),
                            contentDescription = proposal.proposerName,
                            bannerColorHex = fac?.colorHex,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${proposal.proposerTitle} ${proposal.proposerName} (${proposal.age}y)",
                            style = MaterialTheme.typography.titleMedium,
                            color = PaleGold
                        )
                        Text(
                            "${proposal.clanName} • ${fac?.name ?: "Calradia"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AgedScroll
                        )
                        if (proposal.isWidowed) {
                            Text("Widowed noble", style = MaterialTheme.typography.labelSmall, color = FrostCyan)
                        }
                    }
                }
                Text(
                    "An envoy arrives bearing a royal betrothal offer of +${proposal.dowryOffered} Denars dowry. Only one living spouse is permitted by Church law.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmParchment
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBanner, contentColor = PaleGold),
                modifier = Modifier.testTag("accept_marriage_proposal_button")
            ) {
                Text("Wed at church (+${proposal.dowryOffered}g)")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDecline,
                border = BorderStroke(1.dp, IronBorder),
                modifier = Modifier.testTag("decline_marriage_proposal_button")
            ) {
                Text("Decline", color = AgedScroll)
            }
        }
    )
}

@Composable
private fun ChurchWeddingDialog(
    message: String,
    spouse: HeirMember?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SmokedBronze,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Favorite, contentDescription = null, tint = BurnishedGold)
                Text("Bells at the church", color = PaleGold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (spouse != null) {
                    LowPolyPortrait(
                        culture = spouse.culture,
                        isFemale = spouse.isFemale,
                        age = spouse.age,
                        seed = spouse.name.hashCode(),
                        contentDescription = spouse.name,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.5.dp, BurnishedGold, RoundedCornerShape(10.dp))
                    )
                }
                Text(
                    message,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = WarmParchment
                )
                Text(
                    "+35 Fame • +35 Renown • Your new spouse now joins your Clan household.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForestEmerald
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = BurnishedGold, contentColor = ObsidianNight),
                modifier = Modifier.testTag("church_wedding_ok_button")
            ) {
                Text("Celebrate this marriage")
            }
        }
    )
}
