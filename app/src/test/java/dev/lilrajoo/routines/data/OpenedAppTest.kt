package dev.lilrajoo.routines.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenedAppTest {
    private fun macro(actions: String) =
        RuleEntity(id = 1, name = "m", enabled = true, kind = "MACRO", category = "", triggersJson = "[]", conditionsJson = "[]", actionsJson = actions, color = 0, icon = "bolt", lastRunMillis = null, lastRunOk = null)

    @Test
    fun `finds the app a macro opens, after other actions`() = assertEquals(
        "app.alextran.immich",
        macro("""[{"id":"action.tailscale","config":{"state":"on"}},{"id":"action.open_app","config":{"app":"app.alextran.immich"}}]""").openedApp(),
    )

    @Test
    fun `nothing for a macro that opens no app or has unreadable actions`() {
        assertNull(macro("""[{"id":"action.tailscale","config":{"state":"on"}}]""").openedApp())
        assertNull(macro("""[{"id":"action.open_app","config":{"app":""}}]""").openedApp())
        assertNull(macro("not json").openedApp())
    }
}
