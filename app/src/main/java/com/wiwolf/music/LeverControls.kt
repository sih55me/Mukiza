package com.wiwolf.music

import android.content.Intent
import android.os.Bundle
import android.preference.Preference
import android.preference.PreferenceActivity
import android.view.KeyEvent
import android.view.MenuItem

class LeverControls: PreferenceActivity() {



    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        if(savedInstanceState==null){
            addPreferencesFromResource(R.xml.settings)
        }
        findPreference("excldir")?.onPreferenceClickListener = Preference.OnPreferenceClickListener{ p->
            startActivityForResult(Intent(this, ExcludeDirsActivity::class.java), 201)
            true
        }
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 201 && resultCode == RESULT_OK) {
            // Refresh ulang daftar lagu karena folder pengecualian berubah
            val r = Intent()
            r.putExtra("goBackTo","refreshMusic")
            setResult(RESULT_OK, r)
            finish()
        }
    }


    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if(item.itemId == android.R.id.home)finish()
        return super.onOptionsItemSelected(item)
    }



}