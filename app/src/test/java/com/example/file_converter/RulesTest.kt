package com.example.file_converter

import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test fun reorderAndRepeat(){ assertEquals(listOf(3,2,1,1,0),pages("4-2,2,1",4)) }
    @Test fun subsetOfHugePdf(){ assertEquals(listOf(999),pages("1000",1000)) }
    @Test fun invalidRanges(){
        for(s in listOf("0","1-500","2,","2--3","501","")){
            assertThrows(IllegalArgumentException::class.java){ pages(s,500) }
        }
    }
    @Test fun sanitize(){ assertEquals("a_b_",safeName("..a/b?")) }
    @Test fun memoryBound(){ assertTrue(sample(100000,100000,4000)>=64) }
    @Test fun preserveSmall(){ assertEquals(1,sample(800,600,2400)) }
    @Test fun compatible(){ assertEquals(listOf(Tool.Pdf),toolsFor(Kind.Text));assertFalse(Tool.Text in toolsFor(Kind.Image)) }
}
