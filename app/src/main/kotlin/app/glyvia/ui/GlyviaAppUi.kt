package app.glyvia.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.glyvia.R
import app.glyvia.domain.EventType
import app.glyvia.ui.theme.HeaderInRange
import kotlinx.coroutines.delay

private enum class MainTab(val label: String, val icon: Int) {
  HOME("Home", R.drawable.ic_nav_home),
  INSULIN("Insulin", R.drawable.ic_nav_insulin),
  CONTEXT("Notes", R.drawable.ic_nav_notes),
  HISTORY("History", R.drawable.ic_nav_history),
  VIEWER("Viewer", R.drawable.ic_nav_viewer),
  EMERGENCY("Emergency", R.drawable.ic_nav_emergency),
  CLOUD("Cloud", R.drawable.ic_nav_cloud),
}
private enum class SubScreen { CONNECT, REMINDERS, CLOUD, SETTINGS }

private val ownerTabs = listOf(MainTab.HOME, MainTab.INSULIN, MainTab.CONTEXT, MainTab.HISTORY)
private val viewerTabs = listOf(MainTab.VIEWER, MainTab.EMERGENCY, MainTab.CLOUD)

@Composable
fun GlyviaAppUi(
  viewModel: GlyviaViewModel,
  onPairMeter: () -> Unit,
) {
  val state = viewModel.uiState
  val viewerMode = state.cloud.viewerMode
  var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
  var subScreen by rememberSaveable { mutableStateOf<SubScreen?>(null) }
  var returnToSettings by rememberSaveable { mutableStateOf(false) }
  val orderedTabs = if (viewerMode) viewerTabs else ownerTabs
  val reduceMotion = rememberReducedMotion()
  var showSplash by rememberSaveable { mutableStateOf(true) }
  LaunchedEffect(Unit) {
    if (showSplash) {
      delay(900)
      showSplash = false
    }
  }

  LaunchedEffect(viewerMode) {
    val tabs = if (viewerMode) viewerTabs else ownerTabs
    if (tab !in tabs) tab = tabs.first()
    subScreen = null
    returnToSettings = false
  }

  val activeLowFlow = state.lowFlow
  val darkSystem = isSystemInDarkTheme()
  val lightBackground = !showSplash && !darkSystem && subScreen == null && activeLowFlow == null && !(tab == MainTab.HOME && state.latestEntry != null)
  val view = LocalView.current
  val window = (LocalContext.current as? Activity)?.window
  DisposableEffect(window, view, lightBackground) {
    if (window != null) {
      WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = lightBackground
    }
    onDispose {}
  }
  if (showSplash) {
    Surface(modifier = Modifier.fillMaxSize(), color = HeaderInRange) {
      Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Image(
          painter = painterResource(R.drawable.ic_launcher_monochrome),
          contentDescription = null,
          modifier = Modifier.size(112.dp),
        )
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineLarge,
          fontWeight = FontWeight.ExtraBold,
          color = Color.White,
        )
      }
    }
    return
  }

  if (activeLowFlow != null) {
    BackHandler { viewModel.dismissLowFlow() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        LowGlucoseScreen(
          state = state,
          onLogCarbs = { grams ->
            viewModel.logEvent(
              type = EventType.CARBS,
              value = grams,
              unit = "g",
              tags = listOf("Fast carbs", "Low treatment"),
              text = "Fast carbs for low glucose",
              occurredAt = System.currentTimeMillis(),
              readingId = activeLowFlow.entry.id,
              shared = false,
            )
          },
          onRecheck = { mgDl -> viewModel.logManualReading(mgDl) },
          onStartTimerAgain = { viewModel.startLowFlowTimer() },
          onDismiss = { viewModel.dismissLowFlow() },
        )
      }
    }
    return
  }

  if (state.showOnboarding) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        OnboardingScreen(
          onSkip = { viewModel.completeOnboarding() },
          onSignIn = {
            viewModel.completeOnboarding()
            returnToSettings = false
            subScreen = SubScreen.CLOUD
          },
          onConnectMeter = {
            viewModel.completeOnboarding()
            returnToSettings = false
            subScreen = SubScreen.CONNECT
          },
        )
      }
    }
    return
  }

  BackHandler(enabled = subScreen != null) {
    if (returnToSettings) {
      returnToSettings = false
      subScreen = SubScreen.SETTINGS
    } else {
      subScreen = null
    }
  }

  fun closeSubScreen() {
    if (returnToSettings) {
      returnToSettings = false
      subScreen = SubScreen.SETTINGS
    } else {
      subScreen = null
    }
  }

  when (subScreen) {
    SubScreen.SETTINGS -> {
      Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        SettingsScreen(
          state = state,
          onBack = { subScreen = null },
          onOpenMeter = {
            returnToSettings = true
            subScreen = SubScreen.CONNECT
          },
          onOpenReminders = {
            returnToSettings = true
            subScreen = SubScreen.REMINDERS
          },
          onOpenCloud = {
            returnToSettings = true
            subScreen = SubScreen.CLOUD
          },
          onSignOut = { viewModel.cloudSignOut() },
        )
      }
      return
    }
    SubScreen.CONNECT -> {
      Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        ConnectMeterScreen(
          state = state,
          onBack = ::closeSubScreen,
          onPair = onPairMeter,
          onSync = { viewModel.syncMeter(forceAll = false) },
          onFetchAll = { viewModel.syncMeter(forceAll = true) },
          onScanGatt = { viewModel.scanServices() },
        )
      }
      return
    }
    SubScreen.REMINDERS -> {
      Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        RemindersScreen(
          state = state,
          onBack = ::closeSubScreen,
          onUpdateGlucose = { enabled, hours -> viewModel.updateGlucoseReminder(enabled, hours) },
          onUpdateBasal = { enabled, minute -> viewModel.updateBasalReminder(enabled, minute) },
        )
      }
      return
    }
    SubScreen.CLOUD -> {
      Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
        GlyviaCloudScreen(state = state, viewModel = viewModel, onBack = ::closeSubScreen)
      }
      return
    }
    null -> Unit
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    bottomBar = {
      NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
      ) {
        orderedTabs.forEach { option ->
          val selected = tab == option
          NavigationBarItem(
            selected = selected,
            onClick = {
              tab = option
              subScreen = null
              returnToSettings = false
            },
            colors = NavigationBarItemDefaults.colors(
              selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
              selectedTextColor = MaterialTheme.colorScheme.onSurface,
              indicatorColor = MaterialTheme.colorScheme.primaryContainer,
              unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
              unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            icon = {
              Icon(
                painter = painterResource(option.icon),
                contentDescription = null,
              )
            },
            label = {
              val density = LocalDensity.current
              CompositionLocalProvider(
                LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f)),
              ) {
                Text(
                  text = option.label,
                  style = MaterialTheme.typography.labelMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
          )
        }
      }
    },
  ) { innerPadding ->
    val direction = LocalLayoutDirection.current
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(
          start = innerPadding.calculateStartPadding(direction),
          top = if (tab == MainTab.HOME) 0.dp else innerPadding.calculateTopPadding(),
          end = innerPadding.calculateEndPadding(direction),
          bottom = innerPadding.calculateBottomPadding(),
        )
        .background(MaterialTheme.colorScheme.background),
    ) {
      AnimatedContent(
        targetState = tab,
        transitionSpec = {
          val forward = orderedTabs.indexOf(targetState) > orderedTabs.indexOf(initialState)
          val slideSign = if (forward == (direction == LayoutDirection.Ltr)) 1 else -1
          if (reduceMotion) {
            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
          } else {
            val enter = fadeIn(tween(220)) + slideInHorizontally(tween(220)) { width ->
              (width * 0.10f * slideSign).toInt()
            }
            val exit = fadeOut(tween(140)) + slideOutHorizontally(tween(140)) { width ->
              (-width * 0.10f * slideSign).toInt()
            }
            (enter togetherWith exit) using SizeTransform(clip = false)
          }
        },
        label = "tab",
      ) { currentTab ->
        when (currentTab) {
          MainTab.HOME -> HomeScreen(
            state = state,
            onConnectMeter = { subScreen = SubScreen.CONNECT },
            onSettings = {
              returnToSettings = false
              subScreen = SubScreen.SETTINGS
            },
            onLogInsulin = { tab = MainTab.INSULIN },
            onAddContext = { tab = MainTab.CONTEXT },
            onReopenLowFlow = { viewModel.reopenLowFlow() },
            onAddManualReading = { value -> viewModel.logManualReading(value) },
          )
          MainTab.INSULIN -> InsulinScreen(
            state = state,
            onLogDose = { penId, units, purpose, takenAt, readingId ->
              viewModel.logDose(penId, units, purpose, takenAt, readingId)
            },
            onEditDose = { id, penId, units, purpose, takenAt, readingId ->
              viewModel.editDose(id, penId, units, purpose, takenAt, readingId)
            },
            onVoidDose = { viewModel.voidDose(it) },
            onSetActiveBasal = { viewModel.setActiveBasal(it) },
            onArchivePen = { viewModel.archivePen(it) },
            onUpdatePreset = { id, name, step -> viewModel.updatePenPreset(id, name, step) },
          )
          MainTab.CONTEXT -> ContextScreen(
            state = state,
            onLogEvent = { type, value, unit, tags, text, occurredAt, readingId, shared ->
              viewModel.logEvent(type, value, unit, tags, text, occurredAt, readingId, shared)
            },
            onEditEvent = { id, type, value, unit, tags, text, occurredAt, readingId, shared ->
              viewModel.editEvent(id, type, value, unit, tags, text, occurredAt, readingId, shared)
            },
            onVoidEvent = { viewModel.voidEvent(it) },
          )
          MainTab.HISTORY -> HistoryScreen(
            state = state,
            onEditTarget = { id, timeFrom, timeTo, low, high ->
              viewModel.updateTarget(id, timeFrom, timeTo, low, high)
            },
            onEditManual = { id, mgDl, measuredAt -> viewModel.editManualReading(id, mgDl, measuredAt) },
            onVoidManual = { viewModel.voidManualReading(it) },
          )
          MainTab.VIEWER -> ViewerScreen(
            state = state,
            onRefresh = { viewModel.viewerRefresh() },
            onSettings = {
              returnToSettings = false
              subScreen = SubScreen.SETTINGS
            },
          )
          MainTab.EMERGENCY -> ViewerEmergencyScreen(
            state = state,
            onRefresh = { viewModel.viewerRefresh() },
          )
          MainTab.CLOUD -> GlyviaCloudScreen(
            state = state,
            viewModel = viewModel,
            onBack = { tab = MainTab.VIEWER },
          )
        }
      }
    }
  }
}

@Composable
private fun GlyviaCloudScreen(
  state: GlyviaUiState,
  viewModel: GlyviaViewModel,
  onBack: () -> Unit,
) {
  CloudScreen(
    state = state.cloud,
    onBack = onBack,
    onSignIn = { email, password -> viewModel.cloudSignIn(email, password) },
    onSignUp = { email, password -> viewModel.cloudSignUp(email, password) },
    onSignOut = { viewModel.cloudSignOut() },
    onSyncNow = { viewModel.cloudSyncNow() },
    onRefresh = { viewModel.refreshCloudState() },
    onCreateInvite = { viewModel.cloudCreateInvite() },
    onRevokeViewer = { viewModel.cloudRevokeViewer() },
    onAcceptInvite = { code -> viewModel.cloudAcceptInvite(code) },
    onSaveVeryHigh = { value -> viewModel.cloudSaveAlertVeryHigh(value) },
  )
}


