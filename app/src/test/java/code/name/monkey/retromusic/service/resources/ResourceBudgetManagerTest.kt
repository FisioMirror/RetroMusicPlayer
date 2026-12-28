package code.name.monkey.retromusic.service.resources

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceBudgetManagerTest {

    @Test
    fun `budgetFor returns correct budget per mode`() {
        val light = ResourceBudgetManager.budgetFor(ResourceBudgetManager.ResourceMode.LIGHT)
        assertEquals(1, light.maxConcurrentTasks)
        assertEquals(128, light.maxMemoryMb)
        assertFalse(light.allowNetwork)

        val normal = ResourceBudgetManager.budgetFor(ResourceBudgetManager.ResourceMode.NORMAL)
        assertEquals(3, normal.maxConcurrentTasks)
        assertEquals(512, normal.maxMemoryMb)
        assertTrue(normal.allowNetwork)

        val heavy = ResourceBudgetManager.budgetFor(ResourceBudgetManager.ResourceMode.HEAVY)
        assertEquals(6, heavy.maxConcurrentTasks)
        assertEquals(2048, heavy.maxMemoryMb)
        assertTrue(heavy.allowLocalLlm)
    }

    @Test
    fun `playAudio always allowed`() {
        for (mode in ResourceBudgetManager.ResourceMode.values()) {
            assertTrue(ResourceBudgetManager.isOperationAllowed(mode, ResourceBudgetManager.Operation.PLAY_AUDIO))
        }
    }

    @Test
    fun `light mode blocks network operations`() {
        val light = ResourceBudgetManager.ResourceMode.LIGHT
        assertFalse(ResourceBudgetManager.isOperationAllowed(light, ResourceBudgetManager.Operation.FETCH_ONLINE_METADATA))
        assertFalse(ResourceBudgetManager.isOperationAllowed(light, ResourceBudgetManager.Operation.FETCH_LYRICS))
        assertFalse(ResourceBudgetManager.isOperationAllowed(light, ResourceBudgetManager.Operation.SYNC_SCROBBLE))
    }

    @Test
    fun `light mode blocks local LLM`() {
        val light = ResourceBudgetManager.ResourceMode.LIGHT
        assertFalse(ResourceBudgetManager.isOperationAllowed(light, ResourceBudgetManager.Operation.RUN_LOCAL_LLM))
    }

    @Test
    fun `heavy mode allows local LLM`() {
        val heavy = ResourceBudgetManager.ResourceMode.HEAVY
        assertTrue(ResourceBudgetManager.isOperationAllowed(heavy, ResourceBudgetManager.Operation.RUN_LOCAL_LLM))
    }

    @Test
    fun `light mode blocks deep scan`() {
        val light = ResourceBudgetManager.ResourceMode.LIGHT
        assertFalse(ResourceBudgetManager.isOperationAllowed(light, ResourceBudgetManager.Operation.DEEP_SCAN_LIBRARY))
    }

    @Test
    fun `normal mode allows deep scan`() {
        val normal = ResourceBudgetManager.ResourceMode.NORMAL
        assertTrue(ResourceBudgetManager.isOperationAllowed(normal, ResourceBudgetManager.Operation.DEEP_SCAN_LIBRARY))
    }

    @Test
    fun `recommendMode returns LIGHT for low memory`() {
        val mode = ResourceBudgetManager.recommendMode(availableMemoryMb = 128)
        assertEquals(ResourceBudgetManager.ResourceMode.LIGHT, mode)
    }

    @Test
    fun `recommendMode returns NORMAL for medium memory`() {
        val mode = ResourceBudgetManager.recommendMode(availableMemoryMb = 384)
        assertEquals(ResourceBudgetManager.ResourceMode.NORMAL, mode)
    }

    @Test
    fun `recommendMode returns HEAVY for high memory`() {
        val mode = ResourceBudgetManager.recommendMode(availableMemoryMb = 1024)
        assertEquals(ResourceBudgetManager.ResourceMode.HEAVY, mode)
    }

    @Test
    fun `recommendMode returns LIGHT for power saver`() {
        val mode = ResourceBudgetManager.recommendMode(
            availableMemoryMb = 1024,
            isPowerSaver = true
        )
        assertEquals(ResourceBudgetManager.ResourceMode.LIGHT, mode)
    }

    @Test
    fun `recommendMode returns LIGHT for low battery`() {
        val mode = ResourceBudgetManager.recommendMode(
            availableMemoryMb = 1024,
            isBatteryLow = true
        )
        assertEquals(ResourceBudgetManager.ResourceMode.LIGHT, mode)
    }

    @Test
    fun `recommendMode respects user preference`() {
        val mode = ResourceBudgetManager.recommendMode(
            availableMemoryMb = 128, // Baja memoria
            userPreference = ResourceBudgetManager.ResourceMode.HEAVY
        )
        assertEquals(ResourceBudgetManager.ResourceMode.HEAVY, mode)
    }

    @Test
    fun `allowedOperations returns correct list for LIGHT`() {
        val allowed = ResourceBudgetManager.allowedOperations(ResourceBudgetManager.ResourceMode.LIGHT)
        assertTrue(ResourceBudgetManager.Operation.PLAY_AUDIO in allowed)
        assertFalse(ResourceBudgetManager.Operation.RUN_LOCAL_LLM in allowed)
        assertFalse(ResourceBudgetManager.Operation.FETCH_ONLINE_METADATA in allowed)
    }

    @Test
    fun `blockedOperations returns correct list for LIGHT`() {
        val blocked = ResourceBudgetManager.blockedOperations(ResourceBudgetManager.ResourceMode.LIGHT)
        assertTrue(ResourceBudgetManager.Operation.RUN_LOCAL_LLM in blocked)
        assertTrue(ResourceBudgetManager.Operation.FETCH_ONLINE_METADATA in blocked)
        assertFalse(ResourceBudgetManager.Operation.PLAY_AUDIO in blocked)
    }

    @Test
    fun `estimateMemoryMb returns positive values`() {
        for (op in ResourceBudgetManager.Operation.values()) {
            assertTrue("Operation $op should have positive memory estimate",
                ResourceBudgetManager.estimateMemoryMb(op) > 0)
        }
    }

    @Test
    fun `fitsInBudget returns true when enough memory`() {
        val fits = ResourceBudgetManager.fitsInBudget(
            mode = ResourceBudgetManager.ResourceMode.HEAVY,
            operation = ResourceBudgetManager.Operation.RUN_LOCAL_LLM,
            currentUsageMb = 512
        )
        assertTrue(fits) // 512 + 1024 = 1536 <= 2048
    }

    @Test
    fun `fitsInBudget returns false when not enough memory`() {
        val fits = ResourceBudgetManager.fitsInBudget(
            mode = ResourceBudgetManager.ResourceMode.LIGHT,
            operation = ResourceBudgetManager.Operation.RUN_LOCAL_LLM,
            currentUsageMb = 64
        )
        assertFalse(fits) // 64 + 1024 = 1088 > 128
    }

    @Test
    fun `fitsInBudget considers current usage`() {
        val fits = ResourceBudgetManager.fitsInBudget(
            mode = ResourceBudgetManager.ResourceMode.NORMAL,
            operation = ResourceBudgetManager.Operation.ANALYZE_FULL_DSP,
            currentUsageMb = 400
        )
        assertFalse(fits) // 400 + 256 = 656 > 512
    }
}
