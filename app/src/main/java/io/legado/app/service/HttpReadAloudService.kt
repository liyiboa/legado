package io.legado.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.Downloader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import io.legado.app.App
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.data.entities.HttpTTS
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.config.AppConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.exoplayer.InputStreamDataSource
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.tts.HttpTtsAnalyzeUrlFactory
import io.legado.app.help.tts.HttpTtsCacheDirProvider
import io.legado.app.help.tts.HttpTtsDownloadCallback
import io.legado.app.help.tts.HttpTtsDownloadScheduler
import io.legado.app.help.tts.HttpTtsFileInfo
import io.legado.app.help.tts.ReadAloudQueue
import io.legado.app.model.ReadAloud
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.book.read.page.entities.getNeedReadAloud
import io.legado.app.ui.book.read.page.entities.title
import io.legado.app.utils.FileUtils
import io.legado.app.utils.servicePendingIntent
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * 在线朗读
 */
@SuppressLint("UnsafeOptInUsageError")
class HttpReadAloudService : BaseReadAloudService(),
    Player.Listener {
    private val exoPlayer: ExoPlayer by lazy {
        ExoPlayer.Builder(this).setLoadControl(
            DefaultLoadControl.Builder().setBufferDurationsMs(
                1800_000_000,
                1800_000_000,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_MS,
                DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS
            ).build()
        ).build()
    }
    private val ttsFolderPath: String by lazy {
        cacheDir.absolutePath + File.separator + "httpTTS" + File.separator
    }
    private val cache by lazy {
        SimpleCache(
            File(cacheDir, "httpTTS_cache"),
            LeastRecentlyUsedCacheEvictor(128 * 1024 * 1024),
            StandaloneDatabaseProvider(App.instance)
        )
    }
    private val cacheDataSinkFactory by lazy {
        CacheDataSink.Factory()
            .setCache(cache)
    }
    private val loadErrorHandlingPolicy by lazy {
        CustomLoadErrorHandlingPolicy()
    }

    // 下载调度核心（commonMain 下沉），注入缓存目录 Provider + AnalyzeUrl 工厂
    private val ttsCacheDirProvider by lazy { HttpTtsCacheDirProviderImpl() }
    private val analyzeUrlFactory by lazy {
        HttpTtsAnalyzeUrlFactory { url, source, readTimeout, coroutineContext, variables ->
            AnalyzeUrl(
                url,
                source = source,
                readTimeout = readTimeout,
                coroutineContext = coroutineContext,
                variables = variables,
            )
        }
    }
    private val downloadScheduler by lazy {
        HttpTtsDownloadScheduler(ttsCacheDirProvider, analyzeUrlFactory).also {
            it.speechRate = speechRate
        }
    }

    private var speechRate: Int = AppConfig.speechRatePlay + 5
    private var downloadTask: Coroutine<*>? = null
    private var batchJob: Coroutine<*>? = null
    @Volatile
    private var batchGeneration = 0L
    private var playIndexJob: Job? = null
    private var playErrorNo = 0
    private val downloadTaskActiveLock = Mutex()
    private val loadingState = MutableStateFlow(false)

    override fun onCreate() {
        super.onCreate()
        exoPlayer.addListener(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        batchGeneration++
        batchJob?.cancel()
        downloadTask?.cancel()
        exoPlayer.release()
        cache.release()
        Coroutine.async {
            downloadScheduler.removeCacheFile(textChapter?.title)
        }
    }

    override fun play() {
        pageChanged = false
        val chapterIndex = readAloudController.chapterIndex.value
        val paragraphIndex = readAloudController.paragraphIndex.value
        val expectedKey = mediaKey(chapterIndex, paragraphIndex)
        val currentMedia = exoPlayer.currentMediaItem
        val playbackState = exoPlayer.playbackState
        // 预取列表已自动切到下一段: controller 随后回调 play(), 此时不要 stop/重建,
        // 直接沿用已经在播的媒体项, 消除段间空档
        if (currentMedia?.mediaId == expectedKey &&
            playbackState != Player.STATE_IDLE &&
            playbackState != Player.STATE_ENDED
        ) {
            if (!requestFocus()) return
            super.play()
            if (!exoPlayer.isPlaying && !pause) exoPlayer.play()
            upPlayPos()
            return
        }
        if (!requestFocus()) return
        if (currentPlaybackText.isEmpty()) {
            AppLog.putDebug("朗读列表为空")
            readBook?.readAloud()
        } else {
            super.play()
            startBatchPlayback(chapterIndex, paragraphIndex)
        }
    }

    override fun playStop() {
        batchGeneration++
        batchJob?.cancel()
        batchJob = null
        exoPlayer.stop()
        playIndexJob?.cancel()
    }

    private fun mediaKey(chapterIndex: Int, paragraphIndex: Int): String =
        "$chapterIndex:$paragraphIndex"

    /**
     * 在线 TTS 批量预取播放:
     * 从当前段起把本章后续可朗读段按顺序准备成连续的 ExoPlayer 播放列表 ——
     * 当前段播放期间后台持续下载/追加下一段, 段末由 ExoPlayer 自动无缝切到下一项,
     * 不再等 controller 每段回调后重新 stop/下载/准备。
     */
    private fun startBatchPlayback(chapterIndex: Int, paragraphIndex: Int) {
        val httpTts = ReadAloud.httpTTS ?: run {
            AppLog.put("朗读下载出错\ntts is null")
            pauseReadAloud()
            return
        }
        val generation = ++batchGeneration
        batchJob?.cancel()
        batchJob = null
        playIndexJob?.cancel()
        exoPlayer.stop()
        exoPlayer.clearMediaItems()

        val snapshot = readAloudController.playbackQueue.snapshot
        val contentList = snapshot.contentList
        val items = ArrayList<Pair<Int, String>>()
        if (paragraphIndex in contentList.indices) {
            val currentText = currentPlaybackText.ifEmpty {
                val raw = contentList[paragraphIndex]
                raw.substring(snapshot.paragraphStartPos.coerceIn(0, raw.length))
            }
            items += paragraphIndex to currentText
            for (i in paragraphIndex + 1 until contentList.size) {
                val text = contentList[i]
                if (text.matches(AppPattern.notReadAloudRegex)) continue
                items += i to text
            }
        }
        if (items.isEmpty()) return

        val chapterTitle = textChapter?.title
        val ttsUrl = httpTts.url
        val streamMode = AppConfig.streamReadAloudAudio
        batchJob = execute {
            downloadTaskActiveLock.withLock {
                ensureActive()
                items.forEachIndexed { order, (idx, rawText) ->
                    ensureActive()
                    if (generation != batchGeneration) return@withLock
                    val key = mediaKey(chapterIndex, idx)
                    val fileName = downloadScheduler.md5SpeakFileName(rawText, chapterTitle, ttsUrl)
                    val speakText = rawText.replace(AppPattern.notReadAloudRegex, "")
                    val isCurrent = order == 0
                    val hasCache = downloadScheduler.hasSpeakFile(fileName)
                    if (isCurrent && streamMode && !hasCache && speakText.isNotEmpty()) {
                        // 当前段走流式, 第一段立刻起播; 后续段继续预下载后追加
                        val factory = createDataSourceFactory(httpTts, speakText)
                        lifecycleScope.launch(Main) {
                            if (generation != batchGeneration) return@launch
                            exoPlayer.addMediaSource(
                                createStreamingMediaSource(factory, fileName, key)
                            )
                        }
                        return@forEachIndexed
                    }
                    try {
                        if (speakText.isEmpty()) {
                            AppLog.put("阅读段落内容为空，使用无声音频代替。\n朗读文本：$rawText")
                            downloadScheduler.createSilentSound(fileName)
                        } else if (!hasCache) {
                            val input = downloadScheduler.getSpeakStream(
                                httpTts, speakText, currentCoroutineContext()
                            )
                            if (input != null) {
                                downloadScheduler.createSpeakFile(fileName, input)
                            } else {
                                downloadScheduler.createSilentSound(fileName)
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        AppLog.put("朗读下载出错\n${e.localizedMessage}", e, true)
                        if (isCurrent) {
                            lifecycleScope.launch(Main) {
                                if (generation == batchGeneration) pauseReadAloud()
                            }
                        }
                        return@withLock
                    }
                    if (generation != batchGeneration) return@withLock
                    val file = File(downloadScheduler.getSpeakFilePath(fileName))
                    lifecycleScope.launch(Main) {
                        if (generation != batchGeneration) return@launch
                        val mediaItem = MediaItem.Builder()
                            .setUri(Uri.fromFile(file))
                            .setMediaId(key)
                            .build()
                        exoPlayer.addMediaItem(mediaItem)
                    }
                }
            }
        }.onError {
            AppLog.put("朗读下载出错\n${it.localizedMessage}", it, true)
        }
    }

    private fun createStreamingMediaSource(
        factory: DataSource.Factory,
        uri: String,
        mediaId: String,
    ): MediaSource {
        val item = MediaItem.Builder().setUri(uri).setMediaId(mediaId).build()
        return DefaultMediaSourceFactory(this)
            .setDataSourceFactory(factory)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            .createMediaSource(item)
    }

    private fun updateNextPos(token: Long) {
        readAloudController.paragraphCompleted(token)
    }

    private fun downloadAndPlayAudios() {
        downloadTask?.cancel()
        downloadTask = execute {
            downloadTaskActiveLock.withLock {
                ensureActive()
                val httpTts = ReadAloud.httpTTS ?: throw NoStackTraceException("tts is null")
                val preDownloadContents = readBook?.nextTextChapter?.value?.let {
                    ReadAloudQueue.splitParagraphsSequence(
                        it.getNeedReadAloud(0, readAloudByPage, 0, 1)
                    )
                }
                downloadScheduler.downloadAndPlayAudios(
                    httpTts = httpTts,
                    contentList = listOf(currentPlaybackText),
                    nowSpeak = 0,
                    paragraphStartPos = 0,
                    chapterTitle = textChapter?.title,
                    ttsUrl = ReadAloud.httpTTS?.url,
                    callback = downloadCallback(currentPlaybackToken),
                    coroutineContext = currentCoroutineContext(),
                    preDownloadContents = preDownloadContents,
                )
            }
        }.onError {
            AppLog.put("朗读下载出错\n${it.localizedMessage}", it, true)
        }
    }

    private fun downloadAndPlayAudiosStream() {
        exoPlayer.clearMediaItems()
        downloadTask?.cancel()
        downloadTask = execute {
            val scope = this
            downloadTaskActiveLock.withLock {
                ensureActive()
                val httpTts = ReadAloud.httpTTS ?: throw NoStackTraceException("tts is null")
                val downloaderChannel = Channel<Downloader>()
                launch {
                    for (downloader in downloaderChannel) {
                        downloader.download(null)
                    }
                }
                listOf(currentPlaybackText).forEach { text ->
                    ensureActive()
                    val speakText = text.replace(AppPattern.notReadAloudRegex, "")
                    if (speakText.isEmpty()) {
                        AppLog.put("阅读段落内容为空，使用无声音频代替。\n朗读文本：$text")
                    }
                    val fileName = downloadScheduler.md5SpeakFileName(
                        text, textChapter?.title, ReadAloud.httpTTS?.url
                    )
                    val dataSourceFactory = createDataSourceFactory(httpTts, speakText)
                    val mediaSource =
                        createMediaSource(dataSourceFactory, fileName, currentPlaybackToken)
                    scope.launch(Main) {
                        if (mediaSource.mediaItem.mediaId == currentPlaybackToken.toString()) {
                            exoPlayer.addMediaSource(mediaSource)
                        }
                    }
                }
                preDownloadAudiosStream(httpTts, downloaderChannel)
            }
        }.onError {
            AppLog.put("朗读下载出错\n${it.localizedMessage}", it, true)
        }
    }

    @OptIn(FlowPreview::class)
    private suspend fun preDownloadAudiosStream(
        httpTts: HttpTTS,
        downloaderChannel: Channel<Downloader>
    ) {
        val textChapter = readBook?.nextTextChapter?.value ?: return
        val contentList = ReadAloudQueue
            .splitParagraphsSequence(textChapter.getNeedReadAloud(0, readAloudByPage, 0, 1))
            .toList()
        val flow = loadingState.debounce(1.seconds)
        contentList.forEach { content ->
            currentCoroutineContext().ensureActive()
            val fileName = downloadScheduler.md5SpeakFileName(
                content, this.textChapter?.title, ReadAloud.httpTTS?.url
            )
            val speakText = content.replace(AppPattern.notReadAloudRegex, "")
            val dataSourceFactory = createDataSourceFactory(httpTts, speakText)
            val downloader = createDownloader(dataSourceFactory, fileName)
            downloaderChannel.send(downloader)
            flow.first { !it }
        }
    }

    private fun createDataSourceFactory(
        httpTts: HttpTTS,
        speakText: String
    ): CacheDataSource.Factory {
        val upstreamFactory = DataSource.Factory {
            InputStreamDataSource {
                if (speakText.isEmpty()) {
                    null
                } else {
                    kotlin.runCatching {
                        runBlocking(lifecycleScope.coroutineContext[Job]!!) {
                            downloadScheduler.getSpeakStream(httpTts, speakText, currentCoroutineContext())
                        }
                    }.onFailure {
                        when (it) {
                            is InterruptedException,
                            is CancellationException -> Unit

                            else -> pauseReadAloud()
                        }
                    }.getOrThrow()
                } ?: resources.openRawResource(R.raw.silent_sound)
            }
        }
        val factory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(cacheDataSinkFactory)
        return factory
    }

    private fun createDownloader(factory: CacheDataSource.Factory, fileName: String): Downloader {
        val uri = fileName.toUri()
        val request = DownloadRequest.Builder(fileName, uri).build()
        return DefaultDownloaderFactory(factory, okHttpClient.dispatcher.executorService)
            .createDownloader(request)
    }

    private fun createMediaSource(
        factory: DataSource.Factory,
        fileName: String,
        playbackToken: Long,
    ): MediaSource {
        val item = MediaItem.Builder()
            .setUri(fileName)
            .setMediaId(playbackToken.toString())
            .build()
        return DefaultMediaSourceFactory(this)
            .setDataSourceFactory(factory)
            .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
            .createMediaSource(item)
    }


    private fun upPlayPos() {
        playIndexJob?.cancel()
        textChapter ?: return
        playIndexJob = lifecycleScope.launch {
            // 一次取快照: 本协程按当前段时长逐字上报, 逐次重读队列会跨段/跨章取到混合值
            val playback = readAloudController.playbackQueue.snapshot
            val speakTextLength = playback.currentParagraph()?.length ?: 0
            if (speakTextLength <= 0) {
                return@launch
            }
            val token = currentPlaybackToken
            // 预取列表自动切段时下一项可能还没探明时长, 短暂等待而不是直接放弃进度上报
            var retry = 0
            while (exoPlayer.duration <= 0 && retry++ < 20) {
                if (token != currentPlaybackToken) return@launch
                delay(50)
            }
            if (exoPlayer.duration <= 0) {
                return@launch
            }
            val sleep = exoPlayer.duration / speakTextLength
            val start = speakTextLength * exoPlayer.currentPosition / exoPlayer.duration
            for (i in start..speakTextLength.toLong()) {
                if (token != currentPlaybackToken) return@launch
                // 播放器无字级回调, 按已播时长折算段内偏移; 位置合成与发布只在共享层做一份
                readAloudController.reportEngineRangeStart(token, i.toInt())
                delay(sleep)
            }
        }
    }

    /**
     * 更新朗读速度
     */
    override fun upSpeechRate(reset: Boolean) {
        speechRate = AppConfig.speechRatePlay + 5
        downloadScheduler.speechRate = speechRate
        if (readAloudController.state.value == ReadAloudControllerShared.ReadAloudState.PLAYING &&
            currentPlaybackText.isNotEmpty()
        ) {
            // 语速变了缓存文件名(含语速哈希)也变了: 从当前段重建预取播放列表
            startBatchPlayback(
                readAloudController.chapterIndex.value,
                readAloudController.paragraphIndex.value,
            )
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        super.onPlaybackStateChanged(playbackState)
        when (playbackState) {
            Player.STATE_IDLE -> {
                // 空闲
            }

            Player.STATE_BUFFERING -> {
                // 缓冲中
            }

            Player.STATE_READY -> {
                // 准备好
                if (pause) return
                exoPlayer.play()
                upPlayPos()
            }

            Player.STATE_ENDED -> {
                // 整个预取列表播完: 由 controller 推进到下一段/下一章并重建列表;
                // 段间切换走 onMediaItemTransition(AUTO), 不经过这里
                val token = currentPlaybackToken
                playErrorNo = 0
                updateNextPos(token)
            }
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        when (reason) {
            Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED -> {
                if (!timeline.isEmpty && exoPlayer.playbackState == Player.STATE_IDLE) {
                    exoPlayer.prepare()
                }
            }

            else -> {}
        }
    }

    override fun onIsLoadingChanged(isLoading: Boolean) {
        loadingState.value = isLoading
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            playErrorNo = 0
            // 预取列表自动切到下一段: 用当前 controller 令牌推进一段,
            // 随后 play() 命中当前媒体项而不再 stop/重建, 实现无缝衔接
            updateNextPos(currentPlaybackToken)
            upPlayPos()
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)
        AppLog.put(
            "朗读错误\n${readAloudController.playbackQueue.snapshot.currentParagraph().orEmpty()}",
            error
        )
        deleteCurrentSpeakFile()
        playErrorNo++
        if (playErrorNo >= 5) {
            toastOnUi("朗读连续5次错误, 最后一次错误代码(${error.localizedMessage})")
            AppLog.put("朗读连续5次错误, 最后一次错误代码(${error.localizedMessage})", error)
            pauseReadAloud()
        } else {
            // 跳过出错段: 交给 controller 推进到下一段并重建/命中预取列表
            updateNextPos(currentPlaybackToken)
        }
    }

    private fun deleteCurrentSpeakFile() {
        if (AppConfig.streamReadAloudAudio) {
            return
        }
        val mediaItem = exoPlayer.currentMediaItem ?: return
        val filePath = mediaItem.localConfiguration!!.uri.path!!
        File(filePath).delete()
    }

    override fun aloudServicePendingIntent(actionStr: String): PendingIntent? {
        return servicePendingIntent<HttpReadAloudService>(actionStr)
    }

    // ExoPlayer 桥接回调: 调度器通过本回调通知播放器加入/清空媒体项
    private fun downloadCallback(playbackToken: Long) = object : HttpTtsDownloadCallback {
        override fun onClearMediaItems() {
            // 调度器在 IO 线程回调, ExoPlayer 只能主线程操作 (同 onSpeakFileReady)
            lifecycleScope.launch(Main) {
                if (playbackToken == currentPlaybackToken) exoPlayer.clearMediaItems()
            }
        }

        override fun onSpeakFileReady(fileName: String, filePath: String) {
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(File(filePath)))
                .setMediaId(playbackToken.toString())
                .build()
            lifecycleScope.launch(Main) {
                if (playbackToken == currentPlaybackToken) exoPlayer.addMediaItem(mediaItem)
            }
        }

        override fun onPauseReadAloud() {
            pauseReadAloud()
        }
    }

    // HttpTtsCacheDirProvider 实现: 桥接 Android cacheDir + java.io.File 操作
    private inner class HttpTtsCacheDirProviderImpl : HttpTtsCacheDirProvider {
        override fun ttsCacheDir(): String = ttsFolderPath

        override fun currentTimeMillis(): Long = System.currentTimeMillis()

        override fun exist(path: String): Boolean = FileUtils.exist(path)

        override fun listDirsAndFiles(dirPath: String): List<HttpTtsFileInfo>? =
            FileUtils.listDirsAndFiles(dirPath)?.map {
                HttpTtsFileInfo(it.name, it.length(), it.lastModified())
            }

        override fun delete(path: String): Boolean = FileUtils.delete(path)

        override fun silentSoundBytes(): ByteArray =
            resources.openRawResource(R.raw.silent_sound).readBytes()
    }

    class CustomLoadErrorHandlingPolicy : DefaultLoadErrorHandlingPolicy(0) {
        override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
            return C.TIME_UNSET
        }
    }

}
