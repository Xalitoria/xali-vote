import mc.xalitoria.vote.paper.external.ShippedMenus
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShippedMenusTest {
    private val root: Path = Files.createTempDirectory("shipped-menus")
    private val own = root.resolve("plugin/menus")
    private val shared = root.resolve("XaliMenu/menus").also { it.createDirectories() }

    @AfterTest
    fun clean() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun theMenusAreWrittenIntoThePluginsOwnFolderAndAgainWhenTheyChange() {
        val first = mapOf("a" to "title = \"A\"\n", "b" to "title = \"B\"\n")
        assertEquals(listOf("a", "b"), ShippedMenus.write(own, first))
        assertEquals(emptyList(), shared.toFile().list()!!.toList(), "nothing goes into the server's menus folder")
        assertEquals(emptyList(), ShippedMenus.write(own, first), "a menu that is the same is left alone")
        assertEquals(listOf("b"), ShippedMenus.write(own, mapOf("a" to "title = \"A\"\n", "b" to "title = \"B2\"\n")), "an update of the plugin replaces what the earlier one wrote")
        assertEquals("title = \"B2\"\n", own.resolve("b.conf").readText())
    }

    @Test
    fun theMenusHaveNoNameThatRepeatsTheNamespace() {
        assertEquals(listOf("vote", "top"), ShippedMenus.NAMES)
        assertEquals("xalivote:vote", ShippedMenus.id("vote"))
    }

    @Test
    fun aConfigThatNamesAMenuTheOldWayStillFindsIt() {
        assertEquals("vote", ShippedMenus.current("vote"))
        assertEquals("top", ShippedMenus.current("votetop"))
        assertEquals("vote", ShippedMenus.current("xalivote:vote"))
        assertEquals("my-menu", ShippedMenus.current("my-menu"), "a menu of the server's own is not renamed")
    }

    @Test
    fun whatAnEarlierVersionWroteIntoTheServersFolderIsToldAndAnOldDefaultIsMarked() {
        shared.resolve("votetop.conf").writeText("title = \"old\"\nlayout = [\"#########\"]\nlegend { \"#\" = border }\n")
        shared.resolve("unrelated.conf").writeText("title = \"x\"\n")
        assertEquals(listOf(ShippedMenus.Leftover("votetop", "top", true)), ShippedMenus.leftovers(shared))
        shared.resolve("votetop.conf").writeText("title = \"mine\"\nsize = 9\n")
        assertEquals(listOf(ShippedMenus.Leftover("votetop", "top", false)), ShippedMenus.leftovers(shared))
    }

    @Test
    fun nothingIsToldWhenTheServersFolderHasNoSuchFile() {
        assertEquals(emptyList(), ShippedMenus.leftovers(shared))
    }

    @Test
    fun everyMenuIsInTheJarDrawsItsBorderWithAMatrixAndOnlyOpensMenusThatExist() {
        for (name in ShippedMenus.NAMES) {
            val text = requireNotNull(ShippedMenus::class.java.getResourceAsStream("/menu/$name.conf")) { "$name.conf is not a resource" }.use { String(it.readAllBytes()) }
            assertFalse(Regex("(?m)^(layout|legend)\\b").containsMatchIn(text), "$name.conf has a menu-level layout or legend: XaliMenu ignores them")
            for (target in Regex("menu = \"xalivote:([a-z0-9-]+)\"").findAll(text).map { it.groupValues[1] }) {
                assertTrue(target in ShippedMenus.NAMES, "$name.conf opens xalivote:$target, which is not shipped")
            }
        }
    }
}
