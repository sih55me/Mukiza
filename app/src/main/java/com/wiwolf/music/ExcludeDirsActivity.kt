package com.wiwolf.music

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.widget.ArrayAdapter
import android.widget.ListView

class ExcludeDirsActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("music_prefs", MODE_PRIVATE) }
    private val keyExcluded = "excluded_dirs"
    private val reqPickDir = 200

    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private val excludedList = mutableListOf<String>()
    private var hasChanged = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.apply {
            title = "Folder Dikecualikan"
            setDisplayHomeAsUpEnabled(true)
        }

        // Bisa pakai layout XML sendiri, atau langsung ListView seperti ini agar praktis
        listView = ListView(this)
        setContentView(listView)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, excludedList)
        listView.adapter = adapter

        loadDirs()

        // Klik item untuk menghapus folder dari daftar pengecualian
        listView.setOnItemClickListener { _, _, position, _ ->
            val selected = excludedList[position]
            AlertDialog.Builder(this)
                .setTitle("Hapus pengecualian?")
                .setMessage(selected)
                .setPositiveButton("Hapus") { _, _ ->
                    excludedList.removeAt(position)
                    saveDirs()
                    adapter.notifyDataSetChanged()
                }
                .setNegativeButton("Batal", null)
                .show()
        }
    }

    private fun loadDirs() {
        val saved = prefs.getStringSet(keyExcluded, emptySet()) ?: emptySet()
        excludedList.clear()
        excludedList.addAll(saved.sorted())
        adapter.notifyDataSetChanged()
    }

    private fun saveDirs() {
        prefs.edit().putStringSet(keyExcluded, excludedList.toSet()).apply()
        hasChanged = true
        setResult(RESULT_OK) // Beri tahu MusicActivity bahwa ada perubahan
    }

    override fun onKeyShortcut(keyCode: Int, event: KeyEvent?): Boolean {
        if(event?.isCtrlPressed == true){
            if (keyCode == KeyEvent.KEYCODE_W) {
                finish()
                return true
            }
        }
        return super.onKeyShortcut(keyCode, event)
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menu.add(0, 1, 0, "Tambah Folder").setIcon(R.drawable.add).setAlphabeticShortcut('n').setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            1 -> {
                openDirPicker()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun openDirPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, reqPickDir)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqPickDir && resultCode == RESULT_OK) {
            val treeUri = data?.data ?: return
            val path = extractRelativePathFromTreeUri(treeUri) ?: return
            if (!excludedList.contains(path)) {
                excludedList.add(path)
                excludedList.sort()
                saveDirs()
                adapter.notifyDataSetChanged()
            }
        }
    }

    private fun extractRelativePathFromTreeUri(uri: Uri): String? {
        val docId = DocumentsContract.getTreeDocumentId(uri) ?: return null
        val parts = docId.split(":", limit = 2)
        if (parts.size < 2) return null

        val volumeId = parts[0] // "primary" untuk internal, atau UUID seperti "1A2B-3C4D" untuk SD Card
        val relPath = parts[1].trim('/')
        if (relPath.isEmpty()) return null

        val rootPath = if (volumeId.equals("primary", ignoreCase = true)) {
            "/storage/emulated/0"
        } else {
            "/storage/$volumeId"
        }

        // Contoh hasil:
        // Internal: "/storage/emulated/0/Music/Ringtone/"
        // SD Card : "/storage/1A2B-3C4D/Music/Ringtone/"
        return "$rootPath/$relPath/"
    }
}