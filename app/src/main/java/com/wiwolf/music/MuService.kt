package com.wiwolf.music

import android.app.Activity
import android.app.Service
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.media.session.MediaSession
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.preference.PreferenceManager
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import kotlin.random.Random

class MuService : Service(),
    MediaPlayer.OnPreparedListener,
    MediaPlayer.OnErrorListener,
    MediaPlayer.OnCompletionListener {

    lateinit var mediaPlayer: MediaPlayer

    val songs: MutableList<ContentValues> = mutableListOf()
    val mHandler: Handler = Handler(Looper.getMainLooper())

    @Volatile
    var isPlayerReady = false

    val sp by lazy { PreferenceManager.getDefaultSharedPreferences(this) }

    var runningActivity: MusicActivity? = null

    var songPosition = -1

    private val musicBinder: IBinder = MuBin(this)

    val med by lazy {
        MediaSession(this, "Music").apply {
            isActive = true
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
        }
    }

    val onPlayListeners = mutableMapOf<String,()->Unit>()

    override fun onBind(intent: Intent?): IBinder = musicBinder

    override fun onRebind(intent: Intent?) {
        super.onRebind(intent)
    }

    override fun onUnbind(intent: Intent?): Boolean = true

    override fun onDestroy() {
        isPlayerReady = false
        try {
            if (mediaPlayer.isPlaying) {
                mediaPlayer.stop()
            }
        } catch (e: IllegalStateException) {
            Log.w("MUSIC SERVICE", "MediaPlayer stop ignored in onDestroy", e)
        } finally {
            mediaPlayer.release()
        }
        med.release()
        super.onDestroy()
    }

    override fun onCreate() {
        super.onCreate()
        songPosition = -1
        mediaPlayer = MediaPlayer()
        initMusicPlayer()
    }

    val currentItem: ContentValues
        get() = songs[songPosition]

    @Synchronized
    fun setList(theSongs: MutableList<ContentValues>) {
        songs.clear()
        songs.addAll(theSongs)
    }

    override fun onPrepared(mp: MediaPlayer?) {
        isPlayerReady = true
        try {
            mp?.start()
            // Apply default playback params only after start() to avoid codec issues on some devices
            mp?.playbackParams = PlaybackParams().allowDefaults().setPitch(1F).setSpeed(1F)
        } catch (e: Exception) {
            Log.e("MUSIC SERVICE", "Error starting prepared player", e)
        }
        onPlayListeners.forEach {
            it.value()
        }
    }


    override fun onError(mp: MediaPlayer?, what: Int, extra: Int): Boolean {
        isPlayerReady = false
        val reason = when (what) {
            MediaPlayer.MEDIA_ERROR_SERVER_DIED -> "Server died"
            MediaPlayer.MEDIA_ERROR_UNKNOWN -> "Unknown error"
            else -> "Error ($what)"
        }
        val detail = when (extra) {
            MediaPlayer.MEDIA_ERROR_IO -> "File issue"
            MediaPlayer.MEDIA_ERROR_MALFORMED -> "Spec issue"
            MediaPlayer.MEDIA_ERROR_UNSUPPORTED -> "Unsupported format"
            MediaPlayer.MEDIA_ERROR_TIMED_OUT -> "Delay issue"
            else -> "Code ($extra)"
        }
        Log.e("MUSIC SERVICE", "onError: $reason / $detail")
        mHandler.post {
            Toast.makeText(this, "Playback failed: $reason\n$detail", Toast.LENGTH_LONG).show()
        }
        mp?.reset()
        return true
    }

    override fun onCompletion(mp: MediaPlayer?) {
        val aftersong = sp.getString("aftersong", "no")
        if(aftersong == "next"){
            if (songPosition < songs.size - 1) {
                songPosition += 1
                playSong()
            }
        }else if(aftersong == "loop"){
            playSong()
        }else if(aftersong == "nextshuf"){
            if(songs.size > 1){
                songPosition = Random.nextInt(songs.size - 1)
                playSong()
            }//else do nothing
        }
    }

    @Synchronized
    fun playSong() {
        if (songPosition !in songs.indices) {
            Log.w("MUSIC SERVICE", "Invalid songPosition: $songPosition (size=${songs.size})")
            return
        }

        val playSong = songs[songPosition]
        val currentSongId: Long = playSong.getAsLong(MediaStore.Audio.Media._ID) ?: return
        val trackUri = ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            currentSongId
        )

        isPlayerReady = false

        try {
            mediaPlayer.reset()
            initMusicPlayer()
            mediaPlayer.setDataSource(applicationContext, trackUri)
            mediaPlayer.prepareAsync()
        } catch (e: Exception) {
            Log.e("MUSIC SERVICE", "Error preparing song $trackUri", e)
            isPlayerReady = false
        }
    }

    var isShow = false

    fun setSong(songIndex: Int) {
        songPosition = songIndex
    }

    private fun initMusicPlayer() {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
        mediaPlayer.setAudioAttributes(audioAttributes)
        mediaPlayer.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
        mediaPlayer.setOnPreparedListener(this)
        mediaPlayer.setOnCompletionListener(this)
        mediaPlayer.setOnErrorListener(this)
    }
}