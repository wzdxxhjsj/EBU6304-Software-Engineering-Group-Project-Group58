package com.group58.recruit.service.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalDouble;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("WorkloadTextParser — weekly hours from workload text")
final class WorkloadTextParserTest {

    @Test
    @DisplayName("parses 'N hours/week'")
    void hoursPerWeek() {
        OptionalDouble h = WorkloadTextParser.parseWeeklyHours("4 hours/week");
        assertTrue(h.isPresent());
        assertEquals(4.0, h.getAsDouble(), 0.001);
    }

    @Test
    @DisplayName("parses 'N h/w' shorthand")
    void hoursPerWeekShorthand() {
        OptionalDouble h = WorkloadTextParser.parseWeeklyHours("8 h/w");
        assertTrue(h.isPresent());
        assertEquals(8.0, h.getAsDouble(), 0.001);
    }

    @Test
    @DisplayName("parses 'N hours per week'")
    void hoursPerWeekLongForm() {
        OptionalDouble h = WorkloadTextParser.parseWeeklyHours("6.5 hours per week");
        assertTrue(h.isPresent());
        assertEquals(6.5, h.getAsDouble(), 0.001);
    }

    @Test
    @DisplayName("case insensitive")
    void caseInsensitive() {
        assertTrue(WorkloadTextParser.parseWeeklyHours("10 HOURS/WEEK").isPresent());
    }

    @Test
    @DisplayName("null or blank returns empty")
    void blankReturnsEmpty() {
        assertFalse(WorkloadTextParser.parseWeeklyHours(null).isPresent());
        assertFalse(WorkloadTextParser.parseWeeklyHours("   ").isPresent());
    }

    @Test
    @DisplayName("unparseable text returns empty")
    void unparseable() {
        assertFalse(WorkloadTextParser.parseWeeklyHours("flexible").isPresent());
    }
}
