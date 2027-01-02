package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Long work started from Settings (card pictures, Back up now, restore, loading a CSV) runs here, for the life of the
 * app, not of the Settings page: leaving Settings used to cancel it halfway (sweep 2026-11-09, finding 32). Its
 * results come back as messages that the app frame shows in its snackbar, wherever the person is by then.
 */
@Singleton
class SettingsWork @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _messages = Channel<String>(Channel.BUFFERED)

    /** Messages to show once, in order; kept until the app frame takes them. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun launch(block: suspend () -> Unit): Job = scope.launch { block() }

    fun say(text: String) {
        _messages.trySend(text)
    }

    private val _cardProgress = MutableStateFlow<Pair<Int, Int>?>(null)

    /** Card pictures being downloaded: done and total, or null when idle. */
    val cardProgress: StateFlow<Pair<Int, Int>?> = _cardProgress.asStateFlow()

    private val _cardRegion = MutableStateFlow<String?>(null)

    /** The prefecture whose card pictures are downloading (#321), or null for every card or when idle. */
    val cardRegion: StateFlow<String?> = _cardRegion.asStateFlow()

    /**
     * Starts the card picture download unless one is already running; [onDone] gets what came of it. [region] names
     * the prefecture when only its cards are fetched, so only its row in Catalogue shows how far.
     */
    fun downloadCards(
        download: suspend (onProgress: (Int, Int) -> Unit) -> io.github.thisisartman.collectibles.photo.CardPictures.Result,
        region: String? = null,
        onDone: (io.github.thisisartman.collectibles.photo.CardPictures.Result) -> Unit,
    ) {
        if (_cardProgress.value != null) return
        _cardProgress.value = 0 to 0
        _cardRegion.value = region
        // Background downloads (0.8.5): kept going with Meguri closed
        if (io.github.thisisartman.collectibles.data.BackgroundDownloads.on(context)) io.github.thisisartman.collectibles.data.DownloadsWorker.enqueue(context)
        launch {
            try {
                onDone(download { d, t -> _cardProgress.value = d to t })
            } finally {
                _cardProgress.value = null
                _cardRegion.value = null
            }
        }
    }

    companion object {
        /**
         * What to say when a card picture download ends: nothing was missing, or how many came and how many could not
         * be downloaded (a network failure counts too: the S23 run's "2 not found" came down on the next tap).
         */
        fun cardsDoneMessage(r: io.github.thisisartman.collectibles.photo.CardPictures.Result): Int = when {
            r.downloaded == 0 && r.failed == 0 && r.notOnSite == 0 -> R.string.cards_all_here
            r.failed > 0 -> R.string.cards_done
            // Cards the site has no picture of yet are not a failure to try again (#160)
            else -> R.string.cards_done_ok
        }

        /**
         * About how much [toFetch] more card pictures take (#300, asked before a download as Regions does): the
         * pictures already here, [haveCount] of them in [haveBytes], give the average. Null with none here yet, so the
         * question gives only the count rather than a made-up size.
         */
        fun cardsEstimateBytes(haveCount: Int, haveBytes: Long, toFetch: Int): Long? =
            if (haveCount <= 0 || haveBytes <= 0 || toFetch <= 0) null else haveBytes / haveCount * toFetch
    }
}
