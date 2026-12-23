package app.glyvia.ui

import android.app.Application
import android.bluetooth.BluetoothDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.glyvia.GlyviaApp
import app.glyvia.ble.GattServiceScanner
import app.glyvia.ble.MeterAssociation
import app.glyvia.ble.MeterBackgroundService
import app.glyvia.ble.MeterSyncManager
import app.glyvia.cloud.CloudAuthException
import app.glyvia.cloud.CloudNetworkException
import app.glyvia.cloud.CloudRestException
import app.glyvia.cloud.CloudSession
import app.glyvia.cloud.SignUpOutcome
import app.glyvia.cloud.UploadResult
import app.glyvia.cloud.ViewerSyncResult
import app.glyvia.data.EventEntity
import app.glyvia.data.GlyviaRepository
import app.glyvia.data.MeterSyncStateEntity
import app.glyvia.data.PenEntity
import app.glyvia.domain.AlertRules
import app.glyvia.domain.DosePurpose
import app.glyvia.domain.DoseRecord
import app.glyvia.domain.EventType
import app.glyvia.domain.GlucoseEntry
import app.glyvia.domain.PenKind
import app.glyvia.domain.TargetSlot
import app.glyvia.domain.toKind
import app.glyvia.reminders.AlertNotifier
import app.glyvia.reminders.ReminderScheduler
import app.glyvia.reminders.ReminderSettings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LowFlowState(
  val entry: GlucoseEntry,
  val recheckAt: Long,
)

data class CloudUiState(
  val configured: Boolean = false,
  val email: String? = null,
  val busy: Boolean = false,
  val message: String? = null,
  val error: String? = null,
  val pendingCount: Int = 0,
  val lastSyncAt: Long? = null,
  val lastError: String? = null,
  val viewerMode: Boolean = false,
  val viewerOwnerId: String? = null,
  val accessRevoked: Boolean = false,
  val inviteCode: String? = null,
  val activeShareId: String? = null,
  val hasRevokedShare: Boolean = false,
  val sharingError: String? = null,
  val veryHighThreshold: Int = AlertRules.DEFAULT_VERY_HIGH,
)

data class GlyviaUiState(
  val entries: List<GlucoseEntry> = emptyList(),
  val pens: List<PenEntity> = emptyList(),
  val doses: List<DoseRecord> = emptyList(),
  val events: List<EventEntity> = emptyList(),
  val targets: List<TargetSlot> = emptyList(),
  val syncState: MeterSyncStateEntity? = null,
  val paired: Boolean = false,
  val syncing: Boolean = false,
  val bonding: Boolean = false,
  val scanning: Boolean = false,
  val services: List<String> = emptyList(),
  val meterStatus: String? = null,
  val lowFlow: LowFlowState? = null,
  val reminders: ReminderSettings = ReminderSettings(),
  val cloud: CloudUiState = CloudUiState(),
  val ready: Boolean = false,
  val showOnboarding: Boolean = false,
) {
  val latestEntry: GlucoseEntry?
    get() = entries.firstOrNull { !it.isControl }

  val activeBasalPen: PenEntity?
    get() = pens.firstOrNull { it.toKind() == PenKind.BASAL && it.active && it.archivedAt == null }

  val lastBasalDose: DoseRecord?
    get() = doses.firstOrNull { !it.voided && it.penKind == PenKind.BASAL }

  val lastBolusDose: DoseRecord?
    get() = doses.firstOrNull { !it.voided && it.penKind == PenKind.BOLUS }

  val activePens: List<PenEntity>
    get() = pens.filter { it.archivedAt == null }

  fun penName(penId: String): String = pens.firstOrNull { it.id == penId }?.name ?: "Pen"
}

internal fun shouldShowOnboarding(
  seen: Boolean,
  paired: Boolean,
  viewer: Boolean,
  hasEntries: Boolean,
): Boolean = !seen && !paired && !viewer && !hasEntries

class GlyviaViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as GlyviaApp
  private val repository: GlyviaRepository = app.container.repository
  private val cloudAuth = app.container.cloudAuth
  private val cloudConfig = app.container.cloudConfig
  private val cloudSharing = app.container.cloudSharing
  private val cloudSyncManager = app.container.cloudSyncManager
  private val cloudStatusStore = app.container.cloudStatusStore
  private val cloudSessionStore = app.container.cloudSessionStore
  private val sharingStore = app.container.sharingStore
  private val viewerSyncManager = app.container.viewerSyncManager
  private val viewerPushRegistrar = app.container.viewerPushRegistrar
  private val association = MeterAssociation(application)
  private val scanner = GattServiceScanner(application)
  private val onboardingPrefs = application.getSharedPreferences("glyvia.onboarding", android.content.Context.MODE_PRIVATE)
  private var dismissedLowIds = mutableSetOf<String>()
  private var bondJob: Job? = null

  var uiState by mutableStateOf(
    GlyviaUiState(
      paired = association.associatedMac() != null,
      reminders = ReminderScheduler.settings(application),
      cloud = CloudUiState(
        viewerMode = sharingStore.viewerOwnerId() != null,
        viewerOwnerId = sharingStore.viewerOwnerId(),
      ),
    ),
  )
    private set

  init {
    if (sharingStore.viewerOwnerId() == null) {
      viewModelScope.launch {
        repository.ensureSeeded()
        val showOnboarding = shouldShowOnboarding(
          seen = onboardingPrefs.getBoolean("seen", false),
          paired = association.associatedMac() != null,
          viewer = sharingStore.viewerOwnerId() != null,
          hasEntries = repository.getEntries().isNotEmpty(),
        )
        uiState = uiState.copy(ready = true, showOnboarding = showOnboarding)
      }
    } else {
      uiState = uiState.copy(ready = true)
    }
    viewModelScope.launch {
      combine(
        repository.observeEntries(),
        repository.observePens(),
        repository.observeDoseRecords(),
      ) { entries, pens, doses -> Triple(entries, pens, doses) }.collect { (entries, pens, doses) ->
        uiState = uiState.copy(entries = entries, pens = pens, doses = doses)
        evaluateLowFlow(entries)
      }
    }
    viewModelScope.launch {
      combine(repository.observeEvents(), repository.observeTargets()) { events, targets ->
        events to targets
      }.collect { (events, targets) ->
        uiState = uiState.copy(events = events, targets = targets)
      }
    }
    viewModelScope.launch {
      repository.observeSyncState().collect { state ->
        uiState = uiState.copy(syncState = state)
      }
    }
    viewModelScope.launch {
      repository.observeOutboxCount().collect { count ->
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            pendingCount = count,
            lastSyncAt = cloudStatusStore.lastSyncAt,
            lastError = cloudStatusStore.lastError,
          ),
        )
      }
    }
    refreshCloudState()
  }

  fun completeOnboarding() {
    onboardingPrefs.edit().putBoolean("seen", true).apply()
    uiState = uiState.copy(showOnboarding = false)
  }

  fun refreshCloudState() {
    viewModelScope.launch {
      val session = withContext(Dispatchers.IO) { cloudSessionStore.load() }
      val storedViewer = sharingStore.viewerOwnerId()
      uiState = uiState.copy(
        cloud = uiState.cloud.copy(
          configured = cloudConfig.isConfigured,
          email = session?.email,
          lastSyncAt = cloudStatusStore.lastSyncAt,
          lastError = cloudStatusStore.lastError,
          viewerMode = storedViewer != null,
          viewerOwnerId = storedViewer,
          accessRevoked = if (storedViewer == null) false else uiState.cloud.accessRevoked,
        ),
      )
      if (cloudConfig.isConfigured && session != null) {
        if (storedViewer != null) {
          launchViewerRefresh(silent = true)
        } else {
          refreshOwnerSharing()
          refreshAlertSettings()
        }
      }
    }
  }

  private fun refreshAlertSettings() {
    viewModelScope.launch {
      val threshold = try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() } ?: return@launch
        withContext(Dispatchers.IO) { cloudSharing.fetchAlertVeryHigh(session) } ?: return@launch
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        return@launch
      }
      AlertNotifier.saveVeryHighThreshold(app, threshold)
      uiState = uiState.copy(cloud = uiState.cloud.copy(veryHighThreshold = threshold))
    }
  }

  private fun refreshOwnerSharing() {
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() } ?: return@launch
        val state = withContext(Dispatchers.IO) { cloudSharing.fetchOwnerSharing(session) }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            inviteCode = state.pendingInviteCode,
            activeShareId = state.activeShareId,
            hasRevokedShare = state.hasRevokedShare,
            sharingError = null,
          ),
        )
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        uiState = uiState.copy(cloud = uiState.cloud.copy(sharingError = cloudMessage(e)))
      }
    }
  }

  fun cloudSignIn(email: String, password: String) {
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.signIn(email, password) }
        uiState = uiState.copy(cloud = uiState.cloud.copy(email = session.email))
        completeSignIn(session, "Signed in.")
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudSignUp(email: String, password: String) {
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val outcome = withContext(Dispatchers.IO) { cloudAuth.signUp(email, password) }
        when (outcome) {
          is SignUpOutcome.ConfirmationRequired -> {
            uiState = uiState.copy(
              cloud = uiState.cloud.copy(
                busy = false,
                message = "Check your email to confirm the account, then sign in.",
              ),
            )
          }
          is SignUpOutcome.SignedIn -> {
            uiState = uiState.copy(cloud = uiState.cloud.copy(email = outcome.session.email))
            completeSignIn(outcome.session, "Account created.")
          }
        }
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  private suspend fun completeSignIn(session: CloudSession, successMessage: String) {
    val storedViewer = sharingStore.viewerOwnerId()
    val viewerOwner = try {
      withContext(Dispatchers.IO) { cloudSharing.activeViewerOwner(session) }
    } catch (e: Exception) {
      if (e is kotlinx.coroutines.CancellationException) throw e
      if (storedViewer != null) null else {
        failCloud(e)
        return
      }
    }
    if (viewerOwner != null || storedViewer != null) {
      val ownerId = viewerOwner ?: storedViewer!!
      if (viewerOwner != null) sharingStore.setViewer(viewerOwner)
      clearLowFlowForViewer()
      uiState = uiState.copy(
        cloud = uiState.cloud.copy(
          email = session.email,
          viewerMode = true,
          viewerOwnerId = ownerId,
          accessRevoked = false,
          inviteCode = null,
          activeShareId = null,
          hasRevokedShare = false,
          sharingError = null,
        ),
      )
      val result = withContext(Dispatchers.IO) { viewerSyncManager.refresh() }
      finishViewerSync(result, successMessage)
      if (result is ViewerSyncResult.Success) {
        withContext(Dispatchers.IO) { runCatching { viewerPushRegistrar.registerCurrentToken() } }
      }
    } else {
      uiState = uiState.copy(cloud = uiState.cloud.copy(viewerMode = false, viewerOwnerId = null))
      val result = withContext(Dispatchers.IO) { cloudSyncManager.reconcileAfterSignIn() }
      finishCloudSync(result, successMessage)
      if (result is UploadResult.Success) {
        refreshOwnerSharing()
        refreshAlertSettings()
      }
    }
  }

  fun cloudSignOut() {
    if (uiState.cloud.busy) return
    val wasViewer = uiState.cloud.viewerMode || sharingStore.viewerOwnerId() != null
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        if (wasViewer) {
          withContext(Dispatchers.IO) { runCatching { viewerPushRegistrar.unregisterCurrentToken() } }
        }
        withContext(Dispatchers.IO) { cloudAuth.signOut() }
        if (wasViewer) {
          withContext(Dispatchers.IO) {
            viewerSyncManager.clearCache()
            sharingStore.clearViewer()
          }
          repository.ensureSeeded()
        }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            email = null,
            message = if (wasViewer) {
              "Signed out. Shared data saved on this phone was cleared."
            } else {
              "Signed out. Your data stays on this phone."
            },
            error = null,
            viewerMode = false,
            viewerOwnerId = null,
            accessRevoked = false,
            inviteCode = null,
            activeShareId = null,
            hasRevokedShare = false,
            sharingError = null,
          ),
        )
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudSyncNow() {
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        if (uiState.cloud.viewerMode) {
          val result = withContext(Dispatchers.IO) { viewerSyncManager.refresh() }
          finishViewerSync(result, "Shared data is up to date.")
        } else {
          val result = withContext(Dispatchers.IO) { cloudSyncManager.reconcileAfterSignIn() }
          finishCloudSync(result, "All synced.")
          if (result is UploadResult.Success) refreshOwnerSharing()
        }
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudCreateInvite() {
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() }
        if (session == null) {
          uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to create an invite code."))
          return@launch
        }
        val code = withContext(Dispatchers.IO) { cloudSharing.createInvite(session) }
        val sharing = withContext(Dispatchers.IO) { cloudSharing.fetchOwnerSharing(session) }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = "Invite code ready. Give it to your Viewer.",
            error = null,
            inviteCode = sharing.pendingInviteCode ?: code,
            activeShareId = sharing.activeShareId,
            hasRevokedShare = sharing.hasRevokedShare,
            sharingError = null,
          ),
        )
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudRevokeViewer() {
    val shareId = uiState.cloud.activeShareId ?: return
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() }
          ?: run {
            uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to remove the Viewer."))
            return@launch
          }
        withContext(Dispatchers.IO) { cloudSharing.revokeShare(session, shareId) }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = "Viewer removed.",
            error = null,
            inviteCode = null,
            activeShareId = null,
            hasRevokedShare = true,
            sharingError = null,
          ),
        )
        refreshOwnerSharing()
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudSaveAlertVeryHigh(input: String) {
    if (uiState.cloud.busy) return
    val value = input.trim().toIntOrNull()
    if (value == null || !AlertRules.isValidVeryHigh(value)) {
      uiState = uiState.copy(
        cloud = uiState.cloud.copy(
          error = "Enter a very high threshold between ${AlertRules.MIN_VERY_HIGH} and ${AlertRules.MAX_VERY_HIGH} mg/dL.",
        ),
      )
      return
    }
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() }
        if (session == null) {
          uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to save alert settings."))
          return@launch
        }
        withContext(Dispatchers.IO) { cloudSharing.saveAlertVeryHigh(session, value) }
        AlertNotifier.saveVeryHighThreshold(app, value)
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = "Very high alert saved.",
            error = null,
            veryHighThreshold = value,
          ),
        )
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun cloudAcceptInvite(code: String) {
    if (uiState.cloud.busy) return
    val cleanCode = code.trim()
    if (cleanCode.isEmpty()) {
      uiState = uiState.copy(cloud = uiState.cloud.copy(error = "Enter the invite code from the Owner."))
      return
    }
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    viewModelScope.launch {
      try {
        val session = withContext(Dispatchers.IO) { cloudAuth.ensureFreshSession() }
        if (session == null) {
          uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to use an invite code."))
          return@launch
        }
        val ownerId = withContext(Dispatchers.IO) { cloudSharing.redeemInvite(session, cleanCode) }
        withContext(Dispatchers.IO) { sharingStore.setViewer(ownerId) }
        clearLowFlowForViewer()
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            viewerMode = true,
            viewerOwnerId = ownerId,
            accessRevoked = false,
            inviteCode = null,
            activeShareId = null,
            hasRevokedShare = false,
            sharingError = null,
          ),
        )
        val result = withContext(Dispatchers.IO) { viewerSyncManager.refresh() }
        finishViewerSync(result, "Invite accepted. Viewer mode is on.")
        if (result is ViewerSyncResult.Success) {
          withContext(Dispatchers.IO) { runCatching { viewerPushRegistrar.registerCurrentToken() } }
        }
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  fun viewerRefresh() {
    if (uiState.cloud.busy) return
    uiState = uiState.copy(cloud = uiState.cloud.copy(busy = true, message = null, error = null))
    launchViewerRefresh(silent = false)
  }

  private fun launchViewerRefresh(silent: Boolean) {
    if (silent && uiState.cloud.busy) return
    viewModelScope.launch {
      try {
        val result = withContext(Dispatchers.IO) { viewerSyncManager.refresh() }
        finishViewerSync(result, if (silent) "" else "Shared data is up to date.")
      } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        failCloud(e)
      }
    }
  }

  private fun finishViewerSync(result: ViewerSyncResult, successMessage: String) {
    val now = System.currentTimeMillis()
    when (result) {
      is ViewerSyncResult.Success -> {
        cloudStatusStore.recordSuccess(now)
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = successMessage.takeIf { it.isNotBlank() },
            error = null,
            lastSyncAt = now,
            lastError = null,
            viewerMode = true,
            accessRevoked = false,
            sharingError = null,
          ),
        )
      }
      ViewerSyncResult.SignedOut -> {
        uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to sync."))
      }
      ViewerSyncResult.Revoked -> {
        cloudStatusStore.recordError("The Owner removed your access")
        viewModelScope.launch {
          withContext(Dispatchers.IO) { runCatching { viewerPushRegistrar.unregisterCurrentToken() } }
        }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = null,
            error = null,
            lastError = "The Owner removed your access",
            viewerMode = true,
            accessRevoked = true,
            inviteCode = null,
            activeShareId = null,
          ),
        )
      }
      is ViewerSyncResult.Failed -> {
        cloudStatusStore.recordError(result.message)
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = null,
            error = result.message,
            lastError = result.message,
          ),
        )
      }
    }
  }

  private fun clearLowFlowForViewer() {
    if (uiState.lowFlow != null) {
      uiState = uiState.copy(lowFlow = null)
      ReminderScheduler.clearLowFlow(app)
    }
  }

  private fun finishCloudSync(result: UploadResult, successMessage: String) {
    val now = System.currentTimeMillis()
    when (result) {
      is UploadResult.Success -> {
        cloudStatusStore.recordSuccess(now)
        val message = if (result.uploaded > 0) {
          "$successMessage Uploaded ${result.uploaded} ${if (result.uploaded == 1) "item" else "items"}."
        } else {
          successMessage
        }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = message,
            error = null,
            lastSyncAt = now,
            lastError = null,
          ),
        )
      }
      UploadResult.SignedOut -> {
        uiState = uiState.copy(cloud = uiState.cloud.copy(busy = false, error = "Sign in first to sync."))
      }
      is UploadResult.Failed -> {
        if (cloudStatusStore.recordError(result.message)) {
          AlertNotifier.notifySyncFailed(app)
        }
        uiState = uiState.copy(
          cloud = uiState.cloud.copy(
            busy = false,
            message = null,
            error = result.message,
            lastError = result.message,
          ),
        )
      }
    }
  }

  private fun failCloud(error: Exception) {
    val message = cloudMessage(error)
    uiState = uiState.copy(
      cloud = uiState.cloud.copy(
        busy = false,
        message = null,
        error = message,
      ),
    )
  }

  private fun cloudMessage(error: Exception): String = when (error) {
    is CloudAuthException, is CloudNetworkException, is CloudRestException -> error.message ?: "Something went wrong with the cloud sync."
    else -> "Something went wrong with the cloud sync."
  }

  fun refreshMeterState() {
    uiState = uiState.copy(paired = association.associatedMac() != null)
  }

  private fun evaluateLowFlow(entries: List<GlucoseEntry>) {
    if (uiState.cloud.viewerMode || sharingStore.viewerOwnerId() != null) return
    val latest = entries.firstOrNull { !it.isControl } ?: run {
      if (uiState.lowFlow != null) {
        uiState = uiState.copy(lowFlow = null)
        ReminderScheduler.clearLowFlow(app)
      }
      return
    }
    val current = uiState.lowFlow
    if (latest.isLow && latest.id !in dismissedLowIds) {
      if (current?.entry?.id != latest.id) {
        val recheckAt = System.currentTimeMillis() + 15 * 60_000L
        uiState = uiState.copy(lowFlow = LowFlowState(latest, recheckAt))
        ReminderScheduler.scheduleLowFlow(app, recheckAt)
      }
    } else if (current != null) {
      uiState = uiState.copy(lowFlow = null)
      ReminderScheduler.clearLowFlow(app)
    }
  }

  fun dismissLowFlow() {
    uiState.lowFlow?.entry?.id?.let { dismissedLowIds.add(it) }
    uiState = uiState.copy(lowFlow = null)
    ReminderScheduler.clearLowFlow(app)
  }

  fun reopenLowFlow() {
    val latest = uiState.latestEntry ?: return
    if (!latest.isLow) return
    dismissedLowIds.remove(latest.id)
    val recheckAt = System.currentTimeMillis() + 15 * 60_000L
    uiState = uiState.copy(lowFlow = LowFlowState(latest, recheckAt))
    ReminderScheduler.scheduleLowFlow(app, recheckAt)
  }

  fun startLowFlowTimer() {
    val flow = uiState.lowFlow ?: return
    val recheckAt = System.currentTimeMillis() + 15 * 60_000L
    uiState = uiState.copy(lowFlow = flow.copy(recheckAt = recheckAt))
    ReminderScheduler.scheduleLowFlow(app, recheckAt)
  }

  fun logManualReading(mgDl: Int, measuredAt: Long = System.currentTimeMillis(), onDone: (String) -> Unit = {}) {
    viewModelScope.launch {
      runCatching {
        repository.logManualReading(mgDl, measuredAt).also { id ->
          if (sharingStore.viewerOwnerId() == null) {
            AlertNotifier.notifyReading(app, id, mgDl, "ok", "manual", measuredAt)
          }
        }
      }.onSuccess(onDone)
    }
  }

  fun editManualReading(id: String, mgDl: Int, measuredAt: Long) {
    viewModelScope.launch { repository.editManualReading(id, mgDl, measuredAt) }
  }

  fun voidManualReading(id: String) {
    viewModelScope.launch { repository.voidManualReading(id) }
  }

  fun logDose(penId: String, units: Double, purpose: DosePurpose, takenAt: Long = System.currentTimeMillis(), readingId: String? = null) {
    viewModelScope.launch {
      repository.logInsulin(penId, units, purpose, takenAt, readingId)
    }
  }

  fun editDose(id: String, penId: String, units: Double, purpose: DosePurpose, takenAt: Long, readingId: String?) {
    viewModelScope.launch { repository.editInsulin(id, penId, units, purpose, takenAt, readingId) }
  }

  fun voidDose(id: String) {
    viewModelScope.launch { repository.voidInsulin(id) }
  }

  fun logEvent(
    type: EventType,
    value: Double? = null,
    unit: String? = null,
    tags: List<String> = emptyList(),
    text: String? = null,
    occurredAt: Long = System.currentTimeMillis(),
    readingId: String? = null,
    shared: Boolean = false,
  ) {
    viewModelScope.launch {
      repository.logEvent(type, value, unit, tags, text, occurredAt, readingId, shared)
    }
  }

  fun editEvent(
    id: String,
    type: EventType,
    value: Double?,
    unit: String?,
    tags: List<String>,
    text: String?,
    occurredAt: Long,
    readingId: String?,
    shared: Boolean,
  ) {
    viewModelScope.launch { repository.editEvent(id, type, value, unit, tags, text, occurredAt, readingId, shared) }
  }

  fun voidEvent(id: String) {
    viewModelScope.launch { repository.voidEvent(id) }
  }

  fun setActiveBasal(penId: String) {
    viewModelScope.launch { repository.setActiveBasal(penId) }
  }

  fun archivePen(penId: String) {
    viewModelScope.launch { repository.archivePen(penId) }
  }

  fun updatePenPreset(penId: String, name: String, step: Double) {
    viewModelScope.launch { repository.updatePenPreset(penId, name, step) }
  }

  fun updateTarget(id: String, timeFrom: Int, timeTo: Int, low: Int, high: Int) {
    viewModelScope.launch { repository.updateTarget(id, timeFrom, timeTo, low, high) }
  }

  fun updateGlucoseReminder(enabled: Boolean, intervalHours: Int) {
    ReminderScheduler.updateGlucose(app, enabled, intervalHours)
    uiState = uiState.copy(reminders = ReminderScheduler.settings(app))
  }

  fun updateBasalReminder(enabled: Boolean, minuteOfDay: Int) {
    ReminderScheduler.updateBasal(app, enabled, minuteOfDay)
    uiState = uiState.copy(reminders = ReminderScheduler.settings(app))
  }

  fun onAssociationFailed(message: String) {
    uiState = uiState.copy(meterStatus = "Couldn't pair: $message", bonding = false)
  }

  fun onAssociated(mac: String?, id: Int?) {
    if (mac.isNullOrBlank()) {
      uiState = uiState.copy(meterStatus = "Couldn't pair: no meter selected")
      return
    }
    association.saveAssociation(mac, id)
    association.ensureObserving()
    val device = association.associatedDevice()
    if (device == null) {
      uiState = uiState.copy(meterStatus = "Couldn't pair: meter not found")
      return
    }
    if (bondJob?.isActive == true) return
    bondJob = viewModelScope.launch {
      uiState = uiState.copy(bonding = true, paired = true, meterStatus = "Pairing with your meter. Enter the PIN from the back of the meter in the phone pop-up.")
      val alreadyBonded = runCatching {
        device.bondState == BluetoothDevice.BOND_BONDED
      }.getOrDefault(false)
      val bonded = alreadyBonded || association.bondAndAwait(device)
      association.ensureObserving()
      uiState = uiState.copy(
        bonding = false,
        paired = association.associatedMac() != null,
        meterStatus = if (bonded) "Meter paired. Ready to sync." else "Pairing didn't finish. Try again.",
      )
      if (bonded) MeterBackgroundService.start(app)
    }
  }

  fun syncMeter(forceAll: Boolean = false) {
    if (uiState.syncing || uiState.bonding) return
    uiState = uiState.copy(syncing = true, meterStatus = if (forceAll) "Loading all meter readings..." else "Syncing with your meter...")
    viewModelScope.launch {
      try {
        val summary = MeterSyncManager(app).sync(forceAll)
        val message = when {
          summary.noRecords -> "No readings found on the meter."
          summary.fetched == 0 -> "No new readings."
          else -> "Checked ${summary.fetched} readings, added ${summary.added} new. ${summary.total} saved in total."
        }
        uiState = uiState.copy(syncing = false, meterStatus = message)
      } catch (_: SecurityException) {
        uiState = uiState.copy(syncing = false, meterStatus = "Couldn't sync: Bluetooth permission is missing.")
      } catch (e: Exception) {
        uiState = uiState.copy(syncing = false, meterStatus = "Couldn't sync: ${e.message ?: "unknown error"}")
      }
    }
  }

  fun scanServices() {
    if (uiState.scanning) return
    val device = association.associatedDevice() ?: run {
      uiState = uiState.copy(meterStatus = "Pair your meter before listing services.")
      return
    }
    uiState = uiState.copy(scanning = true, services = emptyList(), meterStatus = "Listing Bluetooth services...")
    viewModelScope.launch {
      try {
        val services = withContext(Dispatchers.IO) { scanner.scan(device) }
        uiState = uiState.copy(scanning = false, services = services, meterStatus = "Bluetooth services listed.")
      } catch (_: SecurityException) {
        uiState = uiState.copy(scanning = false, meterStatus = "Couldn't list services: Bluetooth permission is missing.")
      } catch (e: Exception) {
        uiState = uiState.copy(scanning = false, meterStatus = "Couldn't list services: ${e.message ?: "unknown error"}")
      }
    }
  }

  companion object {
    fun factory(application: Application): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
      @Suppress("UNCHECKED_CAST")
      override fun <T : ViewModel> create(modelClass: Class<T>): T = GlyviaViewModel(application) as T
    }
  }
}

