package com.example

import com.example.arrangement.TrackSelectionManager
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun trackSelection_manager_worksCorrectly() {
    val manager = TrackSelectionManager()
    
    // Default track ID is null
    assertNull(manager.getActiveTrackId())
    assertEquals(null, manager.activeTrackId.value)

    // Select track ID
    manager.selectTrack("track-101")
    assertEquals("track-101", manager.getActiveTrackId())
    assertEquals("track-101", manager.activeTrackId.value)

    // Clear track ID selection
    manager.selectTrack(null)
    assertNull(manager.getActiveTrackId())
    assertEquals(null, manager.activeTrackId.value)
  }
}

