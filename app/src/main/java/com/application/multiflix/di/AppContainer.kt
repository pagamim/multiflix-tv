package com.application.multiflix.di

import android.content.Context
import com.application.multiflix.core.auth.AuthRepository
import com.application.multiflix.core.payments.PaymentsRepository
import com.application.multiflix.core.database.AppDatabase
import com.application.multiflix.core.datastore.UserPreferences
import com.application.multiflix.core.support.SupportRepository
import com.application.multiflix.playback.IntroDbRepository
import com.application.multiflix.data.live.LiveDirectoryRepository
import com.application.multiflix.data.live.LiveRepository
import com.application.multiflix.data.platform.PlatformCatalogRepository
import com.application.multiflix.data.platform.PlatformItemResolver
import com.application.multiflix.data.repository.DefaultContentRepository
import com.application.multiflix.data.repository.DefaultLibraryRepository
import com.application.multiflix.data.repository.DefaultSourceRepository
import com.application.multiflix.data.source.JsonCodec
import com.application.multiflix.data.source.MultiFlixSource
import com.application.multiflix.data.source.RemoteConfigFetcher
import com.application.multiflix.data.source.SourceHealthChecker
import com.application.multiflix.data.watchnext.WatchNextPublisher
import com.application.multiflix.domain.model.SourceConfig
import com.application.multiflix.domain.repository.ContentRepository
import com.application.multiflix.domain.repository.LibraryRepository
import com.application.multiflix.domain.repository.SourceRepository
import com.application.multiflix.playback.PlaybackResolver
import com.application.multiflix.playback.UpNextResolver
import com.application.multiflix.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Lightweight manual dependency injection. A single application graph is small enough
 * that Hilt's annotation processing would add build cost without a benefit here.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clock: () -> Long = System::currentTimeMillis

    /** Process start time; used to force a home refresh when the app is opened. */
    val processStartedAtMs: Long = clock()

    private val _refreshSignals = MutableStateFlow(0L)

    /**
     * Signals for "refresh quietly now" (app came back to the foreground, active tab chosen
     * again). Screens listen and update their content in the background when it is stale.
     */
    val refreshSignals: StateFlow<Long> = _refreshSignals.asStateFlow()

    fun signalRefresh() {
        _refreshSignals.value += 1
    }

    /**
     * Set by the in-app player while an embed stream is on screen. The Activity sends D-pad
     * key events here first so they reach the Compose player and never the provider WebView.
     */
    @Volatile
    var playerDpadKeyHandler: ((android.view.KeyEvent) -> Boolean)? = null

    val database: AppDatabase = AppDatabase.get(appContext)
    val preferences = UserPreferences(appContext)

    private val httpCache = Cache(File(appContext.cacheDir, "http_cache"), 30L * 1024 * 1024)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .dispatcher(Dispatcher().apply {
            maxRequests = 6
            maxRequestsPerHost = 2
        })
        .cache(httpCache)
        .build()

    /** Dev auth, 24h trial and entitlement (Supabase). */
    val authRepository: AuthRepository = AuthRepository(appContext, httpClient, applicationScope)

    /** Incremented when any screen asks to open the DEV payment flow overlay. */
    val paymentFlowRequest = MutableStateFlow(0L)

    fun openPaymentFlow() {
        paymentFlowRequest.value += 1
    }

    /** DEV payments (crypto direct + Stripe hosted checkout). */
    val paymentsRepository: PaymentsRepository = PaymentsRepository(
        httpClient = httpClient,
        tokenProvider = { authRepository.freshAccessToken() }
    )

    /** Settings Request Support and Send Feedback (Supabase). */
    val supportRepository: SupportRepository = SupportRepository(httpClient = httpClient)

    /** Dev-only automatic Skip Intro lookup (public IntroDB metadata). */
    val introDbRepository: IntroDbRepository = IntroDbRepository(httpClient)

    val healthChecker = SourceHealthChecker(httpClient, clock = clock)
    private val remoteConfigFetcher = RemoteConfigFetcher(httpClient)

    val sourceRepository: SourceRepository = DefaultSourceRepository(
        prefs = preferences,
        healthChecker = healthChecker,
        remoteConfigFetcher = remoteConfigFetcher,
        scope = applicationScope,
        clock = clock
    )

    val libraryRepository: LibraryRepository = DefaultLibraryRepository(
        watchlistDao = database.watchlistDao(),
        recentDao = database.recentDao(),
        clock = clock
    )

    val contentRepository: ContentRepository = DefaultContentRepository(
        sourceRepository = sourceRepository,
        cacheDao = database.cacheDao(),
        clock = clock,
        sourceFactory = { profile -> createSource(profile) }
    )

    val playbackResolver = PlaybackResolver(contentRepository)

    /** Streaming-service filter catalogs (bundled index of the public platform pages). */
    val platformCatalog = PlatformCatalogRepository(appContext.assets)
    val platformItemResolver = PlatformItemResolver(contentRepository)

    /** Next episode / "Mais assistidos" suggestion used by the 5-second autoplay countdown. */
    val upNextResolver = UpNextResolver(contentRepository, playbackResolver)

    /** In-app update from the public GitHub releases (pagamim/multiflix-tv). */
    val appUpdater = AppUpdater(appContext, httpClient, applicationScope)

    /** Public IPTV playlist and EPG guide for "TV em Directo". */
    val liveRepository = LiveRepository(appContext, httpClient, applicationScope)

    /** Public directory for the Brazil and sports Live TV sections (cached with offline fallback). */
    val liveDirectoryRepository = LiveDirectoryRepository(
        dir = File(appContext.filesDir, "live_directory").apply { mkdirs() },
        httpClient = httpClient
    )

    /** Publishes recently opened titles to the Android TV Watch Next row (best effort). */
    val watchNextPublisher = WatchNextPublisher(appContext)

    private val _watchNextOpenItemId = MutableStateFlow<String?>(null)

    /** Item id received from a Watch Next tile tap; consumed by the root UI. */
    val watchNextOpenItemId: StateFlow<String?> = _watchNextOpenItemId.asStateFlow()

    fun openFromWatchNext(itemId: String) {
        _watchNextOpenItemId.value = itemId
    }

    fun consumeWatchNextOpen() {
        _watchNextOpenItemId.value = null
    }

    private fun createSource(profile: SourceConfig): MultiFlixSource {
        val timeout = profile.requestTimeoutSeconds.toLong().coerceIn(5, 60)
        val client = httpClient.newBuilder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout + 5, TimeUnit.SECONDS)
            .callTimeout(timeout + 10, TimeUnit.SECONDS)
            .build()
        val profileId = profile.id
        return MultiFlixSource(
            baseUrlString = profile.baseUrl,
            client = client,
            healthChecker = healthChecker,
            identityMarkers = profile.identityMarkers,
            onBaseUrlMigrated = { newUrl ->
                // Save the new source address silently; the app keeps working with no notice.
                applicationScope.launch {
                    runCatching { sourceRepository.autoMigrateBaseUrl(profileId, newUrl) }
                }
            }
        )
    }

    @Suppress("unused")
    private val json = JsonCodec.json

    val exportDirectory: File?
        get() = appContext.getExternalFilesDir(null)
}
