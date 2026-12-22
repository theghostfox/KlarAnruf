package de.klaranruf.dialer

import android.telecom.Call
import de.klaranruf.dialer.data.ContactEntry
import de.klaranruf.dialer.data.toFavorites
import de.klaranruf.dialer.telecom.foregroundPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallLogicTest {
    private fun foreground(vararg states: Int) = states.toList().minByOrNull { it.foregroundPriority() }

    @Test
    fun `dialing a second call takes precedence over the held call`() {
        assertEquals(Call.STATE_DIALING, foreground(Call.STATE_HOLDING, Call.STATE_DIALING))
        assertEquals(Call.STATE_CONNECTING, foreground(Call.STATE_ACTIVE, Call.STATE_CONNECTING))
    }

    @Test
    fun `ringing wins and finished calls come last`() {
        assertEquals(Call.STATE_RINGING, foreground(Call.STATE_ACTIVE, Call.STATE_RINGING))
        assertEquals(Call.STATE_HOLDING, foreground(Call.STATE_DISCONNECTED, Call.STATE_HOLDING))
        assertEquals(Call.STATE_ACTIVE, foreground(Call.STATE_HOLDING, Call.STATE_ACTIVE))
    }

    private fun entry(id: Long, number: String, starred: Boolean = true, default: Boolean = false) =
        ContactEntry(id, "Kontakt $id", number, number, "Mobil", starred, null, default)

    @Test
    fun `favorites are listed once per person and ask only without a default number`() {
        val favorites = listOf(
            entry(1, "111"),
            entry(2, "221"), entry(2, "222"),
            entry(3, "331"), entry(3, "332", default = true),
            entry(4, "441", starred = false)
        ).toFavorites()

        assertEquals(listOf(1L, 2L, 3L), favorites.map { it.id })
        assertEquals("111", favorites[0].directNumber)
        assertNull(favorites[1].directNumber)
        assertEquals("332", favorites[2].directNumber)
    }
}
