package com.satwikr.stickerbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerPackRulesTest {
    @Test fun safeZipEntryPathNormalizesWindowsSeparators() {
        assertEquals("stickers/one.webp", StickerPackRules.safeZipEntryPath("stickers\\one.webp"))
    }

    @Test fun safeZipEntryPathAllowsNestedRelativeFiles() {
        assertEquals("pack/stickers/one.webp", StickerPackRules.safeZipEntryPath("pack/stickers/one.webp"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsParentTraversal() {
        StickerPackRules.safeZipEntryPath("stickers/../../private.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsAbsolutePaths() {
        StickerPackRules.safeZipEntryPath("/private/sticker.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsWindowsDrivePaths() {
        StickerPackRules.safeZipEntryPath("C:\\private\\sticker.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsEmptyPaths() {
        StickerPackRules.safeZipEntryPath(" ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsPathsContainingOnlyDotSegments() {
        StickerPackRules.safeZipEntryPath("././")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsEmbeddedNullCharacter() {
        StickerPackRules.safeZipEntryPath("stickers/one\u0000.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsControlCharacters() {
        StickerPackRules.safeZipEntryPath("stickers/one\n.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun safeZipEntryPathRejectsC1ControlCharacters() {
        StickerPackRules.safeZipEntryPath("stickers/one\u0085.webp")
    }

    @Test fun safeZipEntryPathNormalizesDotSegmentsAndRepeatedSeparators() {
        assertEquals("stickers/one.webp", StickerPackRules.safeZipEntryPath("./stickers//./one.webp"))
    }

    @Test fun zipEntryLookupKeyTreatsPathAliasesAsDuplicates() {
        assertEquals(
            StickerPackRules.zipEntryLookupKey("./Stickers//One.webp"),
            StickerPackRules.zipEntryLookupKey("stickers/one.WEBP")
        )
    }

    @Test fun zipEntryLookupKeyIsLocaleIndependentAndCaseInsensitive() {
        assertEquals(
            StickerPackRules.zipEntryLookupKey("Stickers/One.webp"),
            StickerPackRules.zipEntryLookupKey("stickers/one.WEBP")
        )
    }

    @Test fun zipEntryLookupKeyNormalizesWindowsSeparators() {
        assertEquals("stickers/one.webp", StickerPackRules.zipEntryLookupKey("STICKERS\\one.WEBP"))
    }

    @Test fun manifestStickerLookupKeyNormalizesRelativePaths() {
        assertEquals("stickers/one.webp", StickerPackRules.manifestStickerLookupKey("Stickers\\one.WEBP"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsBlankPath() {
        StickerPackRules.manifestStickerLookupKey("   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsParentTraversal() {
        StickerPackRules.manifestStickerLookupKey("../../outside.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsAbsolutePaths() {
        StickerPackRules.manifestStickerLookupKey("/outside.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsWindowsDrivePaths() {
        StickerPackRules.manifestStickerLookupKey("C:\\\\outside\\\\sticker.webp")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsEmptyBasename() {
        StickerPackRules.manifestStickerLookupKey("stickers/")
    }

    @Test(expected = IllegalArgumentException::class)
    fun manifestStickerLookupKeyRejectsDotAsFinalPathComponent() {
        StickerPackRules.manifestStickerLookupKey("stickers/.")
    }

    @Test fun manifestStickerLookupKeyNormalizesDotAndRepeatedSeparatorAliases() {
        assertEquals(
            StickerPackRules.manifestStickerLookupKey("stickers/one.webp"),
            StickerPackRules.manifestStickerLookupKey("./stickers//./one.webp")
        )
    }

    @Test fun supportedStickerImageNamesAcceptAllDocumentedExtensionsCaseInsensitively() {
        listOf("sticker.png", "sticker.jpg", "sticker.jpeg", "sticker.webp", "sticker.gif",
            "STICKER.PNG", "STICKER.JPEG", "STICKER.WEBP").forEach {
            assertTrue("$it should be supported", StickerPackRules.isSupportedStickerImageName(it))
        }
    }

    @Test fun supportedStickerImageNamesRejectNonImagesAndMissingExtensions() {
        listOf("notes.txt", "sticker", ".DS_Store", ".png", "folder/.webp", "sticker.svg", "sticker.webp.exe").forEach {
            assertFalse("$it should not be supported", StickerPackRules.isSupportedStickerImageName(it))
        }
    }

    @Test fun checkedUnpackedTotalAcceptsExactLimit() {
        assertEquals(50L, StickerPackRules.checkedUnpackedTotal(30L, 20L, 50L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsLimitOverflow() {
        StickerPackRules.checkedUnpackedTotal(49L, 2L, 50L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsCurrentTotalAlreadyAboveLimit() {
        StickerPackRules.checkedUnpackedTotal(51L, 0L, 50L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsNegativeIncrement() {
        StickerPackRules.checkedUnpackedTotal(10L, -1L, 50L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsNegativeCurrentTotal() {
        StickerPackRules.checkedUnpackedTotal(-1L, 0L, 50L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsNegativeMaximum() {
        StickerPackRules.checkedUnpackedTotal(0L, 0L, -1L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun checkedUnpackedTotalRejectsLongOverflow() {
        StickerPackRules.checkedUnpackedTotal(Long.MAX_VALUE, 1L, Long.MAX_VALUE)
    }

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
