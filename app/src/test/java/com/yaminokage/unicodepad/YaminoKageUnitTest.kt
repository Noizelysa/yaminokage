package com.yaminokage.unicodepad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YaminoKageUnitTest {

    @Test
    fun fancyStyleEngine_convertsLettersAndDigits() {
        assertEquals("𝐇𝐞𝐥𝐥𝐨 𝟏𝟐𝟑", FancyStyleEngine.convertText("Hello 123", "bold"))
        assertEquals("Ｆｕｌｌ", FancyStyleEngine.convertText("Full", "fullwidth"))
        assertEquals("Sᴍᴀʟʟ", FancyStyleEngine.convertText("Small", "small_caps"))
    }

    @Test
    fun fancyStyleEngine_appliesDecorationsAndCustomPrefixSuffix() {
        val decorated = FancyStyleEngine.convertText("Hi", "bold", "royal")
        assertEquals("꧁༺ 𝐇𝐢 ༻꧂", decorated)

        val custom = FancyStyleEngine.convertText("Hi", "sans_bold", "custom", "★ ", " ★")
        assertEquals("★ 𝗛𝗶 ★", custom)
    }

    @Test
    fun fancyStyleEngine_upsideDownReversesText() {
        val converted = FancyStyleEngine.convertText("ab", "upside_down")
        assertEquals("qɐ", converted)
    }

    @Test
    fun customBoardRepository_roundTripAndMutations() {
        val data = CustomBoardRepository.createDefaultData()
        val board = CustomBoardRepository.activeBoard(data)
        val initialSize = board.entries.size

        assertTrue(CustomBoardRepository.addEntry(board, "⚡", "Bolt"))
        assertEquals(initialSize + 1, board.entries.size)
        assertTrue(CustomBoardRepository.renameEntry(board, initialSize, "Lightning"))
        assertEquals("Lightning", board.entries[initialSize].label)

        assertTrue(CustomBoardRepository.moveEntry(board, initialSize, 0))
        assertEquals("⚡", board.entries[0].text)

        assertTrue(CustomBoardRepository.renameBoard(board, "Favorites Plus"))
        assertEquals("Favorites Plus", board.name)

        val second = CustomBoardRepository.addBoard(data, "Gaming")
        assertEquals(2, data.boards.size)
        assertEquals(second.id, data.activeBoardId)

        val encoded = CustomBoardRepository.encode(data)
        val decoded = CustomBoardRepository.decode(encoded)
        assertEquals(2, decoded.boards.size)
        assertEquals("Favorites Plus", decoded.boards[0].name)
        assertEquals("⚡", decoded.boards[0].entries[0].text)

        assertTrue(CustomBoardRepository.removeEntry(decoded.boards[0], 0))
        assertTrue(CustomBoardRepository.deleteBoard(decoded, second.id))
        assertFalse(CustomBoardRepository.deleteBoard(decoded, decoded.boards.first().id))
    }

    @Test
    fun assetFontFiltering_onlyLoadsTtfAndOtf() {
        val filtered = FontData.filterAssetFontNames(
            listOf("README.txt", "Zeta-Regular.otf", "alpha_bold.TTF", "notes.md")
        )
        assertEquals(listOf("alpha_bold.TTF", "Zeta-Regular.otf"), filtered)
        assertEquals("alpha bold", FontData.formatDisplayName("alpha_bold.TTF"))
        assertEquals("Zeta Regular", FontData.formatDisplayName("Zeta-Regular.otf"))
    }

    @Test
    fun characterTableCsvParser_groupsCategories() {
        val csv = """
            category,group,item
            Symbols,Stars,★
            Symbols,Stars,✦
            Kaomoji,Cute,"(◕‿◕)"
        """.trimIndent()
        val categories = CharacterTableRepository.parseCsv(csv)
        assertEquals(2, categories.size)
        assertEquals("Symbols", categories[0].title)
        assertEquals(2, categories[0].groups[0].items.size)
        assertEquals("Kaomoji", categories[1].title)
        assertTrue(categories[1].wide)
        assertEquals("(◕‿◕)", categories[1].groups[0].items[0])
    }
}
