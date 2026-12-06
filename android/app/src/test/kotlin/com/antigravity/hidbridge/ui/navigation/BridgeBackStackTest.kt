package com.antigravity.hidbridge.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeBackStackTest {

    @Test
    fun backNavigation_returnsThroughVisitedMenusAndStopsAtRoot() {
        val stack = BridgeBackStack.initialRoutes(BridgeDestination.TRACKPAD).toMutableList()
        BridgeBackStack.navigate(stack, BridgeDestination.PHONE_KB)
        BridgeBackStack.navigate(stack, BridgeDestination.GAMEPAD)
        BridgeBackStack.navigate(stack, BridgeDestination.CONNECT)

        assertEquals(listOf(TrackpadRoute, PhoneKbRoute, GamepadRoute, ConnectRoute), stack)

        assertTrue(BridgeBackStack.popPrevious(stack))
        assertEquals(GamepadRoute, stack.last())

        assertTrue(BridgeBackStack.popPrevious(stack))
        assertEquals(PhoneKbRoute, stack.last())

        assertTrue(BridgeBackStack.popPrevious(stack))
        assertEquals(TrackpadRoute, stack.last())

        // At root TrackpadRoute, popPrevious returns false so Android Back exits the app cleanly.
        assertFalse(BridgeBackStack.popPrevious(stack))
        assertEquals(listOf(TrackpadRoute), stack)
    }

    @Test
    fun navigate_deduplicatesRevisitedMenusAndHandlesShortcutLaunch() {
        val shortcutStack = BridgeBackStack.initialRoutes(BridgeDestination.GAMEPAD).toMutableList()
        assertEquals(listOf(TrackpadRoute, GamepadRoute), shortcutStack)

        BridgeBackStack.navigate(shortcutStack, BridgeDestination.CONNECT)
        BridgeBackStack.navigate(shortcutStack, BridgeDestination.GAMEPAD)
        assertEquals(listOf(TrackpadRoute, ConnectRoute, GamepadRoute), shortcutStack)

        BridgeBackStack.navigate(shortcutStack, BridgeDestination.TRACKPAD)
        assertEquals(listOf(TrackpadRoute), shortcutStack)
    }
}
