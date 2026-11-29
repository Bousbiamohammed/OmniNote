package com.example.ui

import com.example.ui.components.TaskStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskProgressTest {

    @Test fun noTasksMeansNoPanel() {
        assertNull(TaskStats.of("just prose\n# a header\n- plain bullet"))
        assertNull(TaskStats.of(""))
    }

    @Test fun mixedMarkersCountDoneAndTotal() {
        val s = TaskStats.of("- [ ] pending\n- [x] done lower\n* [X] done upper\n+ [ ] another\n- not a task")!!
        assertEquals(4, s.total)
        assertEquals(2, s.done)
        assertEquals(50, s.percent)
    }

    @Test fun percentRoundsDownAndAllDoneIsHundred() {
        assertEquals(66, TaskStats.of("- [x] a\n- [x] b\n- [ ] c")!!.percent)
        assertEquals(100, TaskStats.of("- [x] a\n- [X] b")!!.percent)
        assertEquals(0, TaskStats.of("- [ ] a")!!.percent)
    }

    @Test fun indentedTasksCount() {
        val s = TaskStats.of("  - [x] nested")!!
        assertEquals(1, s.total)
        assertEquals(1, s.done)
    }
}
