package me.rexsystems.rexJobs.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextUtilTest {

    @Test
    void timeShowsTwoLargestUnits() {
        assertEquals("2d 5h", TimeFormat.format(Duration.ofDays(2).plusHours(5).plusMinutes(30)));
        assertEquals("14m 3s", TimeFormat.format(Duration.ofMinutes(14).plusSeconds(3)));
        assertEquals("1h", TimeFormat.format(Duration.ofHours(1).plusSeconds(20)));
        assertEquals("0s", TimeFormat.format(Duration.ofSeconds(-5)));
        assertEquals("45s", TimeFormat.format(Duration.ofSeconds(45)));
    }

    @Test
    void progressBar() {
        assertEquals("<g>###<x>#######", ProgressBar.render(3, 10, 10, "#", "<g>", "<x>"));
        assertEquals("<g>##########", ProgressBar.render(50, 10, 10, "#", "<g>", "<x>"));
        assertEquals("<x>##########", ProgressBar.render(0, 10, 10, "#", "<g>", "<x>"));
        assertEquals(33, ProgressBar.percent(1, 3));
        assertEquals(100, ProgressBar.percent(5, 3));
        assertEquals(0, ProgressBar.percent(-1, 3));
    }

    @Test
    void rawTokensKeepTags() {
        assertEquals("<green>Miner done", TextParser.applyRaw("{name} done", java.util.Map.of("name", "<green>Miner")));
    }

    @Test
    void parsesDurations() {
        assertEquals(Duration.ofMinutes(90), TimeFormat.parse("1h30m"));
        assertEquals(Duration.ofDays(2), TimeFormat.parse("2d"));
        assertEquals(Duration.ofMinutes(15), TimeFormat.parse("15"));
        assertEquals(null, TimeFormat.parse("1x"));
        assertEquals(null, TimeFormat.parse("h1"));
        assertEquals(null, TimeFormat.parse("0m"));
    }

    @Test
    void moneyFormats() {
        assertEquals("1.5K", Money.compact(new java.math.BigDecimal("1500")));
        assertEquals("1,234.5", Money.full(new java.math.BigDecimal("1234.5")));
    }
}
