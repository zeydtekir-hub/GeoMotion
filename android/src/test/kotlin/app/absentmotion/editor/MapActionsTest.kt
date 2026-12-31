package app.absentmotion.editor

import app.absentmotion.model.MediaDeclaration
import app.absentmotion.model.XmlNode
import app.absentmotion.sceneOf
import app.absentmotion.shapeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapActionsTest {
    private fun picture(uri: String, width: Int, height: Int) = MediaDeclaration(XmlNode("media", mapOf("uri" to uri, "width" to "$width", "height" to "$height", "type" to "image/png")))

    @Test fun theCreditLiesAboveTheMapAsItsOwnLayer() {
        val before = sceneOf(shapeNode(id = 1))
        val (scene, id) = before.withMap(picture("file:/map.jpg", 4096, 2304), picture("file:/credit.png", before.width, before.height), 0, 5, "Map", "Credit")!!
        assertEquals(3, scene.layers.size)
        val (map, credit) = scene.layers.drop(1)
        assertEquals(id, map.id)
        assertEquals("Map", map.label)
        assertEquals("Credit", credit.label)
        assertEquals(map.node["startTime"] to map.node["endTime"], credit.node["startTime"] to credit.node["endTime"])
        assertEquals(setOf("file:/map.jpg", "file:/credit.png"), scene.media.map { it.uri }.toSet())
    }

    @Test fun nothingIsAddedWithoutTheCredit() {
        assertNull(sceneOf(shapeNode(id = 1)).withMap(picture("file:/map.jpg", 100, 100), picture("file:/credit.png", 0, 0), 0, 5, "Map", "Credit"))
    }
}
