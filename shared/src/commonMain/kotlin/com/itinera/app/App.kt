package com.itinera.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.coroutines.cancellation.CancellationException
import com.itinera.app.data.AppleSignInResult
import com.itinera.app.data.FeatureBadges
import com.itinera.app.data.GoogleSignInResult
import com.itinera.app.data.PackingGroups
import com.itinera.app.data.TripRepository
import com.itinera.app.data.greetingDestinationForTrip
import com.itinera.app.data.imageQueryForTrip
import com.itinera.app.data.packingSuggestions
import com.itinera.app.data.rememberAppleSignInHelper
import com.itinera.app.data.rememberGoogleSignInHelper
import com.itinera.app.i18n.Language
import com.itinera.app.i18n.LocalStrings
import com.itinera.app.i18n.stringsFor
import com.itinera.app.i18n.systemLanguage
import com.itinera.app.model.ExpenseCategory
import com.itinera.app.model.isForeign
import com.itinera.app.model.Trip
import com.itinera.app.model.toNeraItinerary
import com.itinera.app.model.canEdit
import com.itinera.app.model.canSeeDocument
import com.itinera.app.model.isOwnedBy
import com.itinera.app.model.inferExpenseCategory
import com.itinera.app.ui.BackHandler
import com.itinera.app.ui.Navigator
import com.itinera.app.ui.Screen
import com.itinera.app.ui.components.PlaneLoader
import com.itinera.app.ui.components.drawPillShadow
import com.itinera.app.ui.rememberNavigator
import com.itinera.app.ui.screens.AboutScreen
import com.itinera.app.ui.screens.AccountScreen
import com.itinera.app.ui.screens.AddExpenseScreen
import com.itinera.app.ui.screens.AddLegScreen
import com.itinera.app.ui.screens.AddPlaceScreen
import com.itinera.app.ui.screens.AppearanceScreen
import com.itinera.app.ui.screens.ArchivedTripsScreen
import com.itinera.app.ui.screens.RecentlyDeletedScreen
import com.itinera.app.ui.screens.BackupStatusScreen
import com.itinera.app.ui.screens.CalendarScreen
import com.itinera.app.ui.screens.ChecklistScreen
import com.itinera.app.ui.screens.CompassScreen
import com.itinera.app.ui.screens.CreateAccountScreen
import com.itinera.app.ui.screens.CurrencyScreen
import com.itinera.app.ui.screens.DocumentViewerScreen
import com.itinera.app.ui.screens.DocumentsScreen
import com.itinera.app.ui.screens.EditProfileScreen
import com.itinera.app.ui.screens.EmergencyScreen
import com.itinera.app.ui.screens.NeraChatScreen
import com.itinera.app.ui.screens.ExportTripsScreen
import com.itinera.app.ui.screens.tripPhase
import com.itinera.app.ui.screens.statusLabel
import com.itinera.app.data.tripStartsInDays
import com.itinera.app.ui.screens.ChangePasswordScreen
import com.itinera.app.ui.screens.TripPhase
import kotlinx.datetime.LocalDate
import com.itinera.app.ui.screens.HelpScreen
import com.itinera.app.ui.screens.FeedbackScreen
import com.itinera.app.ui.screens.LanguageScreen
import com.itinera.app.ui.screens.LoginScreen
import com.itinera.app.ui.screens.MembersScreen
import com.itinera.app.ui.screens.NotificationsScreen
import com.itinera.app.ui.screens.SettingsScreen
import com.itinera.app.ui.screens.SplitScreen
import com.itinera.app.ui.screens.StartupVideoScreen
import com.itinera.app.ui.screens.TranslateScreen
import com.itinera.app.ui.screens.TravellersScreen
import com.itinera.app.ui.screens.TripDetailScreen
import com.itinera.app.ui.screens.TripExpensesScreen
import com.itinera.app.ui.screens.TripMapScreen
import com.itinera.app.ui.screens.TripsHomeScreen
import com.itinera.app.ui.screens.TripTemplatesScreen
import com.itinera.app.ui.screens.CommunityFeedScreen
import com.itinera.app.ui.screens.ShareItineraryScreen
import com.itinera.app.ui.screens.TripTemplateDetailScreen
import com.itinera.app.ui.screens.WeatherScreen
import com.itinera.app.ui.screens.WorldClockScreen
import com.itinera.app.ui.screens.formatMoney
import com.itinera.app.ui.screens.languageForCountry
import com.itinera.app.ui.theme.ItineraTheme
import com.itinera.app.ui.theme.ThemeMode
import com.itinera.app.ui.theme.itinera
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.math.abs
import kotlin.time.Clock
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.border


/**
 * App root. Owns the global state and routes the current screen.
 */
@Composable
fun App() {
    val repository = remember { TripRepository() }

    var language by remember {
        mutableStateOf(Language.ENGLISH)
    }

    var themeMode by remember {
        mutableStateOf(ThemeMode.SYSTEM)
    }

    val navigator = rememberNavigator(Screen.Login)

    var authChecked by remember {
        mutableStateOf(false)
    }

    var startupFinished by rememberSaveable {
        mutableStateOf(false)
    }

    // Authentication check runs while startup video is playing
    LaunchedEffect(Unit) {
        val uid = repository.authService.currentUid

        if (uid != null) {
            var profile: com.itinera.app.model.UserProfile? = null

            try {
                profile = repository.profileService.loadProfile(uid)

                if (profile != null) {
                    repository.updateProfile(profile)
                }
            } catch (e: Exception) {
                // Ignore profile loading failure here
            }

            repository.migrateToSharedIfNeeded(uid)
            repository.migrateDocsExpensesIfNeeded(uid)

            repository.startSync()

            repository.accountStore.remember(
                com.itinera.app.data.RememberedAccount(
                    uid = uid,
                    email = repository.profile.email,
                    name = repository.profile.fullName,
                    photoUrl = repository.profile.photoUrl,
                    method = repository.authService.currentSignInMethod(),
                )
            )

            repository.rescheduleAllReminders()

            navigator.resetTo(Screen.Home)
        }

        authChecked = true
    }

    val activeStrings = stringsFor(
        if (language == Language.SYSTEM) {
            systemLanguage()
        } else {
            language
        }
    )

    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // App is ready only after:
    // 1. Startup video has finished
    // 2. Authentication check has finished
    val readyToEnterApp = startupFinished && authChecked

    // The theme wraps the crossfade, not just the app: the startup screen used to
    // render outside it against a hardcoded white, which flashed white on launch
    // for anyone in dark mode.
    ItineraTheme(
        darkTheme = darkTheme
    ) {
        Crossfade(
            targetState = readyToEnterApp,
            animationSpec = tween(
                durationMillis = 350
            ),
            label = "StartupToApp"
        ) { appReady ->

            if (!appReady) {

                StartupVideoScreen(
                    onFinished = {
                        startupFinished = true
                    }
                )

            } else {

                CompositionLocalProvider(
                    LocalStrings provides activeStrings
                ) {
                    AppContent(
                        repository = repository,
                        navigator = navigator,
                        language = language,
                        themeMode = themeMode,
                        onLanguageChange = {
                            language = it
                        },
                        onThemeChange = {
                            themeMode = it
                        }
                    )
                }
            }
        }
    }
}
private data class NavItem(
    val icon: ImageVector,
    val label: String,
    val screen: Screen,
    val photoModel: Any? = null,   // if set, the tab shows this image instead of the icon
)

@Composable
private fun AppContent(
    repository: TripRepository,
    navigator: Navigator,
    language: Language,
    themeMode: ThemeMode,
    onLanguageChange: (Language) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
) {
    val s = LocalStrings.current
    val current = navigator.current
    val focusManager = LocalFocusManager.current

    BackHandler(enabled = navigator.canGoBack) {
        navigator.back()
    }

    val scope = rememberCoroutineScope()
    val googleHelper = rememberGoogleSignInHelper()   // confirm identity before deleting the account
    val appleHelper = rememberAppleSignInHelper()
    val topLevel = remember { setOf(Screen.Home, Screen.Calendar, Screen.Currency, Screen.Split, Screen.Settings) }

    // Bumped by the nav bar's search button. Home watches it and opens its search
    // field, so the button works from any tab rather than only on Home.
    var searchRequest by remember { mutableStateOf(0) }

    var prefillEmail by remember { mutableStateOf("") }
    // Set when "Switch account" targets a remembered Google/Apple account, so Login
    // re-triggers that provider's own sign-in sheet instead of showing the form.
    var quickSwitchMethod by remember { mutableStateOf<String?>(null) }

    // Scroll-to-shrink logic
    var barScale by remember { mutableStateOf(1f) }
    val animatedScale by animateFloatAsState(
        targetValue = barScale,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "barScale"
    )

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -5) {
                    barScale = 0.85f
                } else if (available.y > 5) {
                    barScale = 1f
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(current) {
        barScale = 1f
    }

    LaunchedEffect(current, repository.tripsSyncedOnce) {
        val pending = PendingDeepLink.tripId
        if (pending != null && repository.tripById(pending) != null) {
            PendingDeepLink.tripId = null
            navigator.push(Screen.TripDetail(pending))
        }
    }

    LaunchedEffect(repository.tripsSyncedOnce) {
        if (repository.tripsSyncedOnce) {
            repository.purgeExpiredTrips()          // erase trips that have sat in "Recently deleted" for over 30 days
            repository.backfillMissingTripImages()
        }
    }

    // ===== app-level message pill =====
    var pillMessage by remember { mutableStateOf<String?>(null) }
    // "New" chip on the Discover Templates pill until the user first opens Discover after the update that added it.
    var discoverIsNew by remember { mutableStateOf(FeatureBadges.isNew(FeatureBadges.DISCOVER_TEMPLATES)) }
    LaunchedEffect(pillMessage) {
        if (pillMessage != null) {
            delay(2000)
            pillMessage = null
        }
    }

    // Undo snackbar: shown after deleting a trip or an expense. A newer request replaces the current one.
    var undoRequest by remember { mutableStateOf<UndoRequest?>(null) }
    LaunchedEffect(undoRequest) {
        if (undoRequest != null) { delay(6000); undoRequest = null }
    }
    var pillMessageTop by remember { mutableStateOf<String?>(null) }

    // An itinera://s/<id> link (or a tap on a shared-itinerary link): open it once the user is signed in and loaded.
    LaunchedEffect(PendingDeepLink.sharedId, repository.tripsSyncedOnce) {
        val sharedId = PendingDeepLink.sharedId
        if (sharedId != null && repository.tripsSyncedOnce) {
            // Clearing the id changes this effect's own key, which restarts the effect and would cancel a load running
            // inside it. So the load runs in the screen's scope instead, which that restart can't touch.
            PendingDeepLink.sharedId = null
            scope.launch {
                val opened = repository.openSharedItinerary(sharedId)
                if (opened == null) pillMessage = s.shareLinkNotFound
                else navigator.push(Screen.TripTemplateDetail(opened.id))
            }
        }
    }

    LaunchedEffect(pillMessageTop) {
        if (pillMessageTop != null) { delay(2000); pillMessageTop = null }
    }

    val scheduler = remember { NotificationScheduler() }

    var lastSyncedAt by remember { mutableStateOf<Long?>(null) }
    var syncing by remember { mutableStateOf(false) }

    val showBottomBar = current in topLevel

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            }
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(nestedScrollConnection),
    ) {
        val stateHolder = rememberSaveableStateHolder()
        // Preserve each screen's rememberSaveable state (e.g. scroll position) across
        // navigation. This hand-rolled `when` navigator drops a screen from composition
        // when another is pushed; keying by the screen's type name restores its state
        // (scroll, expanded rows, field text) when we return to it.
        stateHolder.SaveableStateProvider(current::class.simpleName ?: "screen") {
            when (current) {
                Screen.Login -> LoginScreen(
                    authService = repository.authService,
                    prefillEmail = prefillEmail,
                    quickSwitchMethod = quickSwitchMethod,
                    onAuthed = {
                        scope.launch {
                            val uid = repository.authService.currentUid
                            if (uid != null) {
                                try {
                                    val existing = repository.profileService.loadProfile(uid)
                                    if (existing != null) {
                                        repository.updateProfile(existing)
                                    } else {
                                        val googleProfile = repository.authService.currentUserProfile()
                                        if (googleProfile != null) {
                                            repository.updateProfile(googleProfile)
                                            repository.profileService.saveProfile(uid, googleProfile)
                                        }
                                    }
                                } catch (e: Exception) { }

                                repository.accountStore.remember(
                                    com.itinera.app.data.RememberedAccount(
                                        uid = uid,
                                        email = repository.profile.email,
                                        name = repository.profile.fullName,
                                        photoUrl = repository.profile.photoUrl,
                                        method = repository.authService.currentSignInMethod(),
                                    )
                                )

                                repository.migrateToSharedIfNeeded(uid)
                                repository.migrateDocsExpensesIfNeeded(uid)
                                repository.startSync()
                                lastSyncedAt = nowMillisApp()
                            }
                            navigator.resetTo(Screen.Home)
                            prefillEmail = ""
                            quickSwitchMethod = null
                        }
                    },
                    onCreateAccount = { navigator.push(Screen.CreateAccount) },
                    onMessage = { pillMessage = it },
                )

                Screen.LanguagePicker -> LanguageScreen(
                    selected = language,
                    onSelect = onLanguageChange,
                    onBack = { navigator.back() },
                    // ⬅ CHANGED — was languageForCountry(whereYouAre(trips)), which
                    // suggested the language of whatever trip you're mid-travel on
                    // instead of where you actually live. Someone in France planning
                    // a Germany trip would get German offered, not French.
                    localLanguage = languageForCountry(deviceCountryName()),
                )

                else -> {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        when (val screen = current) {
                            Screen.CreateAccount -> CreateAccountScreen(
                                authService = repository.authService,
                                onBack = { navigator.back() },
                                onMessage = { pillMessage = it },
                                onCreate = { profile ->
                                    repository.updateProfile(profile)
                                    scope.launch {
                                        val uid = repository.authService.currentUid
                                        if (uid != null) {
                                            try {
                                                repository.profileService.saveProfile(uid, profile)
                                            } catch (e: Exception) {}
                                        }
                                    }
                                    quickSwitchMethod = null
                                    navigator.resetTo(Screen.Login)
                                    pillMessage = s.accountCreated
                                },
                            )

                            is Screen.Home -> TripsHomeScreen(
                                searchRequest = searchRequest,
                                trips = repository.activeTrips(),
                                isLoading = !repository.tripsSyncedOnce,
                                onOpenTrip = { navigator.push(Screen.TripDetail(it)) },
                                onCreateTrip = { name ->
                                    val id = repository.addTrip(name)
                                    scope.launch {
                                        val trip = repository.tripById(id)
                                        if (trip != null) {
                                            val url = repository.unsplashApi.fetchImage(imageQueryForTrip(trip))
                                            if (url != null) repository.updateTripImage(id, url)
                                        }
                                    }
                                },
                                onRenameTrip = { id, name -> repository.updateTrip(id, name) },
                                onPinTrip = { repository.togglePin(it) },
                                onArchiveTrip = { repository.toggleArchive(it) },
                                onDeleteTrip = { id -> repository.deleteTripUndoable(id)?.let { undo -> undoRequest = UndoRequest(s.tripDeleted, undo) } },
                                onPlanWithNera = { navigator.push(Screen.Nera()) },
                                onOpenTemplates = {
                                    FeatureBadges.markSeen(FeatureBadges.DISCOVER_TEMPLATES)
                                    discoverIsNew = false
                                    navigator.push(Screen.TripTemplates)
                                },
                                showDiscoverNew = discoverIsNew,
                                currentUid = repository.authService.currentUid ?: "",
                                onOpenMembers = { navigator.push(Screen.Members(it)) },
                                onJoinByCode = { repository.joinTripByCode(it) },
                                pinnedTripIds = repository.profile.pinnedTripIds.toSet(),
                            )

                            Screen.Currency -> CurrencyScreen(
                                onMessage = { pillMessage = it },
                            )

                            is Screen.TripDetail -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else {
                                    LaunchedEffect(screen.tripId) {
                                        repository.ensureOwnerTraveller(screen.tripId)
                                        repository.reconcileMembersToTravellers(screen.tripId)
                                        repository.restampDocumentAccess(screen.tripId)
                                    }
                                    TripDetailScreen(
                                    trip = trip,
                                    activities = repository.activitiesForTrip(screen.tripId),
                                    travellers = trip.travellers,
                                    currentUid = repository.authService.currentUid ?: "",
                                    onBack = { navigator.back() },
                                    onTravellers = { navigator.push(Screen.Travellers(screen.tripId)) },
                                    onUploadPostcardPhoto = { slot, bytes -> repository.uploadPostcardPhoto(screen.tripId, slot, bytes) },
                                    onRemovePostcardPhoto = { slot -> repository.removePostcardPhoto(screen.tripId, slot) },
                                    onLoadImageBytes = { url -> repository.loadBytes(url) },
                                    onDocuments = { navigator.push(Screen.TripDocuments(screen.tripId)) },
                                    onAskNera = { navigator.push(Screen.Nera(screen.tripId)) },
                                    onShare = { navigator.push(Screen.ShareItinerary(screen.tripId)) },
                                    onAddLeg = { navigator.push(Screen.AddLeg(screen.tripId)) },
                                    onAddPlace = { navigator.push(Screen.AddPlace(screen.tripId)) },
                                    onEditActivity = { actId -> navigator.push(Screen.EditPlace(screen.tripId, actId)) },
                                    onChecklist = { navigator.push(Screen.Checklist(screen.tripId)) },
                                    onToggleLeg = { repository.toggleLegCompleted(screen.tripId, it) },
                                    onEditLeg = { legId -> navigator.push(Screen.EditLeg(screen.tripId, legId)) },
                                    onDeleteLeg = { legId -> repository.deleteLegUndoable(screen.tripId, legId)?.let { undo -> undoRequest = UndoRequest(s.legDeleted, undo) } },
                                    onToggleActivity = { repository.toggleActivity(it) },
                                    onDeleteActivity = { id -> repository.deleteActivityUndoable(id)?.let { undo -> undoRequest = UndoRequest(s.placeDeleted, undo) } },
                                    onMoveEntries = { legs, acts -> repository.moveDayEntries(screen.tripId, legs, acts) },
                                    canEdit = trip.canEdit(repository.authService.currentUid ?: ""),
                                    //onMembers = { navigator.push(Screen.Members(screen.tripId)) },
                                    onMap = { navigator.push(Screen.TripMap(screen.tripId)) },
                                    expensesTotal = repository.expensesForTrip(screen.tripId).sumOf { it.amount },
                                    documents = repository.documents.filter { it.tripId == screen.tripId },
                                    onOpenDoc = { docId -> navigator.push(Screen.DocViewer(docId)) },
                                )
                                }
                            }

                            is Screen.AddPlace -> AddPlaceScreen(
                                onClose = { navigator.back() },
                                tripDates = repository.tripDates(screen.tripId),          // ⬅ ADD — day chips
                                onSave = { date, title, time, endTime, location, note ->  // ⬅ CHANGED
                                    repository.addActivity(screen.tripId, date, title, time, endTime, location, note)
                                    navigator.back()
                                },
                            )

                            is Screen.EditPlace -> {
                                val act = repository.activitiesForTrip(screen.tripId).firstOrNull { it.id == screen.activityId }
                                if (act == null) navigator.back()
                                else AddPlaceScreen(
                                    existing = act,
                                    onClose = { navigator.back() },
                                    tripDates = repository.tripDates(screen.tripId),          // ⬅ ADD
                                    onSave = { date, title, time, endTime, location, note ->  // ⬅ CHANGED
                                        repository.updateActivity(act.id, date, title, time, endTime, location, note)
                                        navigator.back()
                                    },
                                )
                            }

                            is Screen.AddLeg -> AddLegScreen(
                                travellers = repository.tripById(screen.tripId)?.travellers ?: emptyList(),
                                onClose = { navigator.back() },
                                onSave = { leg -> repository.addLeg(screen.tripId, leg); navigator.back() },
                            )

                            is Screen.EditLeg -> {
                                val trip = repository.tripById(screen.tripId)
                                val leg = trip?.legs?.firstOrNull { it.id == screen.legId }
                                if (leg == null) navigator.back()
                                else AddLegScreen(
                                    existing = leg,
                                    travellers = trip.travellers,
                                    onClose = { navigator.back() },
                                    onSave = { updated -> repository.updateLeg(screen.tripId, updated); navigator.back() },
                                    onDelete = { repository.deleteLeg(screen.tripId, screen.legId); navigator.back() },
                                )
                            }

                            is Screen.ArchivedTrips -> ArchivedTripsScreen(
                                trips = repository.archivedTrips(),
                                onBack = { navigator.back() },
                                onUnarchive = { repository.toggleArchive(it) },
                                onDelete = { id -> repository.deleteTripUndoable(id)?.let { undo -> undoRequest = UndoRequest(s.tripDeleted, undo) } },
                            )

                            is Screen.RecentlyDeleted -> RecentlyDeletedScreen(
                                trips = repository.deletedTrips
                                    .filter { it.isOwnedBy(repository.authService.currentUid ?: "") }
                                    .sortedByDescending { it.deletedAt },
                                daysLeft = { repository.daysLeftInTrash(it) },
                                onBack = { navigator.back() },
                                onRestore = { id -> repository.restoreTrip(id); pillMessage = s.tripRestored },
                                onDeleteForever = { id -> repository.deleteTripForever(id) },
                            )

                            is Screen.Travellers -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else {
                                    LaunchedEffect(screen.tripId) {
                                        repository.ensureOwnerTraveller(screen.tripId)
                                        repository.reconcileMembersToTravellers(screen.tripId)
                                        repository.restampDocumentAccess(screen.tripId)
                                    }
                                    TravellersScreen(
                                        travellers = trip.travellers,
                                        onBack = { navigator.back() },
                                        onAdd = { repository.addTraveller(screen.tripId, it) },
                                        onUpdate = { repository.updateTraveller(screen.tripId, it) },
                                        onDelete = { repository.removeTraveller(screen.tripId, it) },
                                        canEdit = trip.canEdit(repository.authService.currentUid ?: ""),
                                        currentUid = repository.authService.currentUid ?: "",
                                        blockedUserIds = repository.blockedUserIds,
                                        onReport = { uid, reason, details ->
                                            repository.reportMember(uid, screen.tripId, reason, details)
                                        },
                                        onBlock = { uid ->
                                            repository.blockUser(uid)
                                            pillMessage = s.memberBlocked
                                        },
                                        onUnblock = { uid ->
                                            repository.unblockUser(uid)
                                            pillMessage = s.memberUnblocked
                                        },
                                        onMessage = { pillMessage = it },
                                        memberRoles = trip.members,
                                        isOwner = trip.ownerId == repository.authService.currentUid,
                                        onSetRole = { uid, role -> repository.setMemberRole(screen.tripId, uid, role) },
                                    )
                                }
                            }

                            is Screen.Members -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else MembersScreen(
                                    trip = trip,
                                    currentUid = repository.authService.currentUid ?: "",
                                    blockedUserIds = repository.blockedUserIds,
                                    onSetRole = { uid, role -> repository.setMemberRole(screen.tripId, uid, role) },
                                    onRemoveMember = { uid -> repository.removeMember(screen.tripId, uid) },
                                    onCreateInvite = { repository.createTripInvite(it) },
                                    onReport = { uid, reason, details ->
                                        repository.reportMember(uid, screen.tripId, reason, details)
                                    },
                                    onBlock = { uid ->
                                        repository.blockUser(uid)
                                        pillMessage = s.memberBlocked
                                    },
                                    onUnblock = { uid ->
                                        repository.unblockUser(uid)
                                        pillMessage = s.memberUnblocked
                                    },
                                    onMessage = { pillMessage = it },
                                    onLeaveTrip = {
                                        scope.launch {
                                            val left = repository.leaveTrip(screen.tripId)
                                            if (left) navigator.resetTo(Screen.Home)
                                        }
                                    },
                                    onBack = { navigator.back() },
                                )
                            }

                            is Screen.TripDocuments -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else {
                                    LaunchedEffect(screen.tripId) {
                                        repository.ensureOwnerTraveller(screen.tripId)
                                        repository.reconcileMembersToTravellers(screen.tripId)
                                        repository.restampDocumentAccess(screen.tripId)
                                    }
                                    DocumentsScreen(
                                    trip = trip,
                                    // Other travellers' passes stay private: only the owner sees every document.
                                    documents = repository.documentsForTrip(screen.tripId)
                                        .filter { trip.canSeeDocument(it, repository.authService.currentUid ?: "") },
                                    activities = repository.activitiesForTrip(screen.tripId),
                                    isLoading = !repository.documentsSyncedOnce,
                                    onBack = { navigator.back() },
                                    onOpenDoc = { navigator.push(Screen.DocViewer(it)) },
                                    onDeleteDocument = { repository.deleteDocument(it) },
                                    onUpdateDocument = { docId, title, category, legId, segmentIndex, travellerId, activityId ->
                                        repository.updateDocument(docId, title, category, legId, segmentIndex, travellerId, activityId)
                                    },
                                    onMessage = { pillMessage = it },
                                    onUpload = { file, title, category, legId, segmentIndex, travellerId, activityId ->
                                        repository.addDocumentWithFile(
                                            tripId = screen.tripId, title = title, category = category,
                                            file = file, legId = legId, segmentIndex = segmentIndex, travellerIds = travellerId,
                                            activityId = activityId,
                                        )
                                    },
                                    canEdit = trip.canEdit(repository.authService.currentUid ?: "")
                                )
                                }
                            }

                            is Screen.DocViewer -> {
                                val doc = repository.documents.firstOrNull { it.id == screen.docId }
                                if (doc == null) navigator.back()
                                else DocumentViewerScreen(
                                    doc = doc,
                                    onBack = { navigator.back() },
                                    onLoadBytes = { url -> repository.downloadBytes(url) },
                                    onMessage = { pillMessage = it },
                                )
                            }

                            is Screen.Checklist -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) {
                                    navigator.back()
                                } else {
                                    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
                                    val items = repository.checklistForTrip(screen.tripId)
                                    val groups = PackingGroups(
                                        documents = s.documents,
                                        packing = s.packing,
                                        transport = s.transport,
                                        money = s.money,
                                        gadget = s.gadget,
                                        other = s.other,
                                    )

                                    var suggestions by remember(trip.id) {
                                        mutableStateOf(packingSuggestions(trip, emptyList(), groups, items.map { it.text }.toSet()))
                                    }

                                    LaunchedEffect(trip.id) {
                                        val weather = repository.fetchTripWeatherFor(trip)
                                        suggestions = packingSuggestions(trip, weather, groups, items.map { it.text }.toSet())
                                    }

                                    val days = tripStartsInDays(trip)
                                    val note = if (days == Int.MAX_VALUE) "" else statusLabel(trip, today, tripPhase(trip, today))

                                    ChecklistScreen(
                                        items = items,
                                        onBack = { navigator.back() },
                                        onToggle = { repository.toggleChecklistItem(it) },
                                        onAdd = { text, group -> repository.addChecklistItem(screen.tripId, text, group) },
                                        onDelete = { repository.deleteChecklistItem(it) },
                                        suggestions = suggestions,
                                        departureNote = note,
                                    )
                                }
                            }

                            is Screen.Split -> {
                                SplitScreen(
                                    trips = repository.activeTrips(),
                                    expenses = repository.expenses,
                                    onOpenTrip = { navigator.push(Screen.TripExpenses(it)) },
                                    isLoading = !repository.expensesSyncedOnce,
                                )
                            }
                            is Screen.TripExpenses -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else {
                                    LaunchedEffect(screen.tripId) {
                                        repository.ensureOwnerTraveller(screen.tripId)
                                        repository.reconcileMembersToTravellers(screen.tripId)
                                        repository.restampDocumentAccess(screen.tripId)
                                    }
                                    TripExpensesScreen(
                                        trip = trip,
                                        expenses = repository.expensesForTrip(screen.tripId),
                                        payments = repository.paymentsForTrip(screen.tripId),
                                        isLoading = !repository.expensesSyncedOnce,
                                        onBack = { navigator.back() },
                                        onAddExpense = { navigator.push(Screen.AddExpense(screen.tripId)) },
                                        onEditExpense = { navigator.push(Screen.AddExpense(screen.tripId, it)) },
                                        onDeleteExpense = { id -> repository.deleteExpenseUndoable(id)?.let { undo -> undoRequest = UndoRequest(s.expenseDeleted, undo) } },
                                        onSetCurrency = { repository.changeTripCurrency(screen.tripId, it) },
                                        canEdit = trip.canEdit(repository.authService.currentUid ?: ""),
                                        currentUid = repository.authService.currentUid ?: "",
                                        onSetSettled = { repository.setTripSettled(screen.tripId, it) },
                                        onMarkPaid = { from, to, amount ->
                                            repository.addPayment(screen.tripId, from, to, amount)
                                        },
                                        onDeletePayment = { repository.deletePayment(it) },
                                    )
                                }
                            }

                            is Screen.AddExpense -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else {
                                    val existing = screen.expenseId?.let { id -> repository.expenses.firstOrNull { it.id == id } }
                                    AddExpenseScreen(
                                        trip = trip,
                                        existing = existing,
                                        // New expenses start in the currency of the latest one (HUF while in Budapest).
                                        defaultCurrency = repository.expensesForTrip(screen.tripId)
                                            .maxByOrNull { it.createdAt }
                                            ?.let { if (it.isForeign) it.originalCurrency else trip.currencyCode }
                                            ?: trip.currencyCode,
                                        fetchRate = { from, to, day -> repository.currencyApi.fetchRateOn(from, to, day) },
                                        onBack = { navigator.back() },
                                        onSave = { rawExp ->
                                            val exp = if (rawExp.category == ExpenseCategory.OTHER) {
                                                rawExp.copy(category = inferExpenseCategory(rawExp.description))
                                            } else rawExp
                                            if (existing == null) {
                                                repository.addExpense(exp)
                                                scope.launch {
                                                    NotificationPermission.request()
                                                    repository.notificationScheduler.requestPermission()
                                                    repository.notificationScheduler.notifyNow(
                                                        id = "expense_added_${exp.id}",
                                                        title = "New Expense added to ${trip.title}",
                                                        body = "${exp.description} - ${formatMoney(exp.amount, trip.currencyCode)}",
                                                        tripId = trip.id,
                                                    )
                                                }
                                            } else {
                                                repository.updateExpense(exp)
                                            }
                                            navigator.back()
                                        },
                                    )
                                }
                            }

                            is Screen.TripMap -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else TripMapScreen(
                                    trip = trip,
                                    onBack = { navigator.back() },
                                    onBackfill = { repository.backfillLegCoordinates(screen.tripId) },
                                )
                            }

                            is Screen.ShareItinerary -> {
                                val trip = repository.tripById(screen.tripId)
                                if (trip == null) navigator.back()
                                else ShareItineraryScreen(
                                    trip = trip,
                                    activities = repository.activitiesForTrip(screen.tripId),
                                    onBack = { navigator.back() },
                                    loadExistingLinkId = { repository.sharedLinkFor(screen.tripId)?.id },
                                    onPublish = { build -> repository.publishItinerary(screen.tripId, build) },
                                    onUnpublish = { id -> repository.unpublishItinerary(id) },
                                    onMessage = { pillMessage = it },
                                    homeCity = repository.profile.city,
                                    authorUid = repository.authService.currentUid ?: "",
                                    loadStatus = { id -> repository.sharedItineraryStatus(id) },
                                )
                            }

                            Screen.Community -> CommunityFeedScreen(
                                items = repository.communityItems,
                                loading = repository.communityLoading,
                                onLoad = { popular -> scope.launch { repository.loadCommunity(popular) } },
                                onBack = { navigator.back() },
                                onOpen = { navigator.push(Screen.TripTemplateDetail(it)) },
                            )

                            Screen.TripTemplates -> {
                                LaunchedEffect(Unit) { repository.loadTripTemplates() }
                                TripTemplatesScreen(
                                    templates = repository.tripTemplates,
                                    isLoading = !repository.tripTemplatesSyncedOnce,
                                    onBack = { navigator.back() },
                                    onOpenTemplate = { navigator.push(Screen.TripTemplateDetail(it)) },
                                    onOpenCommunity = { navigator.push(Screen.Community) },
                                    onOpenSharedLink = { pasted ->
                                        scope.launch {
                                            val opened = repository.openSharedItinerary(pasted)
                                            if (opened == null) pillMessage = s.shareLinkNotFound
                                            else navigator.push(Screen.TripTemplateDetail(opened.id))
                                        }
                                    },
                                )
                            }

                            is Screen.TripTemplateDetail -> {
                                val template = repository.tripTemplates.firstOrNull { it.id == screen.templateId }
                                    ?: repository.importedTemplates[screen.templateId]
                                if (template == null) navigator.back()
                                else TripTemplateDetailScreen(
                                    onBlockAuthor = if (template.authorUid.isNotBlank() && template.authorUid != repository.authService.currentUid) {
                                        {
                                            repository.blockAuthor(template.authorUid)
                                            pillMessage = s.authorBlocked
                                            navigator.back()
                                        }
                                    } else null,
                                    onReport = if (template.id.startsWith("shared_")) { reason ->
                                        scope.launch {
                                            pillMessage = if (repository.reportSharedItinerary(template.id, reason)) s.reportSubmitted else s.reportFailed
                                        }
                                    } else null,
                                    template = template,
                                    onBack = { navigator.back() },
                                    onUseTemplate = { startDate ->
                                        val id = repository.addTripFromTemplate(template, startDate)
                                        if (template.id.startsWith("shared_")) scope.launch { repository.recordSharedCopy(template.id) }
                                        navigator.replace(Screen.TripDetail(id))
                                    },
                                    onEditWithNera = { startDate ->
                                        navigator.push(Screen.Nera(templateId = template.id, templateStartDate = startDate.toString()))
                                    },
                                )
                            }

                            Screen.Calendar -> CalendarScreen(
                                trips = repository.trips,
                                onMarkAdded = { tripId, legId -> repository.markLegAddedToCalendar(tripId, legId) },
                            )

                            Screen.Settings -> SettingsScreen(
                                profile = repository.profile,
                                onEditProfile = { navigator.push(Screen.EditProfile) },
                                onAccount = { navigator.push(Screen.Account) },
                                onAppearance = { navigator.push(Screen.Appearance) },
                                onOpenLanguage = { navigator.push(Screen.LanguagePicker) },
                                onNotifications = { navigator.push(Screen.Notifications) },
                                onWorldClock = { navigator.push(Screen.WorldClock) },
                                onEmergency = { navigator.push(Screen.Emergency) },
                                onWeather = { navigator.push(Screen.Weather) },
                                onTranslate = { navigator.push(Screen.Translate) },
                                onCompass = { navigator.push(Screen.Compass) },
                                onArchivedTrips = { navigator.push(Screen.ArchivedTrips) },
                                onRecentlyDeleted = { navigator.push(Screen.RecentlyDeleted) },
                                onExportTrips = { navigator.push(Screen.ExportTrips) },
                                onBackupStatus = { navigator.push(Screen.BackupStatus) },
                                onHelp = { navigator.push(Screen.Help) },
                                onFeedback = { navigator.push(Screen.Feedback) },
                                onAbout = { navigator.push(Screen.About) },
                                appearanceValue = when (themeMode) {
                                    ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) s.dark else s.light
                                    ThemeMode.LIGHT -> s.light
                                    ThemeMode.DARK -> s.dark
                                },
                                languageValue = if (language == Language.SYSTEM) systemLanguage().nativeName else language.nativeName,
                            )

                            Screen.Account -> {
                                // ⬅ FIX (back button) — accountStore.all() was read
                                // inline, so removing an account didn't recompose.
                                // The workaround was navigator.resetTo(Screen.Account),
                                // which WIPES THE BACK STACK — that's why the back
                                // arrow stopped working after removing an account.
                                //
                                // Local state refreshes the list without touching
                                // navigation. Same pattern as Screen.WorldClock below.
                                var accounts by remember {
                                    mutableStateOf(repository.accountStore.all())
                                }

                                AccountScreen(
                                    profile = repository.profile,
                                    accounts = accounts,
                                    currentUid = repository.authService.currentUid ?: "",
                                    onSwitchAccount = { account ->
                                        scope.launch {
                                            prefillEmail = account.email
                                            // Google/Apple: Login re-triggers that provider's own
                                            // sheet immediately, no form. Password: just pre-filled
                                            // + focused — see LoginScreen's quickSwitchMethod handling.
                                            quickSwitchMethod = account.method
                                            repository.clearLocal()
                                            repository.authService.signOut()
                                            navigator.resetTo(Screen.Login)
                                        }
                                    },
                                    onForgetAccount = { account ->
                                        repository.accountStore.forget(account.uid)
                                        accounts = repository.accountStore.all()   // ⬅ FIX
                                    },
                                    onAddAccount = {
                                        scope.launch {
                                            repository.clearLocal()
                                            // ⬅ FIX — clearLocal() only empties the
                                            // in-memory lists; without signOut() the
                                            // Firebase session survives, so the
                                            // LaunchedEffect at line 153 signs the old
                                            // user straight back in on next launch.
                                            repository.authService.signOut()
                                            quickSwitchMethod = null
                                            navigator.resetTo(Screen.Login)
                                        }
                                    },
                                    onLogOut = {
                                        scope.launch {
                                            repository.clearLocal()
                                            repository.authService.signOut()   // ⬅ FIX — same
                                            quickSwitchMethod = null
                                            navigator.resetTo(Screen.Login)
                                        }
                                    },
                                    confirmWithPassword = repository.authService.deletionConfirmMethod(getPlatform().isIos) == "password",
                                    onDeleteAccount = { password, onFinished ->
                                        // Runs in the app's scope so leaving the screen can't stop it halfway.
                                        scope.launch {
                                            val auth = repository.authService
                                            // Confirm who this is BEFORE touching any data. Firebase only deletes an
                                            // account after a recent sign-in, so without this the data was wiped and
                                            // the account itself survived.
                                            try {
                                                when (auth.deletionConfirmMethod(getPlatform().isIos)) {
                                                    "apple" -> when (val r = appleHelper.signIn()) {
                                                        is AppleSignInResult.Success -> auth.reauthenticateWithApple(r.credential)
                                                        AppleSignInResult.Cancelled -> { onFinished(null); return@launch }
                                                        is AppleSignInResult.Failed -> error(r.reason)
                                                    }
                                                    "google" -> when (val r = googleHelper.signIn()) {
                                                        is GoogleSignInResult.Success -> auth.reauthenticateWithGoogle(r.tokens)
                                                        GoogleSignInResult.Cancelled -> { onFinished(null); return@launch }
                                                        is GoogleSignInResult.Failed -> error(r.reason)
                                                    }
                                                    else -> auth.reauthenticate(password)
                                                }
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                println("ITINERA: DELETE ACCOUNT NOT CONFIRMED — ${e.message}")
                                                val usesPassword = auth.deletionConfirmMethod(getPlatform().isIos) == "password"
                                                onFinished(if (usesPassword && auth.isWrongPassword(e)) s.wrongCurrentPassword else s.couldntDeleteAccount)
                                                return@launch
                                            }

                                            val uid = auth.currentUid
                                            try {
                                                if (uid != null) {
                                                    repository.deleteAllUserData(uid)
                                                    repository.profileService.deleteProfile(uid)
                                                }
                                                // Best effort: the account is deleted even if Apple can't be reached.
                                                if (auth.deletionConfirmMethod(getPlatform().isIos) == "apple") appleHelper.revokeAccess()
                                                auth.deleteAccount()
                                                // ⬅ FIX (empty card) — the account was
                                                // deleted from Firebase but left in the
                                                // remembered list, so it kept appearing
                                                // as a row with nothing in it.
                                                if (uid != null) repository.accountStore.forget(uid)
                                                repository.clearLocal()
                                                quickSwitchMethod = null
                                                navigator.resetTo(Screen.Login)
                                                pillMessage = s.accountDeleted
                                                onFinished(null)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                println("ITINERA: DELETE ACCOUNT FAILED — ${e.message}")
                                                onFinished(s.couldntDeleteAccount)
                                            }
                                        }
                                    },
                                    onBack = { navigator.back() },
                                )
                            }

                            Screen.Notifications -> NotificationsScreen(
                                offsetMinutes = repository.profile.reminderOffsetMinutes,
                                hasPermission = scheduler.hasPermission(),
                                trips = repository.trips,
                                onChangeOffset = { newOffset ->
                                    val updated = repository.profile.copy(reminderOffsetMinutes = newOffset)
                                    repository.updateProfile(updated)
                                    repository.rescheduleAllReminders()
                                    scope.launch {
                                        val uid = repository.authService.currentUid
                                        if (uid != null) repository.profileService.saveProfile(uid, updated)
                                    }
                                },
                                onRequestPermission = {
                                    NotificationPermission.request()
                                    scope.launch { repository.notificationScheduler.requestPermission() }
                                },
                                onBack = { navigator.back() },
                            )

                            Screen.WorldClock -> {
                                var zones by remember { mutableStateOf(repository.worldClockStore.all()) }
                                WorldClockScreen(
                                    zones = zones,
                                    onAddZone = { label, zoneId ->
                                        repository.worldClockStore.add(label, zoneId)
                                        zones = repository.worldClockStore.all()
                                    },
                                    onRemoveZone = { entry ->
                                        repository.worldClockStore.remove(entry)
                                        zones = repository.worldClockStore.all()
                                    },
                                    onReorderZones = { reordered ->
                                        repository.worldClockStore.saveOrder(reordered)
                                        zones = repository.worldClockStore.all()
                                    },
                                    onBack = { navigator.back() },
                                    tripCities = activeTripCities(repository.trips),
                                )

                            }

                            Screen.Emergency -> EmergencyScreen(onBack = { navigator.back() })

                            is Screen.Nera -> NeraChatScreen(
                                service = repository.neraService,
                                chatService = repository.neraChatService,
                                purchases = repository.purchaseService,
                                uid = repository.authService.currentUid ?: "",
                                tripId = screen.tripId,
                                seed = screen.tripId?.let { repository.seedItineraryFor(it) },
                                templateDraft = if (screen.tripId == null && screen.templateId != null && screen.templateStartDate != null) {
                                    (repository.tripTemplates.firstOrNull { it.id == screen.templateId } ?: repository.importedTemplates[screen.templateId])
                                        ?.toNeraItinerary(LocalDate.parse(screen.templateStartDate))
                                } else null,
                                travellerName = repository.profile.name,
                                destination = screen.tripId?.let { tid ->
                                    repository.tripById(tid)?.let { trip ->
                                        greetingDestinationForTrip(trip, repository.activitiesForTrip(tid).map { a -> a.location })
                                    }
                                }.orEmpty(),
                                homeCity = repository.profile.city,
                                onBack = { navigator.back() },
                                onApprove = { draft, pending ->
                                    val existingId = screen.tripId
                                    val id = if (existingId != null) {
                                        repository.mergeItineraryIntoTrip(existingId, draft)   // additive — never overwrites
                                        existingId
                                    } else {
                                        repository.createTripFromItinerary(draft)
                                    }
                                    scope.launch { repository.neraService.tripCreated(id) }   // uses up one free trip (idempotent per trip)
                                    screen.templateId?.takeIf { it.startsWith("shared_") }?.let { sid -> scope.launch { repository.recordSharedCopy(sid) } }
                                    if (pending.isNotEmpty()) scope.launch { repository.neraChatService.appendMessages(id, pending) }
                                    if (existingId == null) scope.launch {
                                        val trip = repository.tripById(id)
                                        if (trip != null) {
                                            val url = repository.unsplashApi.fetchImage(imageQueryForTrip(trip))
                                            if (url != null) repository.updateTripImage(id, url)
                                        }
                                    }
                                    navigator.replace(Screen.TripDetail(id))
                                    pillMessage = if (existingId == null) s.neraTripCreated else s.changesSaved
                                    id
                                },
                            )

                            Screen.Translate -> TranslateScreen(translator = repository.translator, onBack = { navigator.back() })

                            Screen.Compass -> CompassScreen(
                                compass = repository.compass,
                                onBack = { navigator.back() },
                            )

                            Screen.Weather -> {
                                var cities by remember { mutableStateOf(repository.weatherStore.all()) }
                                WeatherScreen(
                                    cities = cities,
                                    onAddCity = { repository.weatherStore.add(it); cities = repository.weatherStore.all() },
                                    onRemoveCity = { repository.weatherStore.remove(it); cities = repository.weatherStore.all() },
                                    onReorderCities = { reordered ->
                                        repository.weatherStore.saveOrder(reordered)
                                        cities = repository.weatherStore.all()
                                    },
                                    onBack = { navigator.back() },
                                    tripCities = activeTripCities(repository.trips),
                                )
                            }

                            Screen.BackupStatus -> BackupStatusScreen(
                                profile = repository.profile,
                                tripCount = repository.trips.size,
                                expenseCount = repository.expenses.size,
                                documentCount = repository.documents.size,
                                lastSyncedLabel = syncLabel(maxOf(lastSyncedAt ?: 0L, repository.lastSyncedAt ?: 0L).takeIf { it > 0L }, s),
                                syncing = syncing,
                                onSyncNow = {
                                    val uid = repository.authService.currentUid
                                    if (uid != null && !syncing) {
                                        scope.launch {
                                            syncing = true
                                            try {
                                                repository.loadTrips(uid)
                                                repository.loadDocuments(uid)
                                                repository.loadExpenses(uid)
                                                lastSyncedAt = nowMillisApp()
                                                pillMessage = s.syncComplete
                                            } catch (e: Exception) {
                                                pillMessage = s.syncFailed
                                            } finally {
                                                syncing = false
                                            }
                                        }
                                    }
                                },
                                onBack = { navigator.back() },
                            )
                            Screen.Help -> HelpScreen(
                                onBack = { navigator.back() },
                                onSendFeedback = { navigator.push(Screen.Feedback) },
                            )

                            Screen.Feedback -> FeedbackScreen(
                                onBack = { navigator.back() },
                            )

                            Screen.ExportTrips -> ExportTripsScreen(
                                trips = repository.activeTrips(),
                                activitiesForTrip = { repository.activitiesForTrip(it) },
                                expensesForTrip = { repository.expensesForTrip(it) },
                                onBack = { navigator.back() },
                            )

                            Screen.About -> AboutScreen(onBack = { navigator.back() })

                            Screen.Appearance -> AppearanceScreen(
                                selected = themeMode,
                                onSelect = onThemeChange,
                                onBack = { navigator.back() },
                            )

                            Screen.EditProfile -> EditProfileScreen(
                                profile        = repository.profile,
                                authService    = repository.authService,
                                profileService = repository.profileService,
                                onBack         = { navigator.back() },
                                onUploadPhoto  = { bytes ->
                                    val uid = repository.authService.currentUid
                                        ?: return@EditProfileScreen ""
                                    repository.uploadProfilePhoto(uid, bytes)
                                },
                                onSave = { updated ->
                                    repository.updateProfile(updated)
                                    navigator.back()
                                    pillMessageTop = s.changesSaved
                                },
                                onChangePassword = { navigator.push(Screen.ChangePassword) },
                            )

                            Screen.ChangePassword -> ChangePasswordScreen(
                                onBack = { navigator.back() },
                                onChanged = { navigator.back() },
                                reauthenticate = { repository.authService.reauthenticate(it) },
                                updatePassword = { repository.authService.updatePassword(it) },
                                hasPasswordAccount = repository.authService.hasPasswordProvider,
                            )
                        }
                    }
                }
            }
        }

        // Floating pill nav bar (only on top-level screens).
        // Hidden while the keyboard is up: it used to ride up on the keyboard and cover
        // the list being searched.
        val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        if (showBottomBar && !keyboardOpen) {
            val profilePhoto = repository.profile.photoUrl.takeIf { it.isNotBlank() }
            val items = listOf(
                NavItem(Icons.Filled.CurrencyExchange, s.currencyUnits, Screen.Currency),
                NavItem(Icons.Filled.CalendarMonth, s.calendar, Screen.Calendar),
                NavItem(Icons.Filled.Flight, s.myTrips, Screen.Home),
                NavItem(Icons.AutoMirrored.Filled.ReceiptLong, s.split, Screen.Split),
                NavItem(Icons.Filled.Settings, s.settings, Screen.Settings, photoModel = profilePhoto),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 16.dp)
                    .graphicsLayer {
                        scaleX = animatedScale
                        scaleY = animatedScale
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                SlidingPillBar(
                    current = current,
                    items = items,
                    onSearch = {
                        searchRequest++
                        navigator.resetTo(Screen.Home)
                    },
                ) { navigator.resetTo(it) }
            }
        }

        // Undo snackbar overlay
        UndoSnackbar(
            request = undoRequest,
            actionLabel = s.undo,
            onAction = { undoRequest?.onUndo?.invoke(); undoRequest = null },
            onDismiss = { undoRequest = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 16.dp)
                // The trip page has its own floating "Before You Go / + Add" buttons; sit
                // above them there, or the Undo button ends up half under "+ Add".
                .padding(bottom = if (current is Screen.TripDetail) 132.dp else 96.dp),
        )

        // Message pill overlay
        MessagePill(
            message = pillMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(bottom = 96.dp),
        )

        MessagePill(
            message = pillMessageTop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(bottom = 156.dp),
        )
    }
}

@Composable
private fun SlidingPillBar(
    current: Screen,
    items: List<NavItem>,
    onSearch: () -> Unit,
    onSelect: (Screen) -> Unit,
) {
    val count = items.size
    val selectedIndex = items.indexOfFirst { it.screen == current }.coerceAtLeast(0)

    val isDarkMode = MaterialTheme.itinera.isDark
    val barBackgroundColor = MaterialTheme.itinera.navBarSurface
    val barBorderColor = MaterialTheme.itinera.navBarBorder
    // In light mode the raised selector is made from the exact same translucent
    // material as the bar. Dark mode keeps its slightly raised surface token.
    val activeCircleColor = if (isDarkMode) {
        MaterialTheme.itinera.navPillSurface
    } else {
        barBackgroundColor
    }
    val selectedIconColor = MaterialTheme.itinera.navIconSelected
    val unselectedIconColor = MaterialTheme.itinera.navIconUnselected
    val barDecorationColor = if (isDarkMode) selectedIconColor else MaterialTheme.colorScheme.onSurface
    val lightControlOverlay = if (isDarkMode) Color.Transparent else barDecorationColor.copy(alpha = 0.03f)

    val bias by animateFloatAsState(
        targetValue = if (count <= 1) 0f else -1f + 2f * selectedIndex / (count - 1),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 350f),
        label = "pillSlide",
    )
    val step = if (count <= 1) 2f else 2f / (count - 1)

    val barPulse = remember { Animatable(1f) }
    LaunchedEffect(current) {
        barPulse.snapTo(1f)
        barPulse.animateTo(1.02f, animationSpec = tween(durationMillis = 80))
        barPulse.animateTo(1f, animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f))
    }

    val density = LocalDensity.current
    val sidePadding = 32.dp
    val sidePaddingPx = with(density) { sidePadding.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(96.dp)
                .graphicsLayer {
                    scaleX = barPulse.value
                    scaleY = barPulse.value
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
            ) {
                val width = size.width
                val height = size.height
                val cornerRadius = 28.dp.toPx()
                val barHeightPx = 56.dp.toPx()
                val barTopY = height - barHeightPx

                val animatedIndexFloat = (bias + 1f) / 2f * (count - 1)
                val centerX = sidePaddingPx + (width - 2 * sidePaddingPx) * (animatedIndexFloat + 0.5f) / count

                val dipWidth = 52.dp.toPx()
                val dipDepth = 40.dp.toPx()
                val bubbleRadius = 24.dp.toPx()
                val bubbleCenterY = barTopY + 8.dp.toPx()

                val path = Path().apply {
                    val dipStart = centerX - dipWidth
                    val dipEnd = centerX + dipWidth

                    moveTo(0f, height - cornerRadius)
                    quadraticTo(0f, height, cornerRadius, height)
                    lineTo(width - cornerRadius, height)
                    quadraticTo(width, height, width, height - cornerRadius)

                    lineTo(width, barTopY + cornerRadius)
                    if (dipEnd < width - cornerRadius) {
                        quadraticTo(width, barTopY, width - cornerRadius, barTopY)
                        lineTo(dipEnd, barTopY)
                    } else {
                        lineTo(width, barTopY)
                        lineTo(dipEnd, barTopY)
                    }

                    cubicTo(
                        x1 = dipEnd - (dipWidth * 0.42f), y1 = barTopY,
                        x2 = centerX + (dipWidth * 0.52f), y2 = barTopY + dipDepth,
                        x3 = centerX, y3 = barTopY + dipDepth,
                    )
                    cubicTo(
                        x1 = centerX - (dipWidth * 0.52f), y1 = barTopY + dipDepth,
                        x2 = dipStart + (dipWidth * 0.42f), y2 = barTopY,
                        x3 = dipStart, y3 = barTopY,
                    )

                    if (dipStart > cornerRadius) {
                        lineTo(cornerRadius, barTopY)
                        quadraticTo(0f, barTopY, 0f, barTopY + cornerRadius)
                    } else {
                        lineTo(0f, barTopY)
                        lineTo(0f, barTopY + cornerRadius)
                    }
                    close()
                }

                val shadowPath = Path().apply {
                    addPath(path)
                    addOval(
                        Rect(
                            centerX - bubbleRadius - 6.dp.toPx(),
                            bubbleCenterY - bubbleRadius - 6.dp.toPx(),
                            centerX + bubbleRadius + 6.dp.toPx(),
                            bubbleCenterY + bubbleRadius + 6.dp.toPx(),
                        ),
                    )
                }

                drawPillShadow(
                    path = shadowPath,
                    radius = 14.dp.toPx(),
                    dy = 4.dp.toPx(),
                    isLightMode = !isDarkMode,
                )

                // Keep the layered ambience neutral in light mode; dark mode retains
                // the brand tint for contrast against its deeper surface.
                drawPath(
                    path = path,
                    color = barDecorationColor.copy(alpha = 0.04f),
                    style = Stroke(width = 12.dp.toPx()),
                )
                drawPath(
                    path = path,
                    color = barDecorationColor.copy(alpha = 0.07f),
                    style = Stroke(width = 7.dp.toPx()),
                )
                drawPath(path = path, color = barBackgroundColor)
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            barDecorationColor.copy(alpha = 0.11f),
                            barDecorationColor.copy(alpha = 0.045f),
                            barDecorationColor.copy(alpha = 0.08f),
                        ),
                    ),
                )
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            barDecorationColor.copy(alpha = 0.06f),
                            Color.Transparent,
                            barDecorationColor.copy(alpha = 0.03f),
                        ),
                    ),
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            selectedIconColor.copy(alpha = 0.64f),
                            selectedIconColor.copy(alpha = 0.34f),
                            selectedIconColor.copy(alpha = 0.13f),
                            Color.Transparent,
                        ),
                        center = Offset(centerX, bubbleCenterY),
                        radius = 39.dp.toPx(),
                    ),
                    radius = 39.dp.toPx(),
                    center = Offset(centerX, bubbleCenterY),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            selectedIconColor.copy(alpha = 0.52f),
                            selectedIconColor.copy(alpha = 0.16f),
                            Color.Transparent,
                        ),
                        center = Offset(centerX, bubbleCenterY),
                        radius = 29.dp.toPx(),
                    ),
                    radius = 29.dp.toPx(),
                    center = Offset(centerX, bubbleCenterY),
                )

                drawPath(
                    path = path,
                    color = barBorderColor,
                    style = Stroke(width = 1.2.dp.toPx()),
                )

                drawCircle(
                    color = activeCircleColor,
                    radius = bubbleRadius,
                    center = Offset(centerX, bubbleCenterY),
                )
                if (!isDarkMode) {
                    drawCircle(
                        color = lightControlOverlay,
                        radius = bubbleRadius,
                        center = Offset(centerX, bubbleCenterY),
                    )
                }
                drawCircle(
                    color = selectedIconColor.copy(alpha = 0.82f),
                    radius = bubbleRadius + 1.5.dp.toPx(),
                    center = Offset(centerX, bubbleCenterY),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sidePadding)
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, item ->
                    val itemBias = if (count <= 1) 0f else -1f + 2f * index / (count - 1)
                    val selectedness = (1f - abs(bias - itemBias) / step).coerceIn(0f, 1f)
                    val tint = lerp(unselectedIconColor, selectedIconColor, selectedness)

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(item.screen) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val verticalOffset = with(density) { (-20.dp * selectedness).toPx() }

                        if (item.photoModel != null) {
                            val photoScale = 1f + 0.45f * selectedness
                            AsyncImage(
                                model = item.photoModel,
                                contentDescription = item.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .graphicsLayer {
                                        translationY = verticalOffset
                                        scaleX = photoScale
                                        scaleY = photoScale
                                    }
                                    .size(26.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .graphicsLayer { translationY = verticalOffset }
                                    .size(24.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        NavSearchButton(
            surface = barBackgroundColor,
            overlay = lightControlOverlay,
            border = barBorderColor,
            tint = unselectedIconColor,
            onClick = onSearch,
        )
    }
}

/** Standalone circular search button that sits beside the pill bar. */
@Composable
private fun NavSearchButton(
    surface: Color,
    overlay: Color,
    border: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    val s = LocalStrings.current
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(surface)
            .border(2.dp, border, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (overlay != Color.Transparent) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(color = overlay)
            }
        }
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = s.search,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** What the Undo snackbar shows and what tapping Undo does. A fresh instance per delete, so a new one restarts the timer. */
private class UndoRequest(val message: String, val onUndo: () -> Unit)

/** A bottom snackbar with an action button, for reversible actions such as deleting a trip or an expense. */
@Composable
private fun UndoSnackbar(
    request: UndoRequest?,
    actionLabel: String,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var last by remember { mutableStateOf<UndoRequest?>(null) }
    if (request != null) last = request

    // Swipe down to dismiss: the bar follows the finger (downwards only) and fades;
    // past the threshold it's dismissed, otherwise it springs back.
    val density = LocalDensity.current
    val dismissPx = with(density) { 40.dp.toPx() }
    val fadePx = with(density) { 90.dp.toPx() }
    val dragY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(request) { if (request != null) dragY.snapTo(0f) }

    val dark = MaterialTheme.itinera.isDark
    val primary = MaterialTheme.colorScheme.primary
    AnimatedVisibility(
        visible = request != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        // A translucent card in the theme's own surface colour (so light and dark both fit), with a hairline border.
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .graphicsLayer {
                    translationY = dragY.value
                    alpha = 1f - (dragY.value / fadePx).coerceIn(0f, 0.7f)
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            scope.launch { dragY.snapTo((dragY.value + dy).coerceAtLeast(0f)) }
                        },
                        onDragEnd = {
                            if (dragY.value > dismissPx) onDismiss()
                            else scope.launch { dragY.animateTo(0f, spring()) }
                        },
                        onDragCancel = { scope.launch { dragY.animateTo(0f, spring()) } },
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = (if (dark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface).copy(alpha = 0.92f),
            // No shadowElevation: a shadow is drawn under a translucent surface and shows through as a lighter inner block.
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    last?.message.orEmpty(),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                )
                // "Undo" as a tinted pill.
                Surface(
                    onClick = onAction,
                    shape = RoundedCornerShape(50),
                    color = primary.copy(alpha = if (dark) 0.22f else 0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, primary.copy(alpha = 0.45f)),
                ) {
                    Text(
                        actionLabel,
                        color = primary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MessagePill(message: String?, modifier: Modifier = Modifier) {
    var lastMessage by remember { mutableStateOf("") }
    if (message != null) lastMessage = message

    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.DarkGray.copy(alpha = 0.6f),
            shadowElevation = 6.dp,
        ) {
            Text(
                lastMessage,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun nowMillisApp(): Long =
    kotlin.time.Clock.System.now().toEpochMilliseconds()

private fun syncLabel(lastSyncedAt: Long?, s: com.itinera.app.i18n.Strings): String {
    if (lastSyncedAt == null) return s.never
    val diff = nowMillisApp() - lastSyncedAt
    val mins = diff / 60_000
    val hours = diff / 3_360_000
    val days = diff / 86_400_000
    return when {
        diff < 60_000 -> s.justNow
        mins < 60 -> "$mins ${if (mins == 1L) s.minuteAgo else s.minutesAgo}"
        hours < 24 -> "$hours ${if (hours == 1L) s.hourAgo else s.hoursAgo}"
        else -> "$days ${if (days == 1L) s.dayAgo else s.daysAgo}"
    }
}

private fun activeTripCities(trips: List<Trip>): List<String> {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    return trips
        .filter { tripPhase(it, today) != TripPhase.PAST }
        .flatMap { it.legs }
        .map { it.toCity }
        .filter { it.isNotBlank() }
        .distinct()
        .take(6)
}

private fun currentTripCountry(trips: List<Trip>): String? {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val trip = trips.firstOrNull { tripPhase(it, today) == TripPhase.IN_PROGRESS } ?: return null
    // The most recent leg on or before today — where you've actually arrived.
    return trip.legs
        .filter { it.date <= today && it.country.isNotBlank() }
        .maxByOrNull { it.date }
        ?.country
}
