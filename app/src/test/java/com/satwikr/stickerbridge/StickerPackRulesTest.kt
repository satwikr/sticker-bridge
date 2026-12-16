package com.satwikr.stickerbridge

import org.junit.Assert.assertEquals
import org.junit.Test

class StickerPackRulesTest {
    @Test fun threeItemsMakeOneMinimumPack() {
        assertEquals(listOf(3), StickerPackRules.partitionIntoPacks((1..3).toList()).map { it.size })
    }

    @Test fun thirtyItemsMakeOneMaximumPack() {
        assertEquals(listOf(30), StickerPackRules.partitionIntoPacks((1..30).toList()).map { it.size })
    }

    @Test fun thirtyOneItemsAreBalancedIntoValidPacks() {
        assertEquals(listOf(28, 3), StickerPackRules.partitionIntoPacks((1..31).toList()).map { it.size })
    }

    @Test fun thirtyTwoItemsAreBalancedIntoValidPacks() {
        assertEquals(listOf(29, 3), StickerPackRules.partitionIntoPacks((1..32).toList()).map { it.size })
    }

    @Test fun sixtyOneItemsNeverCreateAnInvalidRemainder() {
        assertEquals(listOf(30, 28, 3), StickerPackRules.partitionIntoPacks((1..61).toList()).map { it.size })
    }

    @Test(expected = IllegalArgumentException::class)
    fun fewerThanThreeItemsAreRejected() {
        StickerPackRules.partitionIntoPacks(listOf(1, 2))
    }
}
