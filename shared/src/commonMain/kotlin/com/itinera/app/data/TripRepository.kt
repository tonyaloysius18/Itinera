package com.itinera.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.itinera.app.NotificationScheduler
import com.itinera.app.ReminderOffset
import com.itinera.app.legReminderFireTime
import com.itinera.app.model.Activity
import com.itinera.app.model.ChecklistItem
import com.itinera.app.model.DocItem
import com.itinera.app.model.Expense
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.TimeZone
import com.itinera.app.model.isForeign
import com.itinera.app.model.ExpenseShare
import com.itinera.app.model.Leg
import com.itinera.app.model.DayMove
import com.itinera.app.model.Traveller
import com.itinera.app.model.TransportType
import com.itinera.app.model.Trip
import com.itinera.app.model.TripAccent
import com.itinera.app.model.TripTemplate
import com.itinera.app.model.toTemplate
import com.itinera.app.model.UserProfile
import com.itinera.app.model.isOwnedBy
import com.itinera.app.model.documentAccess
import com.itinera.app.model.assignedTravellerIds
import com.itinera.app.model.label
import com.itinera.app.model.toNeraItinerary
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate


/**
 * Repository holding app data as observable Compose state.
 *
 * Trips, documents, and expenses persist to Firestore under the shared top-level
 * trips/{tripId} structure (with documents/ and expenses/ sub-collections). A trip is
 * visible to any user whose uid is in its memberIds; docs/expenses carry a denormalized
 * memberIds copy so a single collection-group query streams them per member.
 */
class TripRepository {

    val trips = mutableStateListOf<Trip>()

    /** Trips in "Recently deleted": still in the cloud with deletedAt set, hidden from every normal list. */
    val deletedTrips = mutableStateListOf<Trip>()
    val documents = mutableStateListOf<DocItem>()

    val docService = DocService()

    val checklist = mutableStateListOf<ChecklistItem>()

    val unsplashApi = UnsplashApi()
    val authService = AuthService()
    val profileService = ProfileService()
    val tripService = TripService()

    val neraService = NeraService()
    val neraChatService = NeraChatService()

    val purchaseService = PurchaseService()

    val activityService = ActivityService()

    val tripTemplateService = TripTemplateService()

    val sharedItineraryService = SharedItineraryService()
    /** Shared itineraries opened by link this session, keyed by their template id ("shared_<id>"), so the template detail screen can show them. */
    val importedTemplates = androidx.compose.runtime.mutableStateMapOf<String, TripTemplate>()

    /** Approved community itineraries shown in the Community feed (also registered in [importedTemplates] so they open like any template). */
    val communityItems = mutableStateListOf<TripTemplate>()
    var communityLoading by mutableStateOf(false)
        private set
    val tripTemplates = mutableStateListOf<TripTemplate>()
    var tripTemplatesSyncedOnce by mutableStateOf(false)
        private set

    val expenseService = ExpenseService()

    val expenses = mutableStateListOf<Expense>()

    val paymentService = PaymentService()

    val currencyApi = CurrencyApi()

    val payments = mutableStateListOf<com.itinera.app.model.Payment>()

    val notificationScheduler = NotificationScheduler()

    val inviteService = InviteService()

    val reportService = ReportService()

    val checklistService = ChecklistService()

    val accountStore = AccountStore()

    val worldClockStore = WorldClockStore

    val weatherStore = WeatherStore

    val translator = Translator()

    val compass = Compass()


    private var tripsListener: Job? = null

    private val syncJobs = mutableListOf<Job>()

    var tripsSyncedOnce by mutableStateOf(false)
        private set
    var documentsSyncedOnce by mutableStateOf(false)
        private set
    var expensesSyncedOnce by mutableStateOf(false)
        private set

    var paymentsSyncedOnce by mutableStateOf(false)
        private set

    var activitiesSyncedOnce by mutableStateOf(false)
        private set

    var checklistSyncedOnce by mutableStateOf(false)
        private set


    @OptIn(kotlin.time.ExperimentalTime::class)
    companion object {
        /** How long a deleted trip stays restorable in "Recently deleted". */
        const val TRASH_DAYS = 30L
        private const val DAY_MS = 86_400_000L
    }

    private fun nowMillis(): Long =
        kotlin.time.Clock.System.now().toEpochMilliseconds()

    /** Current memberIds for a trip (used to stamp docs/expenses for sharing). */
    private fun memberIdsForTrip(tripId: String): List<String> =
        trips.firstOrNull { it.id == tripId }?.memberIds ?: emptyList()

    // Schedule (or refresh) a reminder for one leg, based on the user's offset.
    private fun scheduleLegReminder(trip: Trip, leg: Leg) {
        val offset = profile.reminderOffsetMinutes
        notificationScheduler.cancel(leg.id)
        if (offset == ReminderOffset.OFF) return
        if (leg.completed) return
        val fireAt = legReminderFireTime(leg, offset, nowMillis()) ?: return
        val title = "${leg.fromCity} → ${leg.toCity}"
        val body = "Departing ${leg.timeLabel.ifBlank { "soon" }} · ${trip.title}"
        notificationScheduler.schedule(leg.id, title, body, fireAt, trip.id)    }

    private val uploadClient = HttpClient()

    // Background scope for fire-and-forget cloud writes.
    private val ioScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    // ===== cloud helpers =====
    private fun persist(trip: Trip) {
        if (authService.currentUid == null) { println("ITINERA: PERSIST skipped — no uid"); return }
        ioScope.launch {
            try {
                tripService.saveTrip(trip)
                println("ITINERA: PERSIST ok — ${trip.title}")
            } catch (e: Exception) {
                println("ITINERA: PERSIST FAILED — ${e.message}")
            }
        }
    }

    private fun removeRemote(tripId: String) {
        ioScope.launch { runCatching { tripService.deleteTrip(tripId) } }
    }

    /** Replace the in-memory trips with the user's cloud data (trips they're a member of). */
    suspend fun loadTrips(uid: String) {
        try {
            val remote = tripService.loadTrips(uid)
            println("ITINERA: LOAD ok — ${remote.size} trips")
            trips.clear()
            trips.addAll(remote.filter { it.deletedAt == 0L })
            deletedTrips.clear()
            deletedTrips.addAll(remote.filter { it.deletedAt != 0L })
        } catch (e: Exception) {
            println("ITINERA: LOAD FAILED — ${e.message}")
        }
    }

    fun addTrip(title: String): String {
        val uid = authService.currentUid ?: ""
        val id = "trip_${kotlin.random.Random.nextLong()}"
        val trip = Trip(
            id = id,
            title = title.trim(),
            countriesCount = 0,
            dateRange = "",
            accent = TripAccent.values().random(),
            legs = emptyList(),
            ownerId = uid,
            members = mapOf(uid to "owner"),
            memberIds = listOf(uid),
            memberInfo = mapOf(uid to com.itinera.app.model.MemberInfo(
                name = listOf(profile.name, profile.surname).filter { it.isNotBlank() }.joinToString(" "),
                email = profile.email,
            )),
        )
        trips.add(trip)
        persist(trip)
        return id
    }

    /**
     * Turns a Nera draft the traveller approved into a real trip: creates it, records the
     * date range and any co-travellers, then adds each planned stop as an activity.
     * Returns the new trip id. Activities keep the coordinates Nera got from place search.
     */
    fun createTripFromItinerary(draft: NeraItinerary): String {
        val id = addTrip(draft.title)
        val days = draft.days.mapNotNull { day ->
            runCatching { LocalDate.parse(day.date) }.getOrNull()?.let { it to day }
        }.sortedBy { it.first }

        val myName = profile.name.trim().lowercase()
        val others = draft.travellers
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase() != myName }
            .mapIndexed { n, name ->
                Traveller(id = "trav_${kotlin.random.Random.nextLong()}", firstName = name, colorIndex = n + 1)
            }
        val i = trips.indexOfFirst { it.id == id }
        if (i >= 0) {
            trips[i] = trips[i].copy(
                dateRange = if (days.isNotEmpty()) "${days.first().first.label()} – ${days.last().first.label()}" else "",
                startDate = days.firstOrNull()?.first,
                endDate = days.lastOrNull()?.first,
                destinationCountries = draft.countries.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                travellers = trips[i].travellers + others,
            )
            persist(trips[i])
        }

        for ((date, day) in days) {
            for (a in day.activities) {
                addActivity(id, date, a.title, a.time, a.endTime, a.location, a.note, a.lat, a.lng)
            }
        }
        for (l in draft.legs) {
            val legDate = runCatching { LocalDate.parse(l.date) }.getOrNull() ?: continue
            addLeg(
                id,
                Leg(
                    id = "leg_${kotlin.random.Random.nextLong()}",
                    fromCity = l.fromCity,
                    toCity = l.toCity,
                    transport = transportTypeOf(l.transport),
                    date = legDate,
                    timeLabel = l.time,
                    endTimeLabel = l.endTime,
                ),
            )
        }
        return id
    }

    /** Loads the curated Discover templates from Firestore. Cheap read, safe to call each time the screen opens. */
    suspend fun loadTripTemplates() {
        try {
            val remote = tripTemplateService.loadTemplates()
            tripTemplates.clear()
            tripTemplates.addAll(remote)
        } catch (e: Exception) {
            println("ITINERA: TEMPLATES LOAD FAILED — ${e.message}")
        }
        tripTemplatesSyncedOnce = true
    }

    // ── Share an itinerary by link ──

    /** The link this trip is already shared under, if any. */
    suspend fun sharedLinkFor(tripId: String): com.itinera.app.model.SharedLinkRecord? {
        val uid = authService.currentUid ?: return null
        return runCatching { sharedItineraryService.linkFor(uid, tripId) }.getOrNull()
    }

    /** Publishes a sanitized copy of a trip; returns its share id, or null on failure. */
    suspend fun publishItinerary(tripId: String, build: (id: String) -> com.itinera.app.model.SharedItinerary): String? {
        val uid = authService.currentUid ?: return null
        return runCatching {
            val id = sharedItineraryService.newId()
            val item = build(id)
            sharedItineraryService.publish(uid, tripId, item, nowMillis())
            // Community listings are checked automatically; do it now rather than waiting for the periodic sweep.
            if (item.listRequested) kotlinx.coroutines.withTimeoutOrNull(8_000) { neraService.requestCommunityReview(id) }
            id
        }.getOrNull()
    }

    suspend fun unpublishItinerary(id: String): Boolean {
        val uid = authService.currentUid ?: return false
        return runCatching { sharedItineraryService.unpublish(uid, id) }.isSuccess
    }

    /** Loads the Community feed, most-copied or newest first, hiding authors the user has blocked. */
    suspend fun loadCommunity(popular: Boolean) {
        communityLoading = true
        val items = runCatching { sharedItineraryService.feed(popular) }.getOrDefault(emptyList())
            .filter { !isBlocked(it.authorUid) }
        communityItems.clear()
        items.forEach { shared ->
            val template = shared.toTemplate()
            importedTemplates[template.id] = template
            communityItems.add(template)
        }
        communityLoading = false
    }

    /** Counts this person's copy of a shared itinerary (once per person). Best effort. */
    suspend fun recordSharedCopy(templateId: String) {
        val uid = authService.currentUid ?: return
        runCatching { sharedItineraryService.recordCopy(uid, templateId.removePrefix("shared_"), nowMillis()) }
    }

    /** Current review status and copy count of one of the user's own shared itineraries. */
    suspend fun sharedItineraryStatus(id: String): com.itinera.app.model.SharedItinerary? =
        runCatching { sharedItineraryService.load(id) }.getOrNull()

    /** Blocks a community author and removes their itineraries from the feed on screen. */
    fun blockAuthor(authorUid: String) {
        if (authorUid.isBlank()) return
        blockUser(authorUid)
        communityItems.removeAll { it.authorUid == authorUid }
    }

    /** Opens a pasted link/code: loads the shared itinerary and makes it viewable as a template. Null if not found. */
    suspend fun openSharedItinerary(input: String): TripTemplate? {
        val id = com.itinera.app.model.parseShareId(input) ?: return null
        val shared = runCatching { sharedItineraryService.load(id) }.getOrNull() ?: return null
        val template = shared.toTemplate()
        importedTemplates[template.id] = template
        return template
    }

    /** Report a shared itinerary (it is user-generated content). Reuses the abuse-report collection. */
    suspend fun reportSharedItinerary(templateId: String, reason: String): Boolean {
        val reporter = authService.currentUid ?: return false
        return runCatching {
            reportService.submitReport(
                com.itinera.app.model.Report(
                    id = "rep_${kotlin.random.Random.nextLong()}",
                    reporterUid = reporter,
                    reportedUid = "",
                    tripId = templateId,
                    reason = reason,
                    details = "shared itinerary",
                    createdAt = nowMillis(),
                )
            )
        }.isSuccess
    }

    /**
     * Adds a copy of a Discover [template] to the user's own trips, starting on [startDate]: converts
     * it to the same draft shape Nera produces and hands it to [createTripFromItinerary]. Returns the
     * new trip id.
     */
    fun addTripFromTemplate(template: TripTemplate, startDate: LocalDate): String =
        createTripFromItinerary(template.toNeraItinerary(startDate))

    /**
     * Rebuilds a NeraItinerary from a trip's CURRENT real state (its activities and legs —
     * however they got there, by hand or from a past Nera draft), so opening Nera for an
     * existing trip lets it see what's already planned instead of starting blind. Passed to
     * NeraChatScreen as the starting "currentItinerary" context. Null if the trip has nothing yet.
     */
    fun seedItineraryFor(tripId: String): NeraItinerary? {
        val trip = trips.firstOrNull { it.id == tripId } ?: return null
        val acts = activitiesForTrip(tripId)
        if (acts.isEmpty() && trip.legs.isEmpty()) return null
        // Every date with an activity or a leg gets a day entry, even if it turns out empty of
        // activities — otherwise a leg with no matching day would have nowhere to render.
        val dates = (acts.map { it.date } + trip.legs.map { it.date }).distinct().sorted()
        val startDate = dates.firstOrNull() ?: return null
        val myName = profile.name.trim().lowercase()
        return NeraItinerary(
            title = trip.title,
            countries = trip.destinationCountries.ifEmpty {
                trip.legs.map { it.country.trim() }.filter { it.isNotBlank() }.distinct()
            },
            startDate = startDate.toString(),
            travellers = trip.travellers.map { it.firstName.trim() }
                .filter { it.isNotBlank() && it.lowercase() != myName },
            legs = trip.legs.map {
                NeraLeg(
                    fromCity = it.fromCity,
                    toCity = it.toCity,
                    transport = it.transport.name.lowercase(),
                    date = it.date.toString(),
                    time = it.timeLabel,
                    endTime = it.endTimeLabel,
                )
            },
            days = dates.map { date ->
                NeraDay(
                    date = date.toString(),
                    activities = acts.filter { it.date == date }.sortedBy { it.time }.map {
                        NeraActivity(
                            title = it.title,
                            time = it.time,
                            endTime = it.endTime,
                            location = it.location,
                            note = it.note,
                            lat = it.lat,
                            lng = it.lng,
                        )
                    },
                )
            },
        )
    }

    /**
     * Applies a revised Nera draft to an EXISTING trip: adds any activity or leg the draft has
     * that the trip doesn't already have, and any new co-traveller name. Additive only — never
     * removes or overwrites anything, so it's safe to run again on the same draft (idempotent)
     * and never destroys something the traveller added by hand outside Nera.
     */
    fun mergeItineraryIntoTrip(tripId: String, draft: NeraItinerary) {
        val trip = trips.firstOrNull { it.id == tripId } ?: return
        val existingActs = activitiesForTrip(tripId)
        for (day in draft.days) {
            val date = runCatching { LocalDate.parse(day.date) }.getOrNull() ?: continue
            for (a in day.activities) {
                val already = existingActs.any {
                    it.date == date && it.title.trim().equals(a.title.trim(), ignoreCase = true) &&
                        (it.time == a.time || a.time.isBlank())
                }
                if (!already) addActivity(tripId, date, a.title, a.time, a.endTime, a.location, a.note, a.lat, a.lng)
            }
        }
        for (l in draft.legs) {
            val legDate = runCatching { LocalDate.parse(l.date) }.getOrNull() ?: continue
            val already = trip.legs.any {
                it.date == legDate && it.fromCity.trim().equals(l.fromCity.trim(), ignoreCase = true) &&
                    it.toCity.trim().equals(l.toCity.trim(), ignoreCase = true)
            }
            if (!already) {
                addLeg(
                    tripId,
                    Leg(
                        id = "leg_${kotlin.random.Random.nextLong()}",
                        fromCity = l.fromCity,
                        toCity = l.toCity,
                        transport = transportTypeOf(l.transport),
                        date = legDate,
                        timeLabel = l.time,
                        endTimeLabel = l.endTime,
                    ),
                )
            }
        }
        val myName = profile.name.trim().lowercase()
        val existingNames = trip.travellers.map { it.firstName.trim().lowercase() }.toSet()
        val newTravellers = draft.travellers
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase() != myName && it.lowercase() !in existingNames }
            .distinctBy { it.lowercase() }
            .mapIndexed { n, name -> Traveller(id = "trav_${kotlin.random.Random.nextLong()}", firstName = name, colorIndex = trip.travellers.size + n + 1) }
        if (newTravellers.isNotEmpty()) {
            val i = trips.indexOfFirst { it.id == tripId }
            if (i >= 0) {
                trips[i] = trips[i].copy(travellers = trips[i].travellers + newTravellers)
                persist(trips[i])
            }
        }
    }

    private fun transportTypeOf(value: String): TransportType = when (value.lowercase()) {
        "train" -> TransportType.TRAIN
        "bus" -> TransportType.BUS
        "ferry" -> TransportType.FERRY
        "car" -> TransportType.CAR
        else -> TransportType.FLIGHT   // Nera's default, and the safe fallback for an unrecognised value
    }

    fun updateTripImage(id: String, url: String) {
        val i = trips.indexOfFirst { it.id == id }
        if (i >= 0) {
            trips[i] = trips[i].copy(imageUrl = url)
            persist(trips[i])
        }
    }

    /**
     * Retries the cover photo for trips of mine that have none (e.g. the search found nothing when the trip was
     * created). At most [limit] per call so a launch never burns through Unsplash's hourly quota.
     */
    suspend fun backfillMissingTripImages(limit: Int = 3) {
        val uid = authService.currentUid ?: return
        val missing = trips.filter { it.imageUrl.isNullOrBlank() && it.ownerId == uid && it.title.isNotBlank() }.take(limit)
        for (trip in missing) {
            val url = unsplashApi.fetchImage(imageQueryForTrip(trip)) ?: continue
            updateTripImage(trip.id, url)
        }
    }

    fun updateTrip(id: String, title: String) {
        val i = trips.indexOfFirst { it.id == id }
        if (i >= 0) {
            trips[i] = trips[i].copy(title = title.trim())
            persist(trips[i])
        }
    }

    /**
     * Moves a trip to "Recently deleted" instead of erasing it: the trip document stays in the cloud with deletedAt set
     * (so everything under it stays too) and can be restored for [TRASH_DAYS] days. Only the owner can delete a trip.
     */
    fun deleteTrip(id: String) {
        val trip = trips.firstOrNull { it.id == id } ?: return
        val uid = authService.currentUid ?: return
        if (!trip.isOwnedBy(uid)) return
        val trashed = trip.copy(deletedAt = nowMillis())
        trips.removeAll { it.id == id }
        deletedTrips.removeAll { it.id == id }
        deletedTrips.add(trashed)
        persist(trashed)
    }

    /** Takes a trip out of "Recently deleted" and back into the normal lists. */
    fun restoreTrip(id: String) {
        val trashed = deletedTrips.firstOrNull { it.id == id } ?: return
        val restored = trashed.copy(deletedAt = 0L)
        deletedTrips.removeAll { it.id == id }
        if (trips.none { it.id == id }) trips.add(restored)
        persist(restored)
    }

    /** Removes a trip in "Recently deleted" for good: the trip and everything under it. */
    fun deleteTripForever(id: String) {
        deletedTrips.removeAll { it.id == id }
        ioScope.launch { runCatching { tripService.deleteTripCascade(id) } }
    }

    /** Days left before a trip in "Recently deleted" is removed for good (0 once it is due). */
    fun daysLeftInTrash(trip: Trip): Int {
        val leftMs = trip.deletedAt + TRASH_DAYS * DAY_MS - nowMillis()
        return if (leftMs <= 0) 0 else ((leftMs + DAY_MS - 1) / DAY_MS).toInt()
    }

    /** Erases my trips that have been in "Recently deleted" for more than [TRASH_DAYS] days. Run after the first sync. */
    fun purgeExpiredTrips() {
        val uid = authService.currentUid ?: return
        deletedTrips
            .filter { it.isOwnedBy(uid) && nowMillis() - it.deletedAt > TRASH_DAYS * DAY_MS }
            .forEach { deleteTripForever(it.id) }
    }

    /** Deletes a trip (to "Recently deleted") and returns a function that restores it, or null if it can't be deleted. */
    fun deleteTripUndoable(id: String): (() -> Unit)? {
        val uid = authService.currentUid ?: return null
        val trip = trips.firstOrNull { it.id == id } ?: return null
        if (!trip.isOwnedBy(uid)) return null
        deleteTrip(id)
        return { restoreTrip(id) }
    }

    fun isPinned(tripId: String): Boolean = tripId in profile.pinnedTripIds
    fun isArchived(tripId: String): Boolean = tripId in profile.archivedTripIds

    fun togglePin(id: String) {
        val pinned = profile.pinnedTripIds.toMutableList()
        if (id in pinned) pinned.remove(id) else pinned.add(id)
        val updated = profile.copy(pinnedTripIds = pinned)
        profile = updated
        ioScope.launch {
            runCatching { authService.currentUid?.let { profileService.saveProfile(it, updated) } }
        }
    }

    fun toggleArchive(id: String) {
        val archived = profile.archivedTripIds.toMutableList()
        if (id in archived) archived.remove(id) else archived.add(id)
        val updated = profile.copy(archivedTripIds = archived)
        profile = updated
        ioScope.launch {
            runCatching { authService.currentUid?.let { profileService.saveProfile(it, updated) } }
        }
    }

    fun activeTrips(): List<Trip> =
        trips.filter { !isArchived(it.id) }.map { it.withDatesFromActivities() }.sortedByDescending { isPinned(it.id) }

    fun archivedTrips(): List<Trip> = trips.filter { isArchived(it.id) }.map { it.withDatesFromActivities() }

    /**
     * Trips created from activities alone (Nera) before start/end dates were stored have no legs and no dates,
     * so the home screen showed "No Dates Yet". Derive them from the trip's activities without rewriting the trip.
     */
    private fun Trip.withDatesFromActivities(): Trip {
        if (legs.isNotEmpty() || startDate != null) return this
        val dates = activities.filter { it.tripId == id }.map { it.date }.sorted()
        return if (dates.isEmpty()) this else copy(startDate = dates.first(), endDate = dates.last())
    }

    fun tripById(id: String): Trip? = trips.firstOrNull { it.id == id }

    /**
     * True when [uid] is on the current user's blocklist. An empty [uid] (legacy
     * items created before author-stamping) is never blocked, so existing content
     * always remains visible.
     */
    private fun isBlocked(uid: String): Boolean =
        uid.isNotEmpty() && uid in profile.blockedUserIds

    fun documentsForTrip(tripId: String): List<DocItem> =
        documents.filter { it.tripId == tripId && !isBlocked(it.createdBy) }

    fun checklistForTrip(tripId: String): List<ChecklistItem> =
        checklist.filter { it.tripId == tripId }

    fun toggleLegCompleted(tripId: String, legId: String) {
        val tripIndex = trips.indexOfFirst { it.id == tripId }
        if (tripIndex < 0) return
        val trip = trips[tripIndex]
        val newLegs = trip.legs.map {
            if (it.id == legId) it.copy(completed = !it.completed) else it
        }
        trips[tripIndex] = trip.copy(legs = newLegs)
        persist(trips[tripIndex])
    }

    fun toggleChecklistItem(itemId: String) {
        val index = checklist.indexOfFirst { it.id == itemId }
        if (index < 0) return
        val updated = checklist[index].copy(done = !checklist[index].done)
        checklist[index] = updated
        val uid = authService.currentUid ?: return
        ioScope.launch { runCatching { checklistService.saveItem(uid, updated) } }
    }

    fun addChecklistItem(tripId: String, text: String, group: String) {
        val item = ChecklistItem(
            id = "c_${kotlin.random.Random.nextLong()}",
            tripId = tripId,
            text = text.trim(),
            group = group,
        )
        checklist.add(item)
        val uid = authService.currentUid ?: return
        ioScope.launch { runCatching { checklistService.saveItem(uid, item) } }
    }

    fun deleteChecklistItem(itemId: String) {
        checklist.removeAll { it.id == itemId }
        val uid = authService.currentUid ?: return
        ioScope.launch { runCatching { checklistService.deleteItem(uid, itemId) } }
    }

    fun addLeg(tripId: String, leg: Leg) {
        val index = trips.indexOfFirst { it.id == tripId }
        if (index < 0) return
        val trip = trips[index]
        trips[index] = trip.copy(legs = trip.legs + leg)
        persist(trips[index])
        scheduleLegReminder(trips[index], leg)
        geocodeLegAsync(tripId, leg.id)
    }

    fun updateLeg(tripId: String, leg: Leg) {
        val index = trips.indexOfFirst { it.id == tripId }
        if (index < 0) return
        val trip = trips[index]
        trips[index] = trip.copy(legs = trip.legs.map { if (it.id == leg.id) leg else it })
        persist(trips[index])
        scheduleLegReminder(trips[index], leg)
        geocodeLegAsync(tripId, leg.id)
    }

    /**
     * Applies a drag on the trip page: each moved leg/place gets its new day and order key.
     * All leg changes go out in one trip write; places are saved one by one. A leg moved to
     * another day gets its reminder rescheduled.
     */
    fun moveDayEntries(tripId: String, legMoves: Map<String, DayMove>, activityMoves: Map<String, DayMove>) {
        val index = trips.indexOfFirst { it.id == tripId }
        if (index >= 0 && legMoves.isNotEmpty()) {
            val trip = trips[index]
            val moved = trip.copy(legs = trip.legs.map { leg ->
                legMoves[leg.id]?.let { leg.copy(date = it.date, sortKey = it.sortKey) } ?: leg
            })
            trips[index] = moved
            persist(moved)
            moved.legs.filter { it.id in legMoves && trip.legs.firstOrNull { o -> o.id == it.id }?.date != it.date }
                .forEach { scheduleLegReminder(moved, it) }
        }
        activityMoves.forEach { (id, move) ->
            val i = activities.indexOfFirst { it.id == id }
            if (i < 0) return@forEach
            val updated = activities[i].copy(date = move.date, sortKey = move.sortKey)
            activities[i] = updated
            ioScope.launch { runCatching { activityService.saveActivity(updated) } }
        }
    }

    fun deleteLeg(tripId: String, legId: String) {
        val index = trips.indexOfFirst { it.id == tripId }
        if (index < 0) return
        val trip = trips[index]
        trips[index] = trip.copy(legs = trip.legs.filterNot { it.id == legId })
        persist(trips[index])
        notificationScheduler.cancel(legId)
    }

    /** Deletes a leg and returns a function that puts it back where it was, or null if there was no such leg. */
    fun deleteLegUndoable(tripId: String, legId: String): (() -> Unit)? {
        val trip = trips.firstOrNull { it.id == tripId } ?: return null
        val at = trip.legs.indexOfFirst { it.id == legId }
        if (at < 0) return null
        val leg = trip.legs[at]
        deleteLeg(tripId, legId)
        return {
            val index = trips.indexOfFirst { it.id == tripId }
            if (index >= 0 && trips[index].legs.none { it.id == legId }) {
                val current = trips[index]
                val legs = current.legs.toMutableList().apply { add(at.coerceAtMost(size), leg) }
                trips[index] = current.copy(legs = legs)
                persist(trips[index])
                scheduleLegReminder(trips[index], leg)
            }
        }
    }

    fun markLegAddedToCalendar(tripId: String, legId: String) {
        val index = trips.indexOfFirst { it.id == tripId }
        if (index < 0) return
        val trip = trips[index]
        val newLegs = trip.legs.map {
            if (it.id == legId) it.copy(addedToCalendar = true) else it
        }
        trips[index] = trip.copy(legs = newLegs)
        persist(trips[index])
    }

    fun rescheduleAllReminders() {
        trips.forEach { trip -> trip.legs.forEach { leg -> scheduleLegReminder(trip, leg) } }
    }

    // ===== activities (still in-memory) =====
    val activities = mutableStateListOf<Activity>()
    fun activitiesForTrip(tripId: String): List<Activity> =
        activities.filter { it.tripId == tripId && !isBlocked(it.createdBy) }

    fun addActivity(tripId: String, date: LocalDate, title: String, time: String, endTime: String, location: String, note:String, lat: Double = 0.0, lng: Double = 0.0) {
        val act = Activity(
            id = "a_${kotlin.random.Random.nextLong()}",
            tripId = tripId,
            date = date,
            title = title.trim(),
            time = time.trim(),
            endTime = endTime.trim(),
            location = location.trim(),
            note = note.trim(),
            lat = lat,
            lng = lng,
            memberIds = memberIdsForTrip(tripId),
            createdBy = authService.currentUid ?: "",
        )
        activities.add(act)
        ioScope.launch { runCatching { activityService.saveActivity(act) } }
    }

    fun updateActivity(id: String, date: LocalDate, title: String, time: String, endTime: String, location: String, note:String) {
        val i = activities.indexOfFirst { it.id == id }
        if (i < 0) return
        val before = activities[i]
        val updated = before.copy(
            date = date, title = title.trim(), time = time.trim(), endTime = endTime.trim(), location = location.trim(), note = note.trim(),
            memberIds = memberIdsForTrip(before.tripId),
            // A dragged position stays unless the day or time changed.
            sortKey = before.sortKey.takeIf { before.date == date && before.time == time.trim() },
        )
        activities[i] = updated
        ioScope.launch { runCatching { activityService.saveActivity(updated) } }
    }

    fun toggleActivity(id: String) {
        val i = activities.indexOfFirst { it.id == id }
        if (i < 0) return
        val updated = activities[i].copy(completed = !activities[i].completed)
        activities[i] = updated
        ioScope.launch { runCatching { activityService.saveActivity(updated) } }
    }

    fun deleteActivity(id: String) {
        val act = activities.firstOrNull { it.id == id }
        activities.removeAll { it.id == id }
        if (act != null) ioScope.launch { runCatching { activityService.deleteActivity(act.tripId, id) } }
    }

    /** Deletes an activity (a place) and returns a function that puts it back, or null if there was no such activity. */
    fun deleteActivityUndoable(id: String): (() -> Unit)? {
        val at = activities.indexOfFirst { it.id == id }
        if (at < 0) return null
        val act = activities[at]
        deleteActivity(id)
        return {
            if (activities.none { it.id == id }) {
                activities.add(at.coerceAtMost(activities.size), act)
                ioScope.launch { runCatching { activityService.saveActivity(act) } }
            }
        }
    }

    fun tripDates(tripId: String): List<LocalDate> {
        val legDates = tripById(tripId)?.legs?.map { it.date } ?: emptyList()
        val actDates = activities.filter { it.tripId == tripId }.map { it.date }
        return (legDates + actDates).distinct().sorted()
    }

    fun dayNumberFor(tripId: String, date: LocalDate): Int {
        val rank = tripDates(tripId).indexOf(date)
        return if (rank >= 0) rank + 1 else 1
    }

    // ===== profile =====
    var profile by mutableStateOf(UserProfile())
        private set

    fun updateProfile(updated: UserProfile) { profile = updated }

    // ===== moderation: block / unblock / report =====

    /** uids the current user has blocked. Their contributed content is filtered out. */
    val blockedUserIds: Set<String> get() = profile.blockedUserIds.toSet()

    fun isUserBlocked(uid: String): Boolean = isBlocked(uid)

    /** Add [uid] to the blocklist and persist the profile. No-op if already blocked or self. */
    fun blockUser(uid: String) {
        if (uid.isEmpty() || uid == authService.currentUid) return
        if (uid in profile.blockedUserIds) return
        val updated = profile.copy(blockedUserIds = profile.blockedUserIds + uid)
        profile = updated
        ioScope.launch {
            runCatching { authService.currentUid?.let { profileService.saveProfile(it, updated) } }
        }
    }

    /** Remove [uid] from the blocklist and persist the profile. */
    fun unblockUser(uid: String) {
        if (uid !in profile.blockedUserIds) return
        val updated = profile.copy(blockedUserIds = profile.blockedUserIds - uid)
        profile = updated
        ioScope.launch {
            runCatching { authService.currentUid?.let { profileService.saveProfile(it, updated) } }
        }
    }

    /**
     * File an abuse report against [reportedUid]. Returns true on success. Suspends so the
     * UI can show a confirmation/failure state.
     */
    suspend fun reportMember(
        reportedUid: String,
        tripId: String,
        reason: String,
        details: String = "",
    ): Boolean {
        val reporter = authService.currentUid ?: return false
        return runCatching {
            reportService.submitReport(
                com.itinera.app.model.Report(
                    id = "rep_${kotlin.random.Random.nextLong()}",
                    reporterUid = reporter,
                    reportedUid = reportedUid,
                    tripId = tripId,
                    reason = reason,
                    details = details.trim(),
                    createdAt = nowMillis(),
                )
            )
        }.isSuccess
    }

    suspend fun uploadProfilePhoto(uid: String, bytes: ByteArray): String {
        return uploadBytesToStorage(uploadClient, bytes)
    }

    /** Uploads a cropped postcard photo to Cloudinary and saves its URL on the trip slot. */
    suspend fun uploadPostcardPhoto(tripId: String, slot: String, bytes: ByteArray): String {
        val url = uploadBytesToStorage(uploadClient, bytes)   // uploadClient is private — fine here
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx >= 0) {
            trips[idx] = when (slot) {
                "heart"      -> trips[idx].copy(frontHeartUrl = url)
                "rect"       -> trips[idx].copy(frontRectUrl  = url)
                "backTop"    -> trips[idx].copy(backTopUrl    = url)
                "backBottom" -> trips[idx].copy(backBottomUrl = url)
                else         -> trips[idx]
            }
            persist(trips[idx])   // writes to Firestore, same as your other updates
        }
        return url
    }

    fun removePostcardPhoto(tripId: String, slot: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx >= 0) {
            trips[idx] = when (slot) {
                "heart"      -> trips[idx].copy(frontHeartUrl = "")
                "rect"       -> trips[idx].copy(frontRectUrl  = "")
                "backTop"    -> trips[idx].copy(backTopUrl    = "")
                "backBottom" -> trips[idx].copy(backBottomUrl = "")
                else         -> trips[idx]
            }
            persist(trips[idx])
        }
    }

    /**
     * Delete everything this user owns or is a member of, ahead of account deletion:
     * owned trips are cascade-deleted (documents/expenses/activities/payments, then
     * the trip itself); trips the user only belongs to are just left. Also clears
     * their personal checklist, any un-migrated legacy records and the itineraries they
     * shared by link or in the Community. Firestore only —
     * uploaded files on Cloudinary aren't reachable from the client without the
     * account's admin credentials, so those aren't removed here.
     *
     * Throws when an owned trip couldn't be deleted: once the account is gone nobody could
     * reach that trip again, so the caller must not go on to delete the account.
     */
    suspend fun deleteAllUserData(uid: String) {
        val ownedAndMember = tripService.loadTrips(uid)
        var tripFailure: Throwable? = null
        for (trip in ownedAndMember) {
            if (trip.isOwnedBy(uid)) {
                runCatching { tripService.deleteTripCascade(trip.id) }.onFailure { tripFailure = it }
            } else {
                runCatching {
                    inviteService.removeSelfFromSubcollections(trip.id, uid)
                    inviteService.leaveTripRemoveSelf(trip.id, uid)
                }
            }
        }
        tripFailure?.let { throw it }
        runCatching { sharedItineraryService.unpublishAll(uid) }
        runCatching { checklistService.deleteAllForUser(uid) }
        runCatching { expenseService.deleteLegacyForUser(uid) }
        runCatching { docService.deleteLegacyForUser(uid) }
    }

    fun clearLocal() {
        stopSync()
        trips.clear()
        deletedTrips.clear()
        documents.clear()
        checklist.clear()
        activities.clear()
        profile = UserProfile()
        expenses.clear()
        payments.clear()

    }

    // ===== documents (now under trips/{tripId}/documents) =====

    /**
     * Stamps who may receive this document (memberIds) and whose pass it is. A pass can be
     * for several travellers; travellerId/travellerUid keep the first one so older app
     * versions (which only know a single traveller) still treat it as assigned.
     */
    private fun DocItem.withAccess(): DocItem {
        val trip = trips.firstOrNull { it.id == tripId } ?: return copy(memberIds = memberIdsForTrip(tripId))
        val assigned = assignedTravellerIds
        val access = trip.documentAccess(assigned)
        val firstUid = assigned.firstOrNull()
            ?.let { id -> trip.travellers.firstOrNull { it.id == id }?.userId }
            ?.takeIf { it.isNotBlank() && it in trip.memberIds }.orEmpty()
        return copy(
            memberIds = access.memberIds,
            travellerId = assigned.firstOrNull().orEmpty(),
            travellerUid = firstUid,
            travellerIds = assigned,
            travellerUids = access.holderUids,
        )
    }

    /**
     * Owner only, on opening a trip: brings every document's sharing in line with
     * [documentAccess] — passes uploaded before passes went private, members who joined or
     * left, and travellers who got linked to an account since.
     */
    fun restampDocumentAccess(tripId: String) {
        val trip = trips.firstOrNull { it.id == tripId } ?: return
        if (!trip.isOwnedBy(authService.currentUid ?: return)) return
        documents.toList().forEachIndexed { i, d ->
            if (d.tripId != tripId) return@forEachIndexed
            val fixed = d.withAccess()
            if (fixed.memberIds.toSet() != d.memberIds.toSet() || fixed.travellerUid != d.travellerUid ||
                fixed.travellerIds != d.travellerIds || fixed.travellerUids != d.travellerUids
            ) {
                documents[i] = fixed
                ioScope.launch { runCatching { docService.saveDocument(fixed) } }
            }
        }
    }
    fun addDocument(doc: DocItem) {
        val stamped = doc.copy(
            createdBy = doc.createdBy.ifEmpty { authService.currentUid ?: "" },
        ).withAccess()
        documents.add(stamped)
        ioScope.launch { runCatching { docService.saveDocument(stamped) } }
    }

    fun deleteDocument(docId: String) {
        val doc = documents.firstOrNull { it.id == docId }
        documents.removeAll { it.id == docId }
        if (doc != null) ioScope.launch { runCatching { docService.deleteDocument(doc.tripId, docId) } }
    }

    fun updateDocument(docId: String, title: String, category: String, legId: String, segmentIndex: Int = -1, travellerIds: List<String> = emptyList(), activityId: String = "") {
        val i = documents.indexOfFirst { it.id == docId }
        if (i < 0) return
        val updated = documents[i].copy(
            title = title.trim(),
            category = category,
            legId = legId,
            activityId = activityId,
            segmentIndex = segmentIndex,
            travellerId = "",
            travellerIds = travellerIds,
        ).withAccess()
        documents[i] = updated
        ioScope.launch { runCatching { docService.saveDocument(updated) } }
    }

    /** No longer needed for live sync (collection-group flow handles it); kept as a no-op
     *  so the Backup "Sync Now" call site still compiles. */
    suspend fun loadDocuments(uid: String) { /* handled by live collection-group sync */ }

    suspend fun addDocumentWithFile(
        tripId: String,
        title: String,
        category: String,
        file: PickedFile,
        legId: String = "",
        segmentIndex: Int = -1,
        travellerIds: List<String> = emptyList(),
        activityId: String = "",
    ): Boolean {
        return try {
            val url = uploadFileToStorage(uploadClient, file.bytes, file.fileName, file.mimeType)
            val docId = "doc_${kotlin.random.Random.nextLong()}"   // ⬅ CHANGED — hoisted, the thumb name needs it

            // ⬅ ADD — PDFs get a rendered first-page preview, uploaded alongside.
            // Done once here rather than in the grid: rendering per tile would
            // re-download and re-rasterise on every scroll, and wouldn't work offline.
            // A failure anywhere leaves thumbUrl blank and the card shows the icon —
            // it must never fail the document upload itself.
            val thumb: String =
                if (file.mimeType.contains("pdf", ignoreCase = true)) {
                    val png = renderPdfFirstPage(file.bytes, 400)
                    println("ITINERA: PDF THUMB render → ${png?.size ?: "null"} bytes")
                    png?.let {
                        runCatching {
                            uploadFileToStorage(uploadClient, it, "thumb_$docId.png", "image/png")
                        }.onFailure { e ->
                            println("ITINERA: PDF THUMB upload failed — ${e.message}")
                        }.getOrNull()
                    }.orEmpty()
                } else ""

            val doc = DocItem(
                id = docId,                       // ⬅ CHANGED
                tripId = tripId,
                title = title,
                category = category,
                legId = legId,
                activityId = activityId,
                fileName = file.fileName,
                fileUrl = url,
                mimeType = file.mimeType,
                segmentIndex = segmentIndex,
                travellerIds = travellerIds,
                thumbUrl = thumb,                 // ⬅ ADD
                createdBy = authService.currentUid ?: "",
            ).withAccess()
            documents.add(doc)
            docService.saveDocument(doc)
            true
        } catch (e: Exception) {
            println("DOC UPLOAD FAILED: ${e.message}")
            false
        }
    }

    fun backfillPdfThumbnails(tripId: String) {
        val targets = documents.filter {
            it.tripId == tripId &&
                    it.thumbUrl.isBlank() &&
                    it.fileUrl.isNotBlank() &&
                    it.mimeType.contains("pdf", ignoreCase = true)
        }
        if (targets.isEmpty()) return
        println("ITINERA: PDF THUMB backfill — ${targets.size} to do")

        ioScope.launch {
            // Sequential on purpose: a trip with 20 PDFs shouldn't fire 20
            // concurrent downloads and uploads at once.
            for (doc in targets) {
                runCatching {
                    val bytes = downloadBytes(doc.fileUrl) ?: return@runCatching
                    val png = renderPdfFirstPage(bytes, 400) ?: return@runCatching
                    val url = uploadFileToStorage(uploadClient, png, "thumb_${doc.id}.png", "image/png")
                    val updated = doc.copy(thumbUrl = url)
                    val i = documents.indexOfFirst { it.id == doc.id }
                    if (i >= 0) documents[i] = updated
                    docService.saveDocument(updated)
                }.onFailure { e ->
                    println("ITINERA: PDF THUMB backfill failed for ${doc.id} — ${e.message}")
                }
            }
            println("ITINERA: PDF THUMB backfill — done")
        }
    }




    suspend fun loadBytes(url: String): ByteArray? {
        return try {
            uploadClient.get(url).bodyAsBytes()
        } catch (e: Exception) {
            println("ITINERA: LOAD BYTES FAILED — ${e.message}")
            null
        }
    }

    suspend fun downloadBytes(url: String): ByteArray? = try {
        val response = uploadClient.get(url)
        if (response.status.isSuccess()) {
            response.body<ByteArray>()
        } else {
            println("DOC DOWNLOAD HTTP ${response.status}: ${response.bodyAsText().take(200)}")
            null
        }
    } catch (e: Exception) {
        println("DOC DOWNLOAD FAILED: ${e.message}")
        null
    }

    /** Ensures the owner (you) exists and keeps their details in sync with your profile. */
    fun ensureOwnerTraveller(tripId: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val trip = trips[idx]

        if (trip.ownerId != authService.currentUid) return

        val existingOwner = trip.travellers.firstOrNull { it.isOwner }

        val owner = Traveller(
            id = existingOwner?.id ?: "owner_${authService.currentUid ?: "me"}",
            firstName = profile.name.ifBlank { "Me" },
            surname = profile.surname,
            email = profile.email,
            phone = profile.mobile,
            colorIndex = existingOwner?.colorIndex ?: 0,
            isOwner = true,
            userId = authService.currentUid ?: "",
            avatarId = profile.avatarId,
        )

        if (existingOwner == owner) return

        val withoutOwner = trip.travellers.filterNot { it.isOwner }
        val updated = trip.copy(travellers = listOf(owner) + withoutOwner)
        trips[idx] = updated
        persist(updated)
    }

    /**
     * Keep the travellers list in sync with the trip's members: every member gets a
     * matching traveller (linked by userId) for expense-splitting, and auto-linked
     * travellers for members who left are removed. Manual travellers (blank userId,
     * e.g. non-app people) are never touched. Owner-only; runs on trip open.
     */
    fun reconcileMembersToTravellers(tripId: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val trip = trips[idx]
        // Only the actual owner maintains the shared travellers list.
        if (trip.ownerId != authService.currentUid) return

        val memberUids = trip.members.keys

        // 1) Remove auto-linked travellers whose member has left.
        //    (Only ones we linked: userId set, not the owner row, not a current member.)
        var newTravellers = trip.travellers.filterNot { t ->
            t.userId.isNotBlank() && t.userId !in memberUids && !t.isOwner
        }

        // 2) PROMOTE a matching MANUAL traveller (blank userId) into the arriving member,
        //    instead of adding a duplicate. Match by email first, then by full name.
        //    This is what prevents "typed Fawaz" + "joined Fawaz" from both appearing.
        fun norm(x: String) = x.trim().lowercase()
        for (uid in memberUids) {
            if (uid == trip.ownerId) continue
            if (newTravellers.any { it.userId == uid }) continue   // already linked

            val info = trip.memberInfo[uid]
            val memEmail = norm(info?.email ?: "")
            val memName = norm(info?.name ?: "")

            val match = newTravellers.firstOrNull { t ->
                t.userId.isBlank() && !t.isOwner && (
                        (memEmail.isNotBlank() && norm(t.email) == memEmail) ||
                                (memName.isNotBlank() && norm("${t.firstName} ${t.surname}") == memName)
                        )
            }
            if (match != null) {
                newTravellers = newTravellers.map {
                    if (it.id == match.id) it.copy(
                        userId = uid,
                        email = it.email.ifBlank { info?.email ?: "" },
                    ) else it
                }
            }
        }

        // 3) Now the set of covered uids (after promotions).
        val covered = newTravellers
            .mapNotNull { it.userId.takeIf { u -> u.isNotBlank() } }
            .toSet()

        // 4) Add a traveller for any member still not represented (skip the owner —
        //    they already have their owner-traveller from ensureOwnerTraveller).
        var colorCursor = (newTravellers.maxOfOrNull { it.colorIndex } ?: -1) + 1
        for (uid in memberUids) {
            if (uid == trip.ownerId) continue
            if (uid in covered) continue

            val info = trip.memberInfo[uid]
            val fullName = info?.name?.takeIf { it.isNotBlank() }
                ?: info?.email?.takeIf { it.isNotBlank() }
                ?: uid.take(6)
            val parts = fullName.trim().split(" ")
            val first = parts.firstOrNull().orEmpty()
            val rest = parts.drop(1).joinToString(" ")

            newTravellers = newTravellers + com.itinera.app.model.Traveller(
                id = "m_$uid",                       // deterministic → no duplicates on re-run
                firstName = first,
                surname = rest,
                email = info?.email ?: "",
                colorIndex = colorCursor,
                isOwner = false,
                userId = uid,
            )
            colorCursor += 1
        }

        if (newTravellers != trip.travellers) {
            val updated = trip.copy(travellers = newTravellers)
            trips[idx] = updated
            persist(updated)
        }
    }

    fun addTraveller(tripId: String, traveller: Traveller) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val updated = trips[idx].copy(travellers = trips[idx].travellers + traveller)
        trips[idx] = updated
        persist(updated)
    }

    fun updateTraveller(tripId: String, traveller: Traveller) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val updated = trips[idx].copy(
            travellers = trips[idx].travellers.map { if (it.id == traveller.id) traveller else it },
        )
        trips[idx] = updated
        persist(updated)

        // If this is me, sync back to profile so the choice sticks across all trips
        val uid = authService.currentUid
        if (uid != null && traveller.userId == uid) {
            val updatedProfile = profile.copy(
                name = traveller.firstName,
                surname = traveller.surname,
                email = traveller.email,
                mobile = traveller.phone,
                avatarId = traveller.avatarId
            )
            profile = updatedProfile
            ioScope.launch {
                profileService.saveProfile(uid, updatedProfile)
            }
        }
    }

    fun removeTraveller(tripId: String, travellerId: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val trip = trips[idx]
        val target = trip.travellers.firstOrNull { it.id == travellerId } ?: return
        if (target.isOwner) return   // never remove the owner
        val updated = trip.copy(travellers = trip.travellers.filterNot { it.id == travellerId })
        trips[idx] = updated
        persist(updated)
    }

    // ===== expenses (now under trips/{tripId}/expenses) =====
    fun expensesForTrip(tripId: String): List<Expense> =
        expenses.filter { it.tripId == tripId && !isBlocked(it.createdBy) }

    fun addExpense(expense: Expense) {
        val stamped = expense.copy(
            memberIds = memberIdsForTrip(expense.tripId),
            createdBy = expense.createdBy.ifEmpty { authService.currentUid ?: "" },
        )
        expenses.add(stamped)
        ioScope.launch { runCatching { expenseService.saveExpense(stamped) } }
    }

    fun updateExpense(expense: Expense) {
        val stamped = expense.copy(memberIds = memberIdsForTrip(expense.tripId))
        val i = expenses.indexOfFirst { it.id == expense.id }
        if (i >= 0) expenses[i] = stamped
        ioScope.launch { runCatching { expenseService.saveExpense(stamped) } }
    }

    fun deleteExpense(expenseId: String) {
        val exp = expenses.firstOrNull { it.id == expenseId }
        expenses.removeAll { it.id == expenseId }
        if (exp != null) ioScope.launch { runCatching { expenseService.deleteExpense(exp.tripId, expenseId) } }
    }

    /** Deletes an expense and returns a function that brings it back, or null if there was no such expense. */
    fun deleteExpenseUndoable(expenseId: String): (() -> Unit)? {
        val i = expenses.indexOfFirst { it.id == expenseId }
        if (i < 0) return null
        val exp = expenses[i]
        deleteExpense(expenseId)
        return {
            if (expenses.none { it.id == exp.id }) {
                expenses.add(i.coerceAtMost(expenses.size), exp)
                ioScope.launch { runCatching { expenseService.saveExpense(exp) } }
            }
        }
    }

    /** No longer needed for live sync; kept as a no-op so Backup "Sync Now" compiles. */
    suspend fun loadExpenses(uid: String) { /* handled by live collection-group sync */ }

    /**
     * Switches the trip's shared currency and converts every expense, payment and the
     * budget into it, each at the rate from its own day. Rates are all fetched before
     * anything changes, so a failure (e.g. offline) leaves the trip untouched and
     * returns false.
     */
    suspend fun changeTripCurrency(tripId: String, code: String): Boolean {
        val trip = tripById(tripId) ?: return false
        val from = trip.currencyCode
        if (from == code) return true
        val tripExpenses = expenses.filter { it.tripId == tripId }
        val tripPayments = payments.filter { it.tripId == tripId }
        val today = isoDayOf(nowMillis())

        // date -> (rate, date the rate is from)
        val rates = mutableMapOf<String, Pair<Double, String>>()
        try {
            val days = (tripExpenses.map { isoDayOf(it.createdAt) } +
                    tripPayments.map { isoDayOf(it.createdAt) } + today).distinct()
            for (d in days) rates[d] = currencyApi.fetchRateOn(from, code, d)
        } catch (e: Exception) {
            println("ITINERA: currency change $from→$code failed — ${e.message}")
            return false
        }

        val convertedExpenses = tripExpenses.map { e ->
            val (factor, rateDate) = rates.getValue(isoDayOf(e.createdAt))
            if (e.isForeign && e.originalCurrency == code) {
                // Paid in the new currency: use the exact original, no round trip.
                e.copy(
                    amount = e.originalAmount,
                    shares = scaleShares(e.shares, if (e.amount > 0) e.originalAmount / e.amount else 1.0, e.originalAmount),
                    originalAmount = 0.0, originalCurrency = "", fxRate = 1.0, fxDate = "",
                )
            } else {
                val newAmount = round2(e.amount * factor)
                e.copy(
                    amount = newAmount,
                    shares = scaleShares(e.shares, factor, newAmount),
                    originalAmount = if (e.isForeign) e.originalAmount else e.amount,
                    originalCurrency = if (e.isForeign) e.originalCurrency else from,
                    fxRate = if (e.isForeign) e.fxRate * factor else factor,
                    fxDate = if (e.isForeign) e.fxDate else rateDate,
                )
            }
        }
        val convertedPayments = tripPayments.map { p ->
            p.copy(amount = round2(p.amount * rates.getValue(isoDayOf(p.createdAt)).first))
        }

        convertedExpenses.forEach { c -> expenses.indexOfFirst { it.id == c.id }.takeIf { it >= 0 }?.let { expenses[it] = c } }
        convertedPayments.forEach { c -> payments.indexOfFirst { it.id == c.id }.takeIf { it >= 0 }?.let { payments[it] = c } }
        val i = trips.indexOfFirst { it.id == tripId }
        if (i >= 0) {
            trips[i] = trips[i].copy(
                currencyCode = code,
                budget = if (trips[i].budget > 0) round2(trips[i].budget * rates.getValue(today).first) else 0.0,
            )
            persist(trips[i])
        }
        ioScope.launch {
            convertedExpenses.forEach { runCatching { expenseService.saveExpense(it) } }
            convertedPayments.forEach { runCatching { paymentService.savePayment(it) } }
        }
        return true
    }

    /** Scales each share by [factor], then nudges the largest so they still sum to [total]. */
    private fun scaleShares(shares: List<ExpenseShare>, factor: Double, total: Double): List<ExpenseShare> {
        if (shares.isEmpty()) return shares
        val scaled = shares.map { it.copy(amount = round2(it.amount * factor)) }
        val diff = round2(total - scaled.sumOf { it.amount })
        if (diff == 0.0) return scaled
        val biggest = scaled.indices.maxBy { scaled[it].amount }
        return scaled.mapIndexed { idx, sh -> if (idx == biggest) sh.copy(amount = round2(sh.amount + diff)) else sh }
    }

    private fun round2(x: Double): Double = kotlin.math.round(x * 100) / 100

    private fun isoDayOf(epochMillis: Long): String =
        kotlinx.datetime.Instant.fromEpochMilliseconds(epochMillis)
            .toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()

    fun setTripSettled(tripId: String, settled: Boolean) {
        val uid = authService.currentUid ?: return
        val i = trips.indexOfFirst { it.id == tripId }
        if (i < 0) return
        if (!trips[i].isOwnedBy(uid)) return          // owner only
        trips[i] = trips[i].copy(
            settledAt = if (settled) nowMillis() else 0L,
            settledBy = if (settled) uid else "",
        )
        persist(trips[i])
    }

    fun paymentsForTrip(tripId: String): List<com.itinera.app.model.Payment> =
        payments.filter { it.tripId == tripId }

    fun addPayment(tripId: String, fromTravellerId: String, toTravellerId: String, amount: Double) {
        val payment = com.itinera.app.model.Payment(
            id = "pay_${kotlin.random.Random.nextLong()}",
            tripId = tripId,
            fromTravellerId = fromTravellerId,
            toTravellerId = toTravellerId,
            amount = amount,
            createdAt = nowMillis(),
            memberIds = memberIdsForTrip(tripId),
        )
        payments.add(payment)
        ioScope.launch { runCatching { paymentService.savePayment(payment) } }
    }

    fun deletePayment(paymentId: String) {
        val p = payments.firstOrNull { it.id == paymentId }
        payments.removeAll { it.id == paymentId }
        if (p != null) ioScope.launch { runCatching { paymentService.deletePayment(p.tripId, paymentId) } }
    }

    // ===== one-time migrations =====

    /**
     * Copy trips from the old users/{uid}/trips into shared top-level trips/, stamping
     * the current user as owner. Runs once (gated by profile.migratedToShared). Does NOT
     * delete the old data.
     */
    suspend fun migrateToSharedIfNeeded(uid: String) {
        if (profile.migratedToShared) return
        try {
            val legacy = tripService.loadLegacyTrips(uid)
            println("ITINERA: TRIP MIGRATION — found ${legacy.size} legacy trips")
            for (old in legacy) {
                val migrated = old.copy(
                    ownerId = uid,
                    members = mapOf(uid to "owner"),
                    memberIds = listOf(uid),
                )
                tripService.saveTrip(migrated)
            }
            val updated = profile.copy(migratedToShared = true)
            profile = updated
            profileService.saveProfile(uid, updated)
            println("ITINERA: TRIP MIGRATION — done")
        } catch (e: Exception) {
            println("ITINERA: TRIP MIGRATION FAILED — ${e.message}")
        }
    }

    /**
     * Copy documents/expenses from old users/{uid}/... into trips/{tripId}/..., stamping
     * memberIds from their parent trip. Runs once (gated by profile.migratedDocsExpenses).
     * Must run AFTER migrateToSharedIfNeeded so memberIdsForTrip resolves.
     */
    suspend fun migrateDocsExpensesIfNeeded(uid: String) {
        if (profile.migratedDocsExpenses) return
        try {
            val legacyDocs = docService.loadLegacyDocuments(uid)
            for (d in legacyDocs) {
                val shared = d.withAccess()
                docService.saveDocument(if (shared.memberIds.isEmpty()) shared.copy(memberIds = listOf(uid)) else shared)
            }
            val legacyExp = expenseService.loadLegacyExpenses(uid)
            for (e in legacyExp) {
                val ids = memberIdsForTrip(e.tripId).ifEmpty { listOf(uid) }
                expenseService.saveExpense(e.copy(memberIds = ids))
            }
            val updated = profile.copy(migratedDocsExpenses = true)
            profile = updated
            profileService.saveProfile(uid, updated)
            println("ITINERA: DOCS/EXP MIGRATION — ${legacyDocs.size} docs, ${legacyExp.size} expenses")
        } catch (e: Exception) {
            println("ITINERA: DOCS/EXP MIGRATION FAILED — ${e.message}")
        }
    }

    // ===== real-time sync =====

    /** When trips last arrived from the cloud (null until the first snapshot). Shown on Sync & Backup. */
    var lastSyncedAt by mutableStateOf<Long?>(null)
        private set

    /** Start live sync for trips, documents, and expenses (collection-group for the latter two). */
    fun startSync() {
        val uid = authService.currentUid ?: return
        stopSync()
        syncJobs += ioScope.launch {
            tripService.tripsFlow(uid)
                .catch { e -> println("ITINERA: trips sync error — ${e.message}") }
                .collect { remote -> applyTrips(remote); tripsSyncedOnce = true; lastSyncedAt = nowMillis() }
        }
        syncJobs += ioScope.launch {
            docService.documentsFlow(uid)
                .catch { e -> println("ITINERA: docs sync error — ${e.message}") }
                .collect { applyDocuments(it); documentsSyncedOnce = true }
        }
        syncJobs += ioScope.launch {
            expenseService.expensesFlow(uid)
                .catch { e -> println("ITINERA: expenses sync error — ${e.message}") }
                .collect { applyExpenses(it); expensesSyncedOnce = true }
        }

        syncJobs += ioScope.launch {
            activityService.activitiesFlow(uid)
                .catch { e -> println("ITINERA: activities sync error — ${e.message}") }
                .collect { applyActivities(it); activitiesSyncedOnce = true }
        }
        syncJobs += ioScope.launch {
            checklistService.checklistFlow(uid)
                .catch { e -> println("ITINERA: checklist sync error — ${e.message}") }
                .collect { applyChecklist(it); checklistSyncedOnce = true }
        }
        syncJobs += ioScope.launch {
            paymentService.paymentsFlow(uid)
                .catch { e -> println("ITINERA: payments sync error — ${e.message}") }
                .collect { applyPayments(it); paymentsSyncedOnce = true }
        }
    }

    /** Stop all live listeners (call on logout). */
    fun stopSync() {
        syncJobs.forEach { it.cancel() }
        syncJobs.clear()
        tripsListener?.cancel()
        tripsListener = null
        tripsSyncedOnce = false
        documentsSyncedOnce = false
        expensesSyncedOnce = false
        activitiesSyncedOnce = false
        checklistSyncedOnce = false
        paymentsSyncedOnce = false



    }

    // Diff-apply: update only what changed, so lists don't flicker or lose scroll.
    private fun applyTrips(remoteAll: List<Trip>) {
        // Trips in "Recently deleted" (deletedAt set) live in their own list so no normal screen ever sees them.
        val remote = remoteAll.filter { it.deletedAt == 0L }
        trips.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = trips.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (trips[i] != r) trips[i] = r } else trips.add(r)
        }
        val gone = remoteAll.filter { it.deletedAt != 0L }
        deletedTrips.removeAll { local -> gone.none { it.id == local.id } }
        gone.forEach { r ->
            val i = deletedTrips.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (deletedTrips[i] != r) deletedTrips[i] = r } else deletedTrips.add(r)
        }
    }

    private fun applyDocuments(remote: List<DocItem>) {
        documents.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = documents.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (documents[i] != r) documents[i] = r } else documents.add(r)
        }
    }

    private fun applyExpenses(remote: List<Expense>) {
        expenses.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = expenses.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (expenses[i] != r) expenses[i] = r } else expenses.add(r)
        }
    }
    private fun applyPayments(remote: List<com.itinera.app.model.Payment>) {
        payments.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = payments.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (payments[i] != r) payments[i] = r } else payments.add(r)
        }
    }

    private fun applyActivities(remote: List<Activity>) {
        activities.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = activities.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (activities[i] != r) activities[i] = r } else activities.add(r)
        }
    }

    private fun applyChecklist(remote: List<ChecklistItem>) {
        checklist.removeAll { local -> remote.none { it.id == local.id } }
        remote.forEach { r ->
            val i = checklist.indexOfFirst { it.id == r.id }
            if (i >= 0) { if (checklist[i] != r) checklist[i] = r } else checklist.add(r)
        }
    }

    // ===== invites / sharing =====

    /** Generate a short human code like "ITIN-A4F9". */
    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"   // no ambiguous O/0/I/1
        val suffix = (1..4).map { chars.random() }.joinToString("")
        return "ITIN-$suffix"
    }

    /**
     * Owner creates an invite for a trip. Returns the code to share, or null on failure.
     */
    suspend fun createTripInvite(tripId: String): String? {
        val uid = authService.currentUid ?: return null
        val trip = tripById(tripId) ?: return null
        return try {
            val code = generateInviteCode()
            val invite = com.itinera.app.model.Invite(
                id = "inv_${kotlin.random.Random.nextLong()}",
                tripId = tripId,
                tripTitle = trip.title,
                code = code,
                createdBy = uid,
                status = "active",
                createdAt = nowMillis(),
            )
            inviteService.createInvite(invite)
            code
        } catch (e: Exception) {
            println("ITINERA: CREATE INVITE FAILED — ${e.message}")
            null
        }
    }

    /**
     * Invitee joins a trip by code. Two-phase: add self as viewer (blind write),
     * then fan out to the trip's docs/expenses. Returns the trip title on success, null otherwise.
     */
    suspend fun joinTripByCode(code: String): String? {
        val uid = authService.currentUid ?: return null
        return try {
            val invite = inviteService.findByCode(code) ?: run {
                println("ITINERA: JOIN — no active invite for code $code")
                return null
            }
            // Phase 1: add self as viewer (makes us a member)
            val joinerName = listOf(profile.name, profile.surname).filter { it.isNotBlank() }.joinToString(" ")
            inviteService.joinTripAddSelf(invite.tripId, uid, joinerName, profile.email)
            // Phase 2: now a member, fan out to docs/expenses
            inviteService.fanOutToSubcollections(invite.tripId, uid)
            println("ITINERA: JOIN — joined ${invite.tripTitle}")
            invite.tripTitle

        } catch (e: Exception) {
            println("ITINERA: JOIN FAILED — ${e.message}")
            null
        }
    }

    /**
     * Leave a shared trip: remove self from the trip's docs/expenses/activities first
     * (while still a member), then from the trip itself. Owners cannot leave.
     * Returns true on success.
     */
    suspend fun leaveTrip(tripId: String): Boolean {
        val uid = authService.currentUid ?: return false
        val trip = tripById(tripId) ?: return false
        if (trip.ownerId == uid) return false   // owner can't leave their own trip
        return try {
            // Phase 1: remove self from sub-items while still permitted
            inviteService.removeSelfFromSubcollections(tripId, uid)
            // Phase 2: remove self from the trip
            inviteService.leaveTripRemoveSelf(tripId, uid)
            // Local: drop the trip + its sub-items from memory immediately
            trips.removeAll { it.id == tripId }
            documents.removeAll { it.tripId == tripId }
            expenses.removeAll { it.tripId == tripId }
            activities.removeAll { it.tripId == tripId }
            println("ITINERA: LEFT trip ${trip.title}")
            true
        } catch (e: Exception) {
            println("ITINERA: LEAVE FAILED — ${e.message}")
            false
        }
    }

    /** Owner changes a member's role (editor/viewer) or the owner can remove a member. */
    fun setMemberRole(tripId: String, memberUid: String, role: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val trip = trips[idx]
        val newMembers = trip.members.toMutableMap().apply { put(memberUid, role) }
        val newIds = (trip.memberIds + memberUid).distinct()
        val updated = trip.copy(members = newMembers, memberIds = newIds)
        trips[idx] = updated
        persist(updated)
    }

    fun removeMember(tripId: String, memberUid: String) {
        val idx = trips.indexOfFirst { it.id == tripId }
        if (idx < 0) return
        val trip = trips[idx]
        if (trip.ownerId == memberUid) return
        val newMembers = trip.members.toMutableMap().apply { remove(memberUid) }
        val newIds = trip.memberIds.filterNot { it == memberUid }
        val newInfo = trip.memberInfo.toMutableMap().apply { remove(memberUid) }   // ⬅ drop info
        val updated = trip.copy(members = newMembers, memberIds = newIds, memberInfo = newInfo)
        trips[idx] = updated
        persist(updated)
    }

    // ===== geocoding (for the trip map) =====
    private val geocodeCache = mutableMapOf<String, GeoPoint?>()

    private suspend fun geocode(city: String): GeoPoint? {
        val key = city.trim().lowercase()
        if (key.isBlank()) return null
        return geocodeCache.getOrPut(key) { geocodeCity(uploadClient, city) }
    }

    /** Fills any missing lat/lng on one leg in the background, then persists. */
    private fun geocodeLegAsync(tripId: String, legId: String) {
        ioScope.launch {
            val idx = trips.indexOfFirst { it.id == tripId }
            if (idx < 0) return@launch
            val leg = trips[idx].legs.firstOrNull { it.id == legId } ?: return@launch

            val from = if (leg.fromLat == 0.0 && leg.fromLng == 0.0) geocode(leg.fromCity) else null
            val to   = if (leg.toLat == 0.0 && leg.toLng == 0.0) geocode(leg.toCity) else null

            // geocode any stop that's missing coordinates                          // ⬅ ADD
            val stopsNeedWork = leg.stops.any { it.lat == 0.0 && it.lng == 0.0 }     // ⬅ ADD
            val newStops = if (stopsNeedWork) leg.stops.map { stop ->                // ⬅ ADD
                if (stop.lat != 0.0 || stop.lng != 0.0) stop                         // ⬅ ADD
                else geocode(stop.city)?.let {                                       // ⬅ ADD
                    stop.copy(lat = it.lat, lng = it.lng, country = stop.country.ifBlank { it.country })
                } ?: stop                                                            // ⬅ ADD
            } else leg.stops                                                         // ⬅ ADD

            if (from == null && to == null && !stopsNeedWork) return@launch          // ⬅ CHANGED

            val i = trips.indexOfFirst { it.id == tripId }
            if (i < 0) return@launch
            trips[i] = trips[i].copy(legs = trips[i].legs.map { l ->
                if (l.id != legId) l else l.copy(
                    fromLat = from?.lat ?: l.fromLat, fromLng = from?.lng ?: l.fromLng,
                    toLat = to?.lat ?: l.toLat,       toLng = to?.lng ?: l.toLng,
                    country = l.country.ifBlank { to?.country ?: "" },
                    stops = newStops,                                                // ⬅ ADD
                )
            })
            persist(trips[i])
        }
    }

    /** One-shot backfill for legs saved before coordinates existed. Call when the map opens. */
    fun backfillLegCoordinates(tripId: String) {
        val trip = tripById(tripId) ?: return
        trip.legs
            .filter {
                (it.fromLat == 0.0 && it.fromLng == 0.0) ||
                        (it.toLat == 0.0 && it.toLng == 0.0) ||
                        it.country.isBlank() ||
                        it.stops.any { s -> s.lat == 0.0 && s.lng == 0.0 }        // ⬅ ADD
            }
            .forEach { geocodeLegAsync(tripId, it.id) }
    }

    suspend fun fetchTripWeatherFor(trip: Trip): List<DestinationWeather> =
        fetchTripWeather(uploadClient, trip)
}
