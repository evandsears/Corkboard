package com.corkboard.app.ui.main

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.Entry
import com.corkboard.app.data.model.Mood
import com.corkboard.app.data.model.MoodUtils
import com.corkboard.app.data.repository.AuthRepository
import com.corkboard.app.data.repository.BillingRepository
import com.corkboard.app.data.repository.EntryRepository
import com.corkboard.app.theme.ThemeMode
import com.corkboard.app.theme.ThemePreferences
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.corkboard.app.util.RateAppManager
import com.corkboard.app.worker.DailyReminderWorker
import com.corkboard.app.worker.NotificationPreferences
import com.corkboard.app.worker.ReminderMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Date

class MainViewModel(
    application: Application,
    private val authRepository: AuthRepository = AuthRepository(),
    private val entryRepository: EntryRepository = EntryRepository(),
    private val billingRepository: BillingRepository = BillingRepository(application)
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        AuthRepository(),
        EntryRepository(),
        BillingRepository(application)
    )

    private val _isDemoMode = MutableStateFlow(false)
    val isDemoMode: StateFlow<Boolean> = _isDemoMode.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemePreferences.getThemeMode(application))
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _isDynamicColorEnabled = MutableStateFlow(ThemePreferences.isDynamicColorEnabled(application))
    val isDynamicColorEnabled: StateFlow<Boolean> = _isDynamicColorEnabled.asStateFlow()

    private val _reminderMode = MutableStateFlow(NotificationPreferences.getReminderMode(application))
    val reminderMode: StateFlow<ReminderMode> = _reminderMode.asStateFlow()

    private val _reminderHour = MutableStateFlow(NotificationPreferences.getScheduledHour(application))
    val reminderHour: StateFlow<Int> = _reminderHour.asStateFlow()

    private val _reminderMinute = MutableStateFlow(NotificationPreferences.getScheduledMinute(application))
    val reminderMinute: StateFlow<Int> = _reminderMinute.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        ThemePreferences.setThemeMode(getApplication(), mode)
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        _isDynamicColorEnabled.value = enabled
        ThemePreferences.setDynamicColorEnabled(getApplication(), enabled)
    }

    fun setReminderMode(mode: ReminderMode) {
        _reminderMode.value = mode
        val app = getApplication<Application>()
        NotificationPreferences.setReminderMode(app, mode)
        DailyReminderWorker.schedule(app, forceReschedule = true)
    }

    fun setReminderTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        _reminderHour.value = safeHour
        _reminderMinute.value = safeMinute
        val app = getApplication<Application>()
        NotificationPreferences.setScheduledTime(app, safeHour, safeMinute)
        if (_reminderMode.value == ReminderMode.SCHEDULED) {
            DailyReminderWorker.schedule(app, forceReschedule = true)
        }
    }

    val isAdFree: StateFlow<Boolean> = combine(billingRepository.isAdFree, _isDemoMode) { adFree, demo ->
        adFree || demo
    }.stateIn(viewModelScope, SharingStarted.Eagerly, billingRepository.isAdFree.value)

    val removeAdsPrice: StateFlow<String?> = billingRepository.removeAdsPrice

    fun buyRemoveAds(activity: Activity): Boolean {
        return billingRepository.launchBillingFlow(activity)
    }

    fun restorePurchases(activity: Activity? = null) {
        billingRepository.queryExistingPurchases { restored ->
            activity?.runOnUiThread {
                val message = if (restored) "Purchases restored! Ads removed ✨" else "No active purchases found."
                android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val _currentUser = MutableStateFlow<FirebaseUser?>(authRepository.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isAuthReady = MutableStateFlow(false)
    val isAuthReady: StateFlow<Boolean> = _isAuthReady.asStateFlow()

    private val _entries = MutableStateFlow<ImmutableList<Entry>>(persistentListOf())
    val entries: StateFlow<ImmutableList<Entry>> = _entries.asStateFlow()

    private val _customMoods = MutableStateFlow<ImmutableList<CustomMood>>(persistentListOf())
    val customMoods: StateFlow<ImmutableList<CustomMood>> = _customMoods.asStateFlow()

    private var entriesJob: Job? = null
    private var customMoodsJob: Job? = null
    private var observedUserId: String? = null
    private var lastSyncedJournaledToday: Boolean? = null

    private val _isLoadingEntries = MutableStateFlow(false)
    val isLoadingEntries: StateFlow<Boolean> = _isLoadingEntries.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    // UI state
    var selectedTab = MutableStateFlow(1) // 0: Gallery, 1: Home/Feed (centered), 2: Board
    var isComposeOpen = MutableStateFlow(false)
    var editingEntry = MutableStateFlow<Entry?>(null)
    var isSettingsOpen = MutableStateFlow(false)
    var isWhatsNewOpen = MutableStateFlow(false)
    var fullScreenImageUrl = MutableStateFlow<String?>(null)
    var selectedGalleryEntry = MutableStateFlow<Entry?>(null)
    var entryToDelete = MutableStateFlow<Entry?>(null)
    var isRatePromptOpen = MutableStateFlow(false)
    var hasAnimatedFeedCards = false

    fun checkRatingPrompt() {
        val totalEntries = _entries.value.size
        val context = getApplication<Application>().applicationContext
        if (RateAppManager.shouldShowPrompt(context, totalEntries)) {
            RateAppManager.onPromptShown(context)
            isRatePromptOpen.value = true
        }
    }

    init {
        viewModelScope.launch {
            authRepository.observeAuthState().collectLatest { user ->
                _currentUser.value = user
                _isAuthReady.value = true
                if (user != null) {
                    if (observedUserId != user.uid) {
                        observedUserId = user.uid
                        observeUserEntries(user.uid)
                        observeCustomMoods(user.uid)
                        DailyReminderWorker.schedule(getApplication())
                    }
                } else {
                    observedUserId = null
                    entriesJob?.cancel()
                    customMoodsJob?.cancel()
                    entriesJob = null
                    customMoodsJob = null
                    _entries.value = persistentListOf()
                    _customMoods.value = persistentListOf()
                    _isLoadingEntries.value = false
                    hasAnimatedFeedCards = false
                    lastSyncedJournaledToday = null
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        billingRepository.endConnection()
    }

    private fun observeUserEntries(userId: String) {
        entriesJob?.cancel()
        _isLoadingEntries.value = true
        entriesJob = viewModelScope.launch {
            try {
                entryRepository.observeEntries(userId).collectLatest { list ->
                    val immutableList = list.toImmutableList()
                    _entries.value = immutableList
                    _isLoadingEntries.value = false
                    syncCustomMoodsFromEntries(userId, immutableList)
                    syncJournalReminderState(immutableList)
                }
            } catch (_: Exception) {
                _isLoadingEntries.value = false
            }
        }
    }

    private fun syncJournalReminderState(entries: List<Entry>) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.Default) {
            val hasEntryToday = entries.any { entry ->
                val timestamp = entry.createdAt?.toDate()?.time ?: 0L
                DailyReminderWorker.isTimestampToday(timestamp)
            }
            if (lastSyncedJournaledToday == hasEntryToday) return@launch
            lastSyncedJournaledToday = hasEntryToday
            if (hasEntryToday) {
                DailyReminderWorker.recordJournaledToday(context)
            } else {
                DailyReminderWorker.clearJournaledToday(context)
            }
        }
    }

    private fun syncCustomMoodsFromEntries(userId: String, entries: List<Entry>) {
        val currentMoods = _customMoods.value
        viewModelScope.launch(Dispatchers.Default) {
            val discovered = mutableListOf<CustomMood>()

            for (entry in entries) {
                val moodStr = entry.mood?.trim() ?: continue
                if (moodStr.isBlank()) continue
                if (Mood.fromValue(moodStr) != null) continue

                val alreadyKnown = currentMoods.any { it.matches(moodStr) } || discovered.any { it.matches(moodStr) }
                if (!alreadyKnown) {
                    discovered.add(CustomMood.fromLegacyString(moodStr))
                }
            }

            if (discovered.isNotEmpty()) {
                val merged = (currentMoods + discovered)
                    .distinctBy { MoodUtils.toSlug(it.label) }
                    .toImmutableList()
                _customMoods.value = merged
                try {
                    authRepository.saveCustomMoods(userId, merged)
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Failed to sync custom moods from entries: ${e.message}")
                }
            }
        }
    }

    private fun observeCustomMoods(userId: String) {
        customMoodsJob?.cancel()
        customMoodsJob = viewModelScope.launch {
            try {
                authRepository.observeCustomMoods(userId).collectLatest { list ->
                    _customMoods.value = list.toImmutableList()
                    // Also check current entries against newly received custom moods
                    val currentEntries = _entries.value
                    if (currentEntries.isNotEmpty()) {
                        syncCustomMoodsFromEntries(userId, currentEntries)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun addCustomMood(label: String, emoji: String, colorHex: String): CustomMood {
        val user = _currentUser.value
        val safeSlug = MoodUtils.toSlug(label)
        val id = if (safeSlug.isNotBlank()) safeSlug else "custom_${System.currentTimeMillis()}"
        val newMood = CustomMood(
            id = id,
            label = label.trim().ifBlank { "Custom" },
            emoji = emoji.trim().ifBlank { MoodUtils.suggestEmoji(label) },
            colorHex = colorHex
        )

        // Optimistically update
        _customMoods.value = (_customMoods.value.filter { !it.matches(id) && !it.label.equals(newMood.label, ignoreCase = true) } + newMood)
            .distinctBy { MoodUtils.toSlug(it.label) }
            .toImmutableList()

        if (user != null) {
            viewModelScope.launch {
                try {
                    authRepository.addCustomMood(user.uid, newMood)
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Failed to add custom mood: ${e.message}")
                }
            }
        }
        return newMood
    }

    fun deleteCustomMood(customMood: CustomMood) {
        val user = _currentUser.value ?: return
        _customMoods.value = _customMoods.value
            .filter { !it.matches(customMood.id) && !it.label.equals(customMood.label, ignoreCase = true) }
            .toImmutableList()
        viewModelScope.launch {
            try {
                authRepository.deleteCustomMood(user.uid, customMood)
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Failed to delete custom mood: ${e.message}")
            }
        }
    }

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = authRepository.signInWithGoogle(context)
            _isAuthLoading.value = false
            result.onFailure {
                val msg = it.localizedMessage ?: "Google sign-in failed. Please try again."
                if (msg != "Sign-in cancelled.") {
                    _authError.value = if (msg.contains("No credentials available", ignoreCase = true)) {
                        "Google Sign-In: Debug SHA-1 fingerprint needs to be added in Firebase Console."
                    } else {
                        msg
                    }
                }
            }
        }
    }

    fun signInAnonymously() {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = authRepository.signInAnonymously()
            _isAuthLoading.value = false
            result.onSuccess { user ->
                _isDemoMode.value = true
                populateDemoPostsIfEmpty(user.uid)
            }.onFailure {
                // If Firebase Anonymous is disabled ("This operation is restricted to administrators only") or network fails,
                // seamlessly enter In-Memory Demo Mode so the user can immediately take Play Store screenshots!
                enterLocalDemoMode()
            }
        }
    }

    fun enterLocalDemoMode() {
        _isDemoMode.value = true
        _authError.value = null
        _isAuthReady.value = true
        if (_entries.value.isEmpty()) {
            _entries.value = getCozySamplePosts().toImmutableList()
        }
        DailyReminderWorker.schedule(getApplication())
        android.widget.Toast.makeText(
            getApplication(),
            "Welcome to Guest Mode ✨",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    fun loadSamplePosts() {
        val samplePosts = getCozySamplePosts()
        val user = _currentUser.value
        if (user != null && !_isDemoMode.value) {
            viewModelScope.launch {
                try {
                    entryRepository.addEntriesBatch(user.uid, samplePosts)
                } catch (e: Exception) {
                    android.util.Log.e("MainViewModel", "Failed to insert sample posts: ${e.message}")
                }
            }
        } else {
            _entries.value = samplePosts.toImmutableList()
        }
        android.widget.Toast.makeText(
            getApplication(),
            "Cozy sample posts loaded 📸",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun populateDemoPostsIfEmpty(userId: String) {
        viewModelScope.launch {
            try {
                if (!entryRepository.hasAnyEntries(userId)) {
                    entryRepository.addEntriesBatch(userId, getCozySamplePosts())
                }
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Failed to populate demo posts in Firestore: ${e.message}")
                _entries.value = getCozySamplePosts().toImmutableList()
            }
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun signInWithEmail(email: String, pass: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = authRepository.signInWithEmail(email, pass)
            _isAuthLoading.value = false
            result.onFailure {
                _authError.value = it.localizedMessage ?: "Invalid email or password."
            }
        }
    }

    fun signUpWithEmail(email: String, pass: String, name: String, emoji: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authError.value = null
            val result = authRepository.signUpWithEmail(email, pass, name, emoji)
            _isAuthLoading.value = false
            result.onFailure {
                _authError.value = it.localizedMessage ?: "Account creation failed."
            }
        }
    }

    fun signOut() {
        _isDemoMode.value = false
        _entries.value = persistentListOf()
        DailyReminderWorker.clearLocalReminderState(getApplication())
        DailyReminderWorker.cancelAll(getApplication())
        authRepository.signOut()
    }

    fun saveEntry(
        content: String?,
        mood: String?,
        image: String?,
        onError: () -> Unit = {}
    ) {
        if (_isDemoMode.value && _currentUser.value == null) {
            val currentEdit = editingEntry.value
            if (currentEdit != null) {
                _entries.value = _entries.value.map {
                    if (it.id == currentEdit.id) {
                        it.copy(content = content, mood = mood, image = image)
                    } else it
                }.toImmutableList()
            } else {
                val newEntry = Entry(
                    id = "demo_${System.currentTimeMillis()}",
                    content = content,
                    mood = mood,
                    image = image,
                    createdAt = Timestamp.now(),
                    uid = "demo_user",
                    favorite = false
                )
                _entries.value = (listOf(newEntry) + _entries.value).toImmutableList()
                DailyReminderWorker.recordJournaledToday(getApplication())
            }
            editingEntry.value = null
            isComposeOpen.value = false
            return
        }

        val user = _currentUser.value ?: run {
            onError()
            return
        }
        val currentEdit = editingEntry.value

        viewModelScope.launch {
            try {
                if (currentEdit != null) {
                    entryRepository.updateEntry(
                        userId = user.uid,
                        entryId = currentEdit.id,
                        content = content,
                        mood = mood,
                        image = image
                    )
                } else {
                    entryRepository.addEntry(
                        userId = user.uid,
                        content = content,
                        mood = mood,
                        image = image
                    )
                    DailyReminderWorker.recordJournaledToday(getApplication())
                    checkRatingPrompt()
                }
                editingEntry.value = null
                isComposeOpen.value = false
            } catch (e: Exception) {
                android.util.Log.e("MainViewModel", "Failed to save entry: ${e.message}", e)
                android.widget.Toast.makeText(
                    getApplication(),
                    "Failed to save post. Please try again.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                onError()
            }
        }
    }

    fun toggleFavorite(entry: Entry) {
        val newFav = entry.favorite != true
        _entries.value = _entries.value.map {
            if (it.id == entry.id) it.copy(favorite = newFav) else it
        }.toImmutableList()
        if (selectedGalleryEntry.value?.id == entry.id) {
            selectedGalleryEntry.value = selectedGalleryEntry.value?.copy(favorite = newFav)
        }
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            entryRepository.toggleFavorite(user.uid, entry.id, entry.favorite == true)
        }
    }

    fun deleteEntry(entry: Entry) {
        val updatedList = _entries.value.filter { it.id != entry.id }.toImmutableList()
        _entries.value = updatedList
        entryToDelete.value = null
        syncJournalReminderState(updatedList)
        val user = _currentUser.value ?: return
        viewModelScope.launch {
            entryRepository.deleteEntry(user.uid, entry.id)
        }
    }

    fun updateAvatar(photoUrlOrEmoji: String) {
        viewModelScope.launch {
            authRepository.updateAvatar(photoUrlOrEmoji)
        }
    }

    suspend fun exportData(): String {
        val user = _currentUser.value ?: return "[]"
        return entryRepository.exportEntriesToJson(user.uid)
    }

    suspend fun importData(json: String): Int {
        val user = _currentUser.value ?: return 0
        return entryRepository.importEntriesFromJson(user.uid, json)
    }

    suspend fun deleteAllData() {
        if (_isDemoMode.value && _currentUser.value == null) {
            _entries.value = persistentListOf()
            _isDemoMode.value = false
            return
        }
        val user = _currentUser.value ?: return
        entryRepository.deleteAllEntries(user.uid)
        authRepository.deleteUserAccount()
    }

    companion object {
        fun getCozySamplePosts(): List<Entry> {
            val now = System.currentTimeMillis()
            val hour = 3600 * 1000L
            val day = 24 * 3600 * 1000L

            return listOf(
                Entry(
                    id = "demo_1",
                    content = "Put my phone on Do Not Disturb, made a warm cup of matcha, and listened to the gentle morning rain on the porch. Tension completely melted away. 🌧️🍵",
                    mood = "calm",
                    image = "https://images.unsplash.com/photo-1501339847302-ac426a4a7cbb?w=600&q=80",
                    createdAt = Timestamp(Date(now - 2 * hour)),
                    uid = "demo_user",
                    favorite = true
                ),
                Entry(
                    id = "demo_2",
                    content = "Shipped the new update today! 🚀 Still riding the adrenaline wave—so proud of how far this cozy app has come. Dinner with friends tonight!",
                    mood = "excited",
                    image = null,
                    createdAt = Timestamp(Date(now - 5 * hour)),
                    uid = "demo_user",
                    favorite = true
                ),
                Entry(
                    id = "demo_3",
                    content = "Early morning walk along the lake with golden hour light bouncing off the water. Feeling deeply grateful for these simple quiet moments. ✨",
                    mood = "happy",
                    image = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=600&q=80",
                    createdAt = Timestamp(Date(now - 1 * day - 3 * hour)),
                    uid = "demo_user",
                    favorite = false
                ),
                Entry(
                    id = "demo_4",
                    content = "Three uninterrupted hours of heads-down deep flow. Knocked out the hardest problem on the board before lunch. 🎯💻",
                    mood = "focused",
                    image = "https://images.unsplash.com/photo-1499750310107-5fef28a66643?w=600&q=80",
                    createdAt = Timestamp(Date(now - 1 * day - 6 * hour)),
                    uid = "demo_user",
                    favorite = false
                ),
                Entry(
                    id = "demo_5",
                    content = "Evening wind-down: chamomile tea, dim lights, and reading by the fireplace. Sleeping early tonight feels like true luxury. 📖✨",
                    mood = "calm",
                    image = null,
                    createdAt = Timestamp(Date(now - 2 * day)),
                    uid = "demo_user",
                    favorite = true
                ),
                Entry(
                    id = "demo_6",
                    content = "Ordinary Wednesday. Grocery run, folded laundry, prepped a warm stew. Finding peace in the rhythm of the day.",
                    mood = "neutral",
                    image = null,
                    createdAt = Timestamp(Date(now - 3 * day)),
                    uid = "demo_user",
                    favorite = false
                )
            )
        }
    }
}
