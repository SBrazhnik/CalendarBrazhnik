package app.calstats

import app.calstats.work.Issue
import app.calstats.work.WorkOps
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDepsTest {
    private fun issue(id: String, blockedBy: List<String>) = Issue(id, "p", id.removePrefix("i").toIntOrNull() ?: 0, id, blockedBy = blockedBy)

    @Test fun detectsTransitiveDependency() {
        val a = issue("i1", listOf("i2"))
        val b = issue("i2", listOf("i3"))
        val c = issue("i3", emptyList())
        val list = listOf(a, b, c)
        assertTrue(WorkOps.dependsOn(list, "i1", "i3"))
        assertTrue(WorkOps.dependsOn(list, "i2", "i3"))
        assertFalse(WorkOps.dependsOn(list, "i3", "i1"))
        assertFalse(WorkOps.dependsOn(list, "i1", "i9"))
        // цикл не должен подвешивать обход
        val cyc = listOf(issue("i1", listOf("i2")), issue("i2", listOf("i1")))
        assertTrue(WorkOps.dependsOn(cyc, "i2", "i1"))
        assertFalse(WorkOps.dependsOn(cyc, "i3", "i1"))
    }
}
