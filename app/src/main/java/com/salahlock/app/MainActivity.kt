package com.salahlock.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.salahlock.app.theme.MotionTokens
import com.salahlock.app.theme.SalahLockTheme
import com.salahlock.app.ui.blacklist.AppBlacklistScreen
import com.salahlock.app.ui.home.HomeScreen
import com.salahlock.app.ui.azkar.AzkarCategoriesScreen
import com.salahlock.app.ui.hadith.HadithMainScreen
import com.salahlock.app.ui.hadith.HadithTopicsScreen
import com.salahlock.app.ui.knowledge.AzkarReaderScreen
import com.salahlock.app.ui.knowledge.CollectionBooksScreen
import com.salahlock.app.ui.knowledge.HadithReaderScreen
import com.salahlock.app.ui.quran.QuranMainScreen
import com.salahlock.app.ui.navigation.BottomNavItems
import com.salahlock.app.ui.navigation.FloatingBottomNavigationBar
import com.salahlock.app.ui.navigation.Screen
import com.salahlock.app.ui.onboarding.OnboardingScreen
import com.salahlock.app.ui.masjid.LocalMasjidScreen
import com.salahlock.app.ui.profile.ProfileScreen
import com.salahlock.app.ui.qibla.QiblaScreen
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private var widgetNavigationRequest by mutableStateOf<Pair<String, Long>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetNavigationRequest = intent.widgetNavigationRequest()
        enableEdgeToEdge()

        val application = application as SalahLockApplication
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (isActive) {
                    if (application.userPreferences.onboardingDone.first()) {
                        application.locationHelper.saveGpsLocation(application.userPreferences)
                    }
                    delay(30 * 60 * 1_000L)
                }
            }
        }

        // Gather UMP consent first (needs an Activity). Once resolved, and only if
        // ads may be requested, initialize AdMob + warm the daily interstitial.
        // Fail-open: any consent/init error leaves the app fully functional.
        com.salahlock.app.ads.ConsentManager.gatherConsent(this) { canRequestAds ->
            if (canRequestAds) {
                com.salahlock.app.ads.DailyInterstitialManager.preload(applicationContext)
            }
        }

        setContent {
            val app = LocalContext.current.applicationContext as SalahLockApplication
            val themePreference by app.userPreferences.themePreference.collectAsStateWithLifecycle(
                initialValue = com.salahlock.app.data.preferences.UserPreferences.ThemePreference.SYSTEM
            )

            val themeMode = when (themePreference) {
                com.salahlock.app.data.preferences.UserPreferences.ThemePreference.SYSTEM -> {
                    if (androidx.compose.foundation.isSystemInDarkTheme()) com.salahlock.app.theme.ThemeMode.DARK
                    else com.salahlock.app.theme.ThemeMode.LIGHT
                }
                com.salahlock.app.data.preferences.UserPreferences.ThemePreference.LIGHT -> com.salahlock.app.theme.ThemeMode.LIGHT
                com.salahlock.app.data.preferences.UserPreferences.ThemePreference.DARK -> com.salahlock.app.theme.ThemeMode.DARK
                com.salahlock.app.data.preferences.UserPreferences.ThemePreference.AMOLED -> com.salahlock.app.theme.ThemeMode.AMOLED
            }

            // BM-012: drive system-bar icon polarity from the resolved APP theme,
            // not the system dark-mode at onCreate — otherwise a user whose app
            // theme differs from the OS setting gets invisible (light-on-light or
            // dark-on-dark) status/navigation icons under edge-to-edge.
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect {
                val window = (view.context as android.app.Activity).window
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                val lightBars = themeMode == com.salahlock.app.theme.ThemeMode.LIGHT
                controller.isAppearanceLightStatusBars = lightBars
                controller.isAppearanceLightNavigationBars = lightBars
            }

            SalahLockTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SalahLockApp(widgetNavigationRequest)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        widgetNavigationRequest = intent.widgetNavigationRequest()
    }
}

@Composable
fun SalahLockApp(widgetNavigationRequest: Pair<String, Long>? = null) {
    val context = LocalContext.current
    val app = context.applicationContext as SalahLockApplication
    val scope = rememberCoroutineScope()

    val onboardingDone by app.userPreferences.onboardingDone
        .collectAsStateWithLifecycle(initialValue = null)

    AnimatedContent(
        targetState = onboardingDone,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "root_nav",
    ) { done ->
        when (done) {
            null -> Box(modifier = Modifier.fillMaxSize())
            false -> OnboardingScreen(
                onComplete = {
                    scope.launch {
                        app.userPreferences.setOnboardingDone(true)
                        app.blacklistRepository.populateInstalledApps()
                    }
                }
            )
            true -> {
                // The daily interstitial is NOT shown on cold launch / Home landing.
                // It triggers on a natural, non-worship transition (returning to the
                // Home tab after the user has actively navigated the app) — see
                // MainTabsContent.
                MainAppContent(widgetNavigationRequest)
            }
        }
    }
}

/**
 * Root navigation host.
 *
 * Architecture:
 *  "main" destination → [MainTabsContent] — HorizontalPager with 5 tabs, swipeable.
 *  Deep screens (Profile, Blacklist, HadithReader, …) push on top via NavController.
 *
 * Swipe between tabs is handled by the pager.
 * Bottom nav taps animate the pager to the selected page (spring, no bounce).
 * Deep-screen transitions use fade-through at 250ms (MotionTokens.Normal).
 */
@Composable
fun MainAppContent(widgetNavigationRequest: Pair<String, Long>? = null) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "main",
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            fadeIn(MotionTokens.normalTween())
        },
        exitTransition = {
            fadeOut(MotionTokens.fastTween())
        },
        popEnterTransition = {
            fadeIn(MotionTokens.normalTween())
        },
        popExitTransition = {
            fadeOut(MotionTokens.fastTween())
        },
    ) {
        // ── MAIN PAGER HOST ─────────────────────────────────────────────────────
        composable("main") {
            MainTabsContent(navController = navController)
        }

        // ── DEEP SCREENS ────────────────────────────────────────────────────────
        // Profile opens with a Google-style slide-from-left + fade + slight scale
        // (MotionTokens.Normal, no overshoot). Matches the left-edge swipe direction.
        composable(
            Screen.Profile.route,
            enterTransition = {
                slideInHorizontally(MotionTokens.normalTween()) { -it / 4 } +
                    fadeIn(MotionTokens.normalTween()) +
                    scaleIn(MotionTokens.normalTween(), initialScale = 0.96f)
            },
            popExitTransition = {
                slideOutHorizontally(MotionTokens.normalTween()) { -it / 4 } +
                    fadeOut(MotionTokens.fastTween()) +
                    scaleOut(MotionTokens.normalTween(), targetScale = 0.96f)
            },
        ) {
            ProfileScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToBlacklist = { navController.navigate(Screen.Blacklist.route) },
                onNavigate = { route -> navController.navigate(route) },
            )
        }

        // ── SL-009: dedicated settings pages (reuse ProfileViewModel + sections) ──
        composable("settings/verification") {
            com.salahlock.app.ui.profile.VerificationSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/appearance") {
            com.salahlock.app.ui.profile.AppearanceSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/backup") {
            com.salahlock.app.ui.profile.BackupSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/app") {
            com.salahlock.app.ui.profile.AppSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/lock_per_prayer") {
            com.salahlock.app.ui.profile.SalahLockSettingsScreen(
                onBack = { navController.popBackStack() },
                onConfigureMasjid = { navController.navigate("local_masjid_setup") },
            )
        }
        composable("settings/permissions") {
            com.salahlock.app.ui.profile.PermissionStatusScreen(onBack = { navController.popBackStack() })
        }
        composable("help_center") {
            com.salahlock.app.ui.profile.HelpCenterScreen(onBack = { navController.popBackStack() })
        }
        // Monthly Spiritual Reflection — private frozen monthly reports (Style E, AMOLED)
        composable("monthly_reflections") {
            com.salahlock.app.ui.reflection.MonthlyReflectionScreen(onBack = { navController.popBackStack() })
        }
        composable("local_masjid_setup") {
            LocalMasjidScreen(onBack = { navController.popBackStack() })
        }
        composable("settings/prayer_source") {
            com.salahlock.app.ui.profile.PrayerLocationSettingsScreen(
                onBack = { navController.popBackStack() },
                onConfigureMasjid = { navController.navigate("local_masjid_setup") },
            )
        }
        // Qibla — folded out of the tab bar (Sprint N.3); opened from the Home card.
        composable(Screen.Qibla.route) {
            QiblaScreen()
        }
        composable(Screen.Blacklist.route) {
            AppBlacklistScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable("collection_books/{collection}") { backStackEntry ->
            val collection = backStackEntry.arguments?.getString("collection") ?: ""
            CollectionBooksScreen(
                collectionName = collection,
                onNavigateToReader = { coll, book ->
                    navController.navigate("hadith_reader/book/$coll/$book")
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable("hadith_reader/topic/{topic}") { backStackEntry ->
            val topic = backStackEntry.arguments?.getString("topic") ?: ""
            HadithReaderScreen(topic = topic, language = "eng", onBack = { navController.popBackStack() })
        }
        composable("hadith_reader/book/{collection}/{bookNumber}") { backStackEntry ->
            val collection = backStackEntry.arguments?.getString("collection") ?: ""
            val bookNumber = backStackEntry.arguments?.getString("bookNumber") ?: ""
            HadithReaderScreen(
                collection = collection, bookNumber = bookNumber, language = "eng",
                onBack = { navController.popBackStack() },
            )
        }
        composable("hadith_reader/single/{hadithId}") { backStackEntry ->
            val encodedId = backStackEntry.arguments?.getString("hadithId") ?: ""
            val hadithId = java.net.URLDecoder.decode(encodedId, "UTF-8")
            HadithReaderScreen(hadithId = hadithId, language = "eng", onBack = { navController.popBackStack() })
        }
        composable("azkar_reader/{category}") { backStackEntry ->
            val category = backStackEntry.arguments?.getString("category") ?: ""
            AzkarReaderScreen(category = category, onBack = { navController.popBackStack() })
        }

        // ── BM-010 modules + BM-011 relocated deep screens ─────────────────────
        // Azkar categories — moved out of the retired Knowledge tab (Home menu → Azkar).
        composable("azkar") {
            AzkarCategoriesScreen(
                onOpenCategory = { category -> navController.navigate("azkar_reader/$category") },
                onBack = { navController.popBackStack() },
            )
        }
        // Hadith "By Topic" browse + Popular Topics "See All".
        composable("hadith_topics") {
            HadithTopicsScreen(
                onOpenTopic = { topic -> navController.navigate("hadith_reader/topic/$topic") },
                onBack = { navController.popBackStack() },
            )
        }
        composable("quran_reader/{surah}?ayah={ayah}") { backStackEntry ->
            val surah = backStackEntry.arguments?.getString("surah")?.toIntOrNull() ?: 1
            val ayah = backStackEntry.arguments?.getString("ayah")?.toIntOrNull()
            com.salahlock.app.ui.quran.QuranReaderScreen(
                surahNumber = surah,
                initialAyah = ayah,
                onBack = { navController.popBackStack() },
            )
        }
        // BM-QURAN-PAGES — Mushaf page (604) reader; shares the canonical Quran data.
        composable("quran_page/{page}") { backStackEntry ->
            val page = backStackEntry.arguments?.getString("page")?.toIntOrNull() ?: 1
            com.salahlock.app.ui.quran.QuranPageReaderScreen(
                initialPage = page,
                onBack = { navController.popBackStack() },
                onOpenSurahAyah = { surah, ayah ->
                    navController.navigate("quran_reader/$surah?ayah=$ayah")
                },
            )
        }
        composable("bookmarks") {
            com.salahlock.app.ui.bookmarks.BookmarksScreen(
                onOpenBookmark = { item ->
                    bookmarkRoute(item)?.let { navController.navigate(it) }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable("collections") {
            com.salahlock.app.ui.collections.CollectionsScreen(
                onOpenCollection = { id -> navController.navigate("collection/$id") },
                onBack = { navController.popBackStack() },
            )
        }
        composable("collection/{id}") { backStackEntry ->
            val id = backStackEntry.arguments?.getString("id")?.toLongOrNull() ?: -1L
            com.salahlock.app.ui.collections.CollectionDetailScreen(
                collectionId = id,
                onOpenBookmark = { item ->
                    bookmarkRoute(item)?.let { navController.navigate(it) }
                },
                onBack = { navController.popBackStack() },
            )
        }

    }

    LaunchedEffect(widgetNavigationRequest?.second) {
        widgetNavigationRequest?.first?.let { route ->
            navController.navigate(route) { launchSingleTop = true }
        }
    }
}

/**
 * BM-010 — maps a unified bookmark to its module's reader route.
 * Returns null when the navigation payload is incomplete (defensive; the
 * aggregation layer always sets the fields relevant to the type).
 */
private fun bookmarkRoute(item: com.salahlock.app.data.model.BookmarkItem): String? =
    when (item.type) {
        com.salahlock.app.data.model.BookmarkType.QURAN -> item.surah?.let { s ->
            if (item.ayah != null) "quran_reader/$s?ayah=${item.ayah}" else "quran_reader/$s"
        }
        com.salahlock.app.data.model.BookmarkType.HADITH,
        com.salahlock.app.data.model.BookmarkType.KNOWLEDGE ->
            item.hadithId?.let { "hadith_reader/single/${java.net.URLEncoder.encode(it, "UTF-8")}" }
        com.salahlock.app.data.model.BookmarkType.AZKAR ->
            item.azkarCategory?.let { "azkar_reader/$it" }
    }

/**
 * BM-011 — four-tab pager content. Placed at the "main" NavHost destination.
 *
 * Pages:  0=Home  1=Lock Apps  2=Quran  3=Hadith
 *
 * [beyondViewportPageCount]=1 keeps adjacent pages alive to preserve scroll state
 * and ViewModel state across swipes.
 */
@Composable
private fun MainTabsContent(navController: androidx.navigation.NavController) {
    val pagerState = rememberPagerState(pageCount = { BottomNavItems.size })
    val scope = rememberCoroutineScope()

    // ── Daily interstitial trigger ────────────────────────────────────────────
    // Natural, non-worship transition: fires only when the user SETTLES back on the
    // Home tab AFTER having actively navigated to another tab this session. This is
    // never a cold launch (initial page is Home with hasLeftHome=false), never a
    // Home landing on open, and never fires around lock/verification/reading (those
    // are separate Activities/deep screens). The manager enforces the 24h cap, the
    // lock-window guard, consent, and fail-open behaviour.
    val app = LocalContext.current.applicationContext as SalahLockApplication
    val adActivity = androidx.activity.compose.LocalActivity.current
    var hasLeftHome by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (settled != 0) {
            hasLeftHome = true
        } else if (hasLeftHome && BuildConfig.ADS_ENABLED && adActivity != null) {
            com.salahlock.app.ads.DailyInterstitialManager.maybeShow(adActivity, app)
        }
    }

    // Left-edge swipe → open Profile (Gmail / Google Drive style).
    // Only arms when the gesture STARTS within 32dp of the left edge, and consumes
    // on the Initial pass so the HorizontalPager never sees edge drags. Normal swipes
    // (starting beyond 32dp) fall through to the pager untouched.
    val density = LocalDensity.current
    val edgePx = with(density) { 32.dp.toPx() }
    val triggerPx = with(density) { 56.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.x > edgePx) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    var fired = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        dx += change.positionChange().x
                        dy += change.positionChange().y
                        if (!fired && dx > triggerPx && dx > kotlin.math.abs(dy)) {
                            fired = true
                            change.consume()
                            navController.navigate(Screen.Profile.route)
                        }
                        if (change.changedToUp() || !change.pressed) break
                    }
                }
            }
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            userScrollEnabled = true,
            key = { it },
        ) { page ->
            when (page) {
                0 -> HomeScreen(
                    onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                    onNavigateToQibla = { navController.navigate(Screen.Qibla.route) },
                    onNavigateToAzkar = { navController.navigate("azkar") },
                    onNavigateToBookmarks = { navController.navigate("bookmarks") },
                    onNavigateToLocalMasjid = { navController.navigate("local_masjid_setup") },
                    onNavigateToPrayerSettings = { navController.navigate("settings/prayer_source") },
                    onNavigateToNotificationSettings = { navController.navigate("settings/app") },
                )
                // Lock Apps tab — reuses AppBlacklistScreen (no back arrow in tab mode)
                1 -> AppBlacklistScreen(onNavigateBack = null)
                // BM-011 — Quran main tab
                2 -> QuranMainScreen(
                    onOpenSurah = { surah, ayah ->
                        navController.navigate(
                            if (ayah != null) "quran_reader/$surah?ayah=$ayah" else "quran_reader/$surah",
                        )
                    },
                    onOpenBookmarks = { navController.navigate("bookmarks") },
                    onOpenCollections = { navController.navigate("collections") },
                    onOpenPage = { page -> navController.navigate("quran_page/$page") },
                )
                // BM-011 — Hadith main tab
                3 -> HadithMainScreen(
                    onOpenCollectionBooks = { collection ->
                        navController.navigate("collection_books/$collection")
                    },
                    onOpenTopics = { navController.navigate("hadith_topics") },
                    onOpenTopic = { topic ->
                        navController.navigate("hadith_reader/topic/$topic")
                    },
                    onOpenSingleHadith = { hadithId ->
                        navController.navigate("hadith_reader/single/${java.net.URLEncoder.encode(hadithId, "UTF-8")}")
                    },
                    onOpenBookmarks = { navController.navigate("bookmarks") },
                )
            }
        }

        // Icon-only floating nav — synced with pager position
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            FloatingBottomNavigationBar(
                pagePosition = pagerState.currentPage + pagerState.currentPageOffsetFraction,
                onTabSelected = { index ->
                    scope.launch {
                        pagerState.animateScrollToPage(
                            page = index,
                            animationSpec = tween(
                                durationMillis = MotionTokens.NavSelection,
                                easing = MotionTokens.EmphasisEasing,
                            ),
                        )
                    }
                },
            )
        }
    }

}

private fun Intent.widgetNavigationRequest(): Pair<String, Long>? =
    getStringExtra(com.salahlock.app.widget.NiyyahWidgetUpdater.EXTRA_WIDGET_ROUTE)
        ?.takeIf(String::isNotBlank)
        ?.let { it to android.os.SystemClock.elapsedRealtimeNanos() }
