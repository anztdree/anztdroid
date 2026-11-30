package com.anztdree.anztdroid.cap.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GrantedFolderLocationTest {
    private val external = "com.android.externalstorage.documents"
    private val downloads = "com.android.providers.downloads.documents"
    private val volumes = mapOf("primary" to "/storage/emulated/10", "ABCD-1234" to "/storage/ABCD-1234")
    private fun location(authority: String, id: String) = grantedFolderLocation(authority, id, volumes::get)

    @Test fun sameNameInDifferentParentsAndVolumesHasDistinctLocations() {
        assertEquals("/storage/emulated/10/Download/anztdroid", location(external, "primary:Download/anztdroid"))
        assertEquals("/storage/emulated/10/Documents/anztdroid", location(external, "primary:Documents/anztdroid"))
        assertEquals("/storage/ABCD-1234/Download/anztdroid", location(external, "ABCD-1234:Download/anztdroid"))
        assertEquals("/storage/emulated/10/Download/学习 %2F", location(downloads, "raw:/storage/emulated/10/Download/学习 %2F"))
    }

    @Test fun opaqueIdentifiersAndMalformedPathsDoNotBecomeLocations() {
        assertNull(location("example.cloud", "primary:Download/anztdroid"))
        assertNull(location(downloads, "msd:123"))
        assertNull(location(external, "unmounted:Download/anztdroid"))
        assertNull(location(external, "primary:/Download/anztdroid"))
        assertNull(location(external, "primary:Download/../anztdroid"))
        assertNull(location(downloads, "raw:Download/anztdroid"))
    }
}
