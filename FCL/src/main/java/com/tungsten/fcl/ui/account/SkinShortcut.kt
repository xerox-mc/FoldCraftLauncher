package com.tungsten.fcl.ui.account

import android.content.Context
import com.tungsten.fcl.activity.MainActivity
import com.tungsten.fclcore.auth.Account
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SkinShortcut {
    @JvmStatic
    fun upload(context: Context, account: Account, done: Runnable) {
        MainActivity.getInstance().lifecycleScope.launch(Dispatchers.IO) {
            try {
                val item = withContext(Dispatchers.Main) { AccountListItem(context, account) }
                item.uploadSkin(onUploading = {})
                withContext(Dispatchers.Main) {
                    item.refreshSkinBinding()
                    done.run()
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
