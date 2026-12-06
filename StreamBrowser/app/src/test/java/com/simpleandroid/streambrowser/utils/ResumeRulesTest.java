package com.simpleandroid.streambrowser.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ResumeRulesTest {

    @Test
    public void shortPositionsAreNotResumed() {
        assertEquals(0L, ResumeRules.resumePosition(3000, 100_000));
        assertEquals(0L, ResumeRules.resumePosition(-1, 0)); //live stream
    }

    @Test
    public void middleOfTheVideoIsResumed() {
        assertEquals(50_000L, ResumeRules.resumePosition(50_000, 100_000));
        assertEquals(30_000L, ResumeRules.resumePosition(30_000, 0)); //duration unknown
    }

    @Test
    public void finishedVideoStartsOver() {
        assertEquals(0L, ResumeRules.resumePosition(95_000, 100_000));
    }

    @Test
    public void formatsTime() {
        assertEquals("1:02:03", ResumeRules.formatTime(3_723_000));
        assertEquals("1:05", ResumeRules.formatTime(65_000));
        assertEquals("0:00", ResumeRules.formatTime(-5));
    }
}
