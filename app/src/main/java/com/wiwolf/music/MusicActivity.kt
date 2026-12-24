package com.wiwolf.music

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.database.DatabaseUtils
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.MediaMetadataRetriever
import android.media.PlaybackParams
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.ViewManager
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.AnticipateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.AbsListView
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ListView
import android.widget.SearchView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewAnimator
import io.noties.markwon.Markwon
import io.noties.markwon.core.CorePlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import java.util.Random
import java.util.concurrent.TimeUnit
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu


class MusicActivity : Activity() {
    private lateinit var listview : ListView
    private var items = mutableListOf<ContentValues>()
    private val array by lazy{ArrayAdapter(this, R.layout.playlist_item, mutableListOf<String>())}
    private var musicService: MuService? = null
    private var playIntent: Intent? = null
    private var musicBound = false

    private val paused: Boolean get() = musicService?.mediaPlayer?.isPlaying?.not()?:true
    private val select get() = musicService?.songPosition ?:-1
    override fun onResume() {
        super.onResume()

    }
    private val prefs by lazy { getSharedPreferences("music_prefs", MODE_PRIVATE) }
    private val KEY_EXCLUDED_DIRS = "excluded_dirs"

    private fun getExcludedDirs(): MutableSet<String> {
        return prefs.getStringSet(KEY_EXCLUDED_DIRS, emptySet())?.toMutableSet() ?: mutableSetOf()
    }

    override fun onPause() {
        super.onPause();
    }
    private val uiHandler = Handler(Looper.getMainLooper())

    private val musicConnection: ServiceConnection = object : ServiceConnection {

        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            val binder = service as MuBin
            musicService = binder.getService
            Log.d("DUP", "onServiceConnected svc.songs = ${musicService?.songs?.size}, items = ${items.size}")
            musicService?.runningActivity = this@MusicActivity

            val svc = musicService ?: return

            if (svc.songs.isEmpty()) {
                // Launch pertama: Service belum punya list, baru lakukan query
                showSong()
            } else {
                // Rotate: langsung pakai list dari Service tanpa query ulang
                items.clear()
                items.addAll(svc.songs)
                array.clear()
                array.addAll(svc.songs.map {
                    it.getAsString(MediaStore.Audio.Media.TITLE).orEmpty()
                })
                val pos = svc.songPosition
                if (pos in 0 until array.count) {
                    listview.setItemChecked(pos, true)
                    listview.post { listview.setSelection(pos) }
                }
            }
            svc.onPlayListeners["fabSong"] = {
                val pos = musicService?.songPosition ?: -1
                pplay.visibility = if (pos != -1) View.VISIBLE else View.GONE
                listview.setItemChecked(pos, true)
                listview.post { listview.setSelection(pos) }

            }
            musicBound = true
        }

        override fun onServiceDisconnected(name: ComponentName) {
            musicBound = false
        }

    }
    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        MenuInflater(this).inflate(R.menu.main_menu, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_M) {
            if(event?.isAltPressed == true){
                closeOptionsMenu()
                invalidateOptionsMenu()
                openOptionsMenu()
            }
            return true
        }
        return super.onKeyShortcut(keyCode, event)
    }
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>,
        menu: Menu?,
        deviceId: Int
    ) {
        if (menu == null) {
            return
        }
        var group: KeyboardShortcutGroup? = null
        val menuSize = menu.size()
        for (i in 0 until menuSize) {
            val item = menu.getItem(i)
            val title = item.title
            val alphaShortcut = item.alphabeticShortcut
            val alphaModifiers = item.alphabeticModifiers
            if (title != null && alphaShortcut != Char.MIN_VALUE) {
                if (group == null) {
                    val resource = application.applicationInfo.labelRes
                    group = KeyboardShortcutGroup(if (resource != 0) getString(resource) else null)
                }
                group.addItem(
                    KeyboardShortcutInfo(title, alphaShortcut, alphaModifiers)
                )
            }
        }
        if (group != null) {
            group.addItem( KeyboardShortcutInfo("Open Menu", KeyEvent.KEYCODE_M, KeyEvent.META_CTRL_ON or KeyEvent.META_ALT_ON),)
            data.add(group)
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if(item.itemId == R.id.search){
            showDialog(2)
        }else if(item.itemId == R.id.settings){
            startActivityForResult(Intent(this, LeverControls::class.java),23)
        }else if(item.title == "Exit"){
            finish()
        }else if(item.title == "Shorcut Key"){
            requestShowKeyboardShortcuts()
        }else if(item.title == "Shuffle"){
            musicService?.songs?.size?.let {
                if(it > 1){
                    musicService?.setSong(kotlin.random.Random.nextInt(it-1))
                    musicService?.playSong()
                    musicService?.runningActivity = this
                    showDialog(1)
                }
            }
            if(musicService == null){
                Toast.makeText(this, "Your library is empty / only 1 song", Toast.LENGTH_LONG).show()
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 23 && resultCode == RESULT_OK) {
            if(data?.getStringExtra("goBackTo") == "refreshMusic"){
                // Refresh ulang daftar lagu karena folder pengecualian berubah
                showSong(forceRefresh = true)
            }
        }
    }
    val pplay get()= findViewById<ImageView>(R.id.miniPlayerContainer)
    @SuppressLint("MissingInflatedId")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_music_playlist)
        actionBar?.apply{
            elevation = 0F
        }
        listview = findViewById<ListView>(R.id.list)
        listview.choiceMode = AbsListView.CHOICE_MODE_SINGLE
        listview.setTextFilterEnabled(true);
        listview = findViewById(R.id.list);listview.adapter = array
        requestPermissions(
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.POST_NOTIFICATIONS
            ),10
        )
        //requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        listview.onItemClickListener = AdapterView.OnItemClickListener{_,a,position,_->
            val service = musicService ?: return@OnItemClickListener
            if (items.isNotEmpty() && service.songs.isEmpty()) {
                service.setList(items)
            }
            pplay.also {p->
                p.alpha = 0F;p.scaleY = 0.6F;p.scaleX = 0.6F
                p.visibility = View.VISIBLE
                p.postDelayed({
                    p.animate()
                        .setInterpolator(DecelerateInterpolator())
                        .scaleX(1F)
                        .scaleY(1F)
                        .alpha(1F)
                        .start()
                }, 500L)
            }

            // 1. Ambil judul lagu yang BENAR-BENAR diklik dari adapter (sudah ter-filter)
            val clickedTitle = array.getItem(position) ?: return@OnItemClickListener

            // 2. Cari index aslinya di dalam service.songs (atau items)
            val realPosition = service.songs.indexOfFirst {
                it.getAsString(MediaStore.Audio.Media.TITLE) == clickedTitle
            }

            if (realPosition != -1) {
                if (realPosition != select || !service.isPlayerReady) {
                    service.setSong(realPosition)
                    service.playSong()
                }
                service.runningActivity = this
                showDialog(1)
            }

        }
        var isPPlayHidden = false
        var lastYL = -1 //last scroll in list
        listview.setOnScrollListener(object : AbsListView.OnScrollListener{
            override fun onScroll(
                view: AbsListView?, firstVisibleItem: Int,
                visibleItemCount: Int, totalItemCount: Int) {

                if (totalItemCount == 0) return

                val child = view?.getChildAt(0) ?: return

                val currentY =
                    firstVisibleItem * child.height - child.top

                if (lastYL != -1) {
                    if (currentY > lastYL && !isPPlayHidden) {
                        pplay.animate()
                            .setInterpolator(AccelerateInterpolator())
                            .scaleX(0.6F)
                            .scaleY(0.6F)
                            .alpha(0F)
                            .start()

                        isPPlayHidden = true

                    } else if (currentY < lastYL && isPPlayHidden) {
                        pplay.animate()
                            .setInterpolator(DecelerateInterpolator())
                            .scaleX(1F)
                            .scaleY(1F)
                            .alpha(1F)
                            .start()

                        isPPlayHidden = false
                    }
                }
                lastYL = currentY
            }

            override fun onScrollStateChanged(p0: AbsListView?, p1: Int) {

            }
        })
        pplay.setOnClickListener {
            showDialog(1)
        }
        pplay.setOnCreateContextMenuListener { menu, view, info ->
            menu.add("⏯ Toggle Play/Pause").setOnMenuItemClickListener {
                if(paused){
                    musicService?.mediaPlayer?.start()
                }else{musicService?.mediaPlayer?.pause()}
                true
            }
            menu.add("⏹ Stop").setOnMenuItemClickListener {
                1f.let {i->pplay.let{p->
                    p.alpha=i;p.scaleY-i;p.scaleX=i
                    p.visibility = View.VISIBLE
                }}

                pplay.animate()
                    .withEndAction {
                        pplay.visibility = View.GONE
                    }
                    .setInterpolator(AccelerateInterpolator())
                    .scaleX(0.6F)
                    .scaleY(0.6F)
                    .alpha(0F)
                    .start()
                musicService?.mediaPlayer?.reset()
                removeDialog(1)
                musicService?.songPosition = -1
                true
            }
        }

    }
    fun saveDataForRecreate(b:Bundle){
        if(musicService?.songs.isNullOrEmpty().not()){
            if(musicService?.songPosition != -1) {
                b.putParcelable("currentItem", musicService?.currentItem)
                b.putInt("currentIndex", musicService?.songPosition ?:0)

            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String?>,
        grantResults: IntArray
    ) {
        if(requestCode==10){
            if(grantResults.isNotEmpty()) {
                if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    if (playIntent == null) {
                        playIntent = Intent(this, MuService::class.java)
                        bindService(playIntent!!, musicConnection, BIND_AUTO_CREATE)
                        startService(playIntent)
                    };
                }
                if (grantResults[2] == PackageManager.PERMISSION_GRANTED) {

                }
            }
        }
    }

    override fun onCreateDialog(id: Int): Dialog? {
        if(id==1){
            return MSP()
        }else if(id==2){
            return SearchUI()
        }
        return super.onCreateDialog(id)
    }

    private fun showSong(forceRefresh: Boolean = false) {
        fun ContentValues.name(): String = getAsString(MediaStore.Audio.Media.TITLE).orEmpty()
        Thread {
            val loaded = getSongList()
            loaded.sortWith { a, b -> a.name().compareTo(b.name()) }
            val names = loaded.map { it.name() }
            runOnUiThread {
                if (!forceRefresh && musicService?.songs?.isNotEmpty() == true && items.isNotEmpty()) {
                    return@runOnUiThread
                }
                items.clear()
                items.addAll(loaded)
                musicService?.setList(items.toMutableList())

                array.clear()
                array.addAll(names)
            }
        }.start()
    }

    private fun getPlayBackState(): PlaybackState? {
        val mediaPlayer = musicService?.mediaPlayer
        return PlaybackState.Builder()
            .setState(
                if (mediaPlayer?.isPlaying == true) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                (mediaPlayer?.currentPosition?.toLong() ?: 0L), 0F
            )
            .setActions(PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_PLAY_PAUSE)
            .build()
    }



    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)

    }
    val nti get() = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    override fun onSaveInstanceState(outState: Bundle) {
        saveDataForRecreate(outState)
        super.onSaveInstanceState(outState)
    }
    private fun getSongList(): MutableList<ContentValues> {
        val result = mutableListOf<ContentValues>()
        val musicResolver = contentResolver
        val musicUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val excludedDirs = getExcludedDirs()
        val selectionBuilder = StringBuilder(
            "${MediaStore.Audio.Media.DATA} LIKE ? AND ${MediaStore.Audio.Media.DURATION} >= ?"
        )
        val selectionArgs = mutableListOf("%/Music/%", "15000")

        // Tambahkan klausa NOT LIKE untuk setiap folder yang dikecualikan
        for (dir in excludedDirs) {
            selectionBuilder.append(" AND ${MediaStore.Audio.Media.DATA} NOT LIKE ?")
            selectionArgs.add("$dir%")
        }

        val musicCursor = musicResolver.query(
            musicUri,
            null,
            selectionBuilder.toString(),
            selectionArgs.toTypedArray(),
            null
        )

        if (musicCursor != null && musicCursor.moveToFirst()) {
            do {
                val item = ContentValues()
                DatabaseUtils.cursorRowToContentValues(musicCursor, item)
                result.add(item)
            } while (musicCursor.moveToNext())
            musicCursor.close()
        }
        return result
    }

    override fun onDestroy() {
        unbindService(musicConnection)
        if(isFinishing){
            stopService(playIntent)
        }
        nti.cancel(1)
        musicService = null
        super.onDestroy()
    }

    inner class SearchUI(): Dialog(this, android.R.style.Theme_DeviceDefault_Panel){
        private val searchBar = this@MusicActivity.layoutInflater.inflate(R.layout.search_box, null)
        init {
            val q = searchBar.findViewById<EditText>(R.id.query)
            val eraser = searchBar.findViewById<View>(R.id.erase)
            eraser?.setOnClickListener {
                q.text.clear()
            }
            q?.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(p0: Editable?) {
                    array.filter.filter(p0?.toString())
                }

                override fun beforeTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {

                }

                override fun onTextChanged(p0: CharSequence?, p1: Int, p2: Int, p3: Int) {
                    if(p0?.isEmpty() == true){
                        eraser?.setAlpha(0F)
                        array.filter.filter(null)
                    }else{
                        eraser?.setAlpha(1F)
                    }
                }
            })
            searchBar.findViewById<View>(R.id.close)?.setOnClickListener {
                dismiss()
            }
            window!!.setGravity(Gravity.TOP or Gravity.END)
            window!!.setDimAmount(0F)
            window!!.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window!!.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
        override fun show() {
            super.show()
            cekParentSB()
            setContentView(searchBar)
        }
        private fun cekParentSB(){
            if(searchBar.parent != null){
                (searchBar.parent as? ViewManager)?.removeView(searchBar)
            }
        }
        override fun onStart() {
            super.onStart()
            searchBar.findViewById<EditText>(R.id.query)?.requestFocus()
        }

        override fun dismiss() {
            cekParentSB()
            searchBar.findViewById<EditText>(R.id.query)?.text?.clear()
            super.dismiss()
        }
    }
    inner class MSP(): Paper(this) {
        val meca = object : MediaSession.Callback() {
            val m get() = musicService?.mediaPlayer
            override fun onPlay() {
                m?.start()
            }

            override fun onPause() {
                m?.pause()
            }

            override fun onStop() {
                m?.stop()
            }

            override fun onSeekTo(pos: Long) {
                m?.seekTo(pos.toInt())
            }

            override fun onRewind() {
                super.onRewind()
            }

            override fun onFastForward() {
                super.onFastForward()
            }

            override fun onSkipToPrevious() {
                musicService?.apply{
                    if (songPosition > 1) {
                        songPosition -= 1
                    };playSong()
                };
            }

            override fun onSkipToNext() {
                musicService?.apply{
                    if (songPosition < songs.size - 1) {
                        songPosition += 1
                    };playSong()
                };
            }
        }
        init{
            musicService?.med?.setCallback(meca)
            window?.attributes?.rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_SEAMLESS
            window?.attributes?.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        private val speedT = layoutInflater.inflate(R.layout.speed,null) as SweetieGround

        val mepopupParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).also {
            it.windowAnimations = android.R.style.Animation_Dialog
        }
        //info popup
        private val infoT = layoutInflater.inflate(R.layout.info_mtdt,null) as SweetieGround



        private fun showNotif() {
            if(musicService==null)return
            val currentItem = musicService!!.currentItem
            val b = Notification.Builder(musicService!!, "c").apply {
                setSmallIcon(R.drawable.play)
                setContentTitle(currentItem.getAsString(MediaStore.Audio.Media.TITLE))
                setContentText(currentItem.getAsString(MediaStore.Audio.Media.ARTIST))
                setLargeIcon((imgcov.drawable as? BitmapDrawable)?.bitmap)
                setPriority(Notification.PRIORITY_LOW)
                setOngoing(true)
                setStyle(Notification.MediaStyle().setShowActionsInCompactView(0,1,2).setMediaSession(musicService!!.med.sessionToken))
                setOnlyAlertOnce(true)
                setCategory(Notification.CATEGORY_SERVICE)
            }.build()

            nti.createNotificationChannel(
                NotificationChannel(
                    "c",
                    "Music",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            );nti.notify(1, b)
        }
        private fun timeFormat(int:Int) = java.lang.String.format(
            "%02d:%02d ",
            TimeUnit.MILLISECONDS.toMinutes(int.toLong()),
            TimeUnit.MILLISECONDS.toSeconds(
                int.toLong()
            ) - TimeUnit.MINUTES.toSeconds(
                TimeUnit.MILLISECONDS.toMinutes(
                    int.toLong()
                )
            )
        )

        private val seekbar get()= findViewById<SeekBar>(R.id.slider)
        private val play get()= findViewById<ImageButton>(R.id.play)

        //wait until item ready
        fun waitUntilPlaylist(){
            while(
                (musicService?.songs?.isNullOrEmpty() == true) or
                (musicService?.songPosition == -1)
            ){}//wait
        }

        private var onUpdateGUI: Thread? = null

        fun unpackGUI(){
            onUpdateGUI?.interrupt()
            onUpdateGUI = Thread {
                while (!Thread.currentThread().isInterrupted) {
                    val dd = this
                    musicService?.apply {
                        if (songs.isNotEmpty() && songPosition in songs.indices && isPlayerReady) {
                            try {
                                val mCurrentPosition: Int = mediaPlayer.currentPosition / 1000
                                val max: Int = mediaPlayer.duration / 1000
                                val playing = mediaPlayer.isPlaying
                                val item = currentItem

                                runOnUiThread {
                                    seekbar?.max = max
                                    seekbar?.progress = mCurrentPosition
                                    item.getAsString(MediaStore.Audio.Media.TITLE)?.let { name ->
                                        dd.findViewById<TextView>(R.id.song)?.text = name
                                    }
                                    dd.findViewById<TextView>(R.id.artist)
                                        ?.text = item.getAsString(MediaStore.Audio.Media.ARTIST)
                                    dd.findViewById<TextView>(R.id.dur)?.text = timeFormat(max * 1000)
                                    dd.findViewById<TextView>(R.id.pos)?.text = timeFormat(mCurrentPosition * 1000)
                                    if (!playing) {
                                        play?.setImageResource(R.drawable.play)
                                        play?.tooltipText = getString(R.string.pause)
                                    } else {
                                        play?.setImageResource(R.drawable.pause)
                                        play?.tooltipText = getString(R.string.play)
                                    }
                                }

                                med.setPlaybackState(getPlayBackState())
                                med.setMetadata(
                                    MediaMetadata.Builder()
                                        .putLong(MediaMetadata.METADATA_KEY_DURATION, max.toLong() * 1000)
                                        .build()
                                )

                            } catch (e: IllegalStateException) {
                                // Player transitioned between states; retry next tick
                            }
                        }
                    }
                    try {
                        Thread.sleep(500L)
                    } catch (e: InterruptedException) {
                        break
                    } catch (e: IllegalThreadStateException){
                        break
                    }
                }
            }.also { it.start() }
        }

        fun initGUI(){
            Thread{
                while(musicService==null){}//wait
                val mediaPlayer = musicService!!.mediaPlayer
                runOnUiThread {
                    play?.setOnClickListener {V->
                        V.animate()
                            .scaleX(0.85f)
                            .scaleY(0.85f)
                            .alpha(0.7F)
                            .setInterpolator(DecelerateInterpolator())
                            .setDuration(80)
                            .withEndAction{
                                if (mediaPlayer.isPlaying) {
                                    mediaPlayer.pause()
                                    play?.setImageResource(R.drawable.play)
                                    play?.tooltipText = getString(R.string.pause)
                                    play?.contentDescription = getString(R.string.pause)
                                } else {
                                    mediaPlayer.start()
                                    play?.setImageResource(R.drawable.pause)
                                    play?.tooltipText = getString(R.string.play)
                                    play?.contentDescription = getString(R.string.play)
                                }

                                V.animate()
                                    .scaleX(1f)
                                    .scaleY(1f)
                                    .alpha(1F)
                                    .setDuration(120)
                                    .setInterpolator(AnticipateInterpolator())
                                    .start();
                            }
                            .start();
                    }

                    findViewById<View>(R.id.prev)?.setOnClickListener {
                        meca.onSkipToPrevious()
                    }
                    findViewById<View>(R.id.next)?.setOnClickListener {
                        meca.onSkipToNext()
                    }

                    seekbar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onStopTrackingTouch(seekBar: SeekBar) {
                        }

                        override fun onStartTrackingTouch(seekBar: SeekBar) {
                        }

                        override fun onProgressChanged(
                            seekBar: SeekBar,
                            progress: Int,
                            fromUser: Boolean
                        ) {
                            if (fromUser && (musicService?.songPosition != -1)) {
                                mediaPlayer.seekTo(progress * 1000)
                            }
                        }
                    })

                }
                if (musicService != null) {
                    waitUntilPlaylist()
                    loadAlbumArtFromMediaStore(
                        musicService?.currentItem?.getAsLong(MediaStore.Audio.Media._ID)
                            ?: 0L
                    )
                    musicService?.onPlayListeners["msp"] = {
                        showNotif()
                        initMTI()
                    }
                }
            }.start()
            unpackGUI()
        }



        private fun initMTI(){
            val ity = musicService?.currentItem
            if(ity==null){
                return
            }
            val mtia = ArrayAdapter(context, android.R.layout.simple_list_item_1, mutableListOf<kotlin.String>(""))
            mtia.addAll(ity.keySet().toMutableList())
            findViewById<ListView>(R.id.mti)?.let {
                if(it.adapter is ArrayAdapter<*>){
                    (it.adapter as ArrayAdapter<*>).clear()
                }
                it.adapter = mtia
                it.onItemClickListener = AdapterView.OnItemClickListener { _, _, i, _ ->
                    AlertDialog.Builder(context)
                        .setTitle(mtia.getItem(i))
                        .setMessage(ity.getAsString(mtia.getItem(i)))
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }
            loadAlbumArtFromMediaStore(
                musicService?.currentItem?.getAsLong(MediaStore.Audio.Media._ID)
                    ?: 0L
            )
        }

        private val minFactor = 0.25f
        private val step = 0.05f

        private fun progressToFactor(progress: Int): Float = minFactor + (progress * step)
        private fun factorToProgress(factor: Float): Int = ((factor - minFactor) / step).toInt().coerceIn(0, 35)

        private val m = Markwon.builder(context)
            .usePlugin(CorePlugin.create())
            .usePlugin(StrikethroughPlugin.create())
            .build()



        override fun show() {
            setContentView(R.layout.now_playing)
            super.show()
            initGUI()
            actionBar?.setDisplayHomeAsUpEnabled(true)
            actionBar?.elevation=0F
            infoT.findViewById<View>(R.id.more)?.setOnClickListener {
                window!!.windowManager.removeViewImmediate(infoT)
                findViewById<ViewAnimator>(R.id.root)?.displayedChild = 1
            }
            infoT.findViewById<View>(R.id.close)?.setOnClickListener {
                window!!.windowManager.removeViewImmediate(infoT)
            }
            speedT.findViewById<View>(R.id.close)?.setOnClickListener {
                window!!.windowManager.removeViewImmediate(speedT)
            }
            // init speed popop
            val speedBar = speedT.findViewById<SeekBar>(R.id.speed)
            val speedLabel = speedT.findViewById<TextView>(R.id.speedLabel)
            val pitBar = speedT.findViewById<SeekBar>(R.id.pitch)
            val pitLabel = speedT.findViewById<TextView>(R.id.pitchLabel)
            speedT.findViewById<View>(R.id.reset).setOnClickListener {
                speedBar.progress = factorToProgress(1F);cs(1F)
                pitBar.progress = factorToProgress(1F);cP(1F);
            }
            speedBar.max = 35;pitBar.max = 35
            speedBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val factor = progressToFactor(progress)
                    speedLabel.text = "${getString(R.string.speed)} - ${String.format(" % .2f x ", factor)}"
                    if (fromUser) {
                        cs(factor)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
            pitBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val factor = progressToFactor(progress)
                    pitLabel.text = "${getString(R.string.pitch)} - ${String.format(" % .2f x ", factor)}"
                    if (fromUser) {
                        cP(factor)
                    }
                }
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
            })
            speedT.defaultOnShow = {
                val currentSpeed = musicService?.mediaPlayer?.playbackParams?.speed ?: 1f
                val currentPitch = musicService?.mediaPlayer?.playbackParams?.pitch ?: 1f
                speedBar.progress = factorToProgress(currentSpeed)
                pitBar.progress = factorToProgress(currentPitch)
                pitLabel.text = "${getString(R.string.pitch)} - ${String.format(" % .2f x ", currentPitch)}"
                speedLabel.text = "${getString(R.string.speed)} - ${String.format(" % .2f x ", currentSpeed)}"
            }

        }

        //for change pitch
        fun cP(r:Float){
            val f = musicService?.mediaPlayer?.playbackParams ?: PlaybackParams()
            f?.pitch = r
            musicService?.mediaPlayer?.playbackParams = f
        }

        //for change speed
        fun cs(r:Float){
            val f = musicService?.mediaPlayer?.playbackParams ?: PlaybackParams()
            f?.speed = r
            musicService?.mediaPlayer?.playbackParams = f
        }
        val imgcov get() = findViewById<ImageView>(R.id.coverSong)

        private fun loadAlbumArtFromMediaStore(id: Long) {
            Thread {

                val rt = MediaMetadataRetriever()
                val artwork = try {
                    val audioUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    rt.setDataSource(this@MusicActivity, audioUri)
                    val artBytes = rt.embeddedPicture
                    if (artBytes != null && artBytes.isNotEmpty()) {
                        BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
                    } else {
                        null
                    }
                } catch (e: Exception) {
                    Log.e("MUSIC ACTIVITY", "Failed to load album art for id=$id", e)
                    null
                } finally {
                    try {
                        rt.release()
                    } catch (_: Exception) {
                    }
                }

                imgcov?.post {
                    if (artwork != null) {
                        imgcov.setImageDrawable(BitmapDrawable(resources,artwork))
                    } else {
                        imgcov.setImageResource(R.drawable.ic_launcher_foreground)
                    }
                }
            }.start()
        }
        override fun onCreateOptionsMenu(menu: Menu): Boolean {
            menu.add(R.string.speed).setOnMenuItemClickListener {
                if(speedT.parent == null){
                    val speedTParams = WindowManager.LayoutParams()
                    speedTParams.copyFrom(mepopupParams)
                    speedTParams.gravity = Gravity.TOP or Gravity.END
                    window!!.windowManager.addView(speedT, speedTParams)
                }else{
                    window!!.windowManager.removeViewImmediate(speedT)
                }
                true
            }
            menu.add("Information").setOnMenuItemClickListener {
                infoT.defaultOnShow = {
                    val msg = SpannableStringBuilder("")
                    infoT.findViewById<TextView>(R.id.title)
                        ?.setText(musicService?.currentItem?.getAsString("title"))
                    msg.append("- Album: ${musicService?.currentItem?.getAsString("album")}\n")
                    msg.append("- Artist: ${musicService?.currentItem?.getAsString("artist")}\n")
                    msg.append("- Author: ${musicService?.currentItem?.getAsString("author")}\n")
                    msg.append("- Where?: ${musicService?.currentItem?.getAsString("_data")}\n")
                    m.setMarkdown(infoT.findViewById<TextView>(R.id.info), msg.toString())

                }
                val speedTParams = WindowManager.LayoutParams()
                speedTParams.copyFrom(mepopupParams)
                speedTParams.gravity = Gravity.TOP or Gravity.CENTER
                window!!.windowManager.addView(infoT, speedTParams)
                true
            }
            return super.onCreateOptionsMenu(menu)
        }

        override fun onSaveInstanceState(): Bundle {
            val o = super.onSaveInstanceState()
            saveDataForRecreate(o)
            return o
        }

        override fun onNavigateUp() {
            onBackPressed()
        }

        override fun onBackPressed() {
            if(currentActionMode != null){
                destroyActionMode()
                return
            }
            val r = findViewById<ViewAnimator>(R.id.root)
            if(r.displayedChild > 0){
                r.showPrevious()
                return
            }
            dismiss()
        }

        override fun dismiss() {
            musicService?.onPlayListeners?.remove("msp")
            onUpdateGUI?.interrupt()
            onUpdateGUI = null
            super.dismiss()
        }
    }




}