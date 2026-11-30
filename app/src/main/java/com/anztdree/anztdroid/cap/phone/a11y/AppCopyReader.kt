package com.anztdree.anztdroid.cap.phone.a11y

import com.anztdree.anztdroid.cap.phone.shell.ShellService
import com.anztdree.anztdroid.core.screen.uistate.AppCopies
import com.anztdree.anztdroid.core.screen.uistate.AppCopy
import com.anztdree.anztdroid.core.screen.uistate.AppProfiles
import com.anztdree.anztdroid.core.screen.uistate.UserProfile
import com.anztdree.anztdroid.shell.IAnztdroidShell

internal object AppCopyReader {
    val myUser: Int get() = android.os.Process.myUid() / 100_000 // UserHandle.PER_USER_RANGE

    /**
     */
    fun read(shell: IAnztdroidShell, apps: List<Pair<String, String>>): List<AppCopy>? {
        val ids = shell.appCopyUsers()?.getIntArray(ShellService.KEY_COPY_USERS) ?: return null
        if (ids.isEmpty()) return emptyList()
        val names = AppProfiles.parseUsers(shell.listUsers().orEmpty()).associate { it.id to it.name }
        val packages = ids.associateWith { AppProfiles.parsePackages(shell.listPackages(it) ?: return null) }
        return AppCopies.copies(apps, ids.map { UserProfile(it, names[it].orEmpty(), running = true) }, packages)
    }
}
