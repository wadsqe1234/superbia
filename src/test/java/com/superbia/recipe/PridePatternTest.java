package com.superbia.recipe;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PridePatternTest {

    @Test
    void totemPatternIsTrimmedToSevenBySeven() {
        List<String> raw = List.of(
                "         ",
                "   BMB   ",
                "   DBD   ",
                "   BBB   ",
                " BMBBBMB ",
                "  BBMBB  ",
                "   BMB   ",
                "   BBB   ",
                "         ");
        List<String> expected = List.of(
                "  BMB  ",
                "  DBD  ",
                "  BBB  ",
                "BMBBBMB",
                " BBMBB ",
                "  BMB  ",
                "  BBB  ");
        List<String> trimmed = PridePattern.trimBlankBorder(raw);
        assertEquals(expected, trimmed);
        assertTrue(trimmed.stream().allMatch(row -> row.length() == 7));
    }

    @Test
    void fullBoardPatternIsUnchanged() {
        List<String> raw = List.of(
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA",
                "AAAAAAAAA");
        assertEquals(raw, PridePattern.trimBlankBorder(raw));
    }

    @Test
    void trimsOnlyOuterBlankColumnsWhenWidthIsNotFull() {
        List<String> raw = List.of(
                " BBBBBBB ",
                " BDDDDDB ",
                " BDDTDDB ",
                " BDTGTDB ",
                " BDDTDDB ",
                " BDDDDDB ",
                " BBBBBBB ");
        String[] expected = {
                "BBBBBBB",
                "BDDDDDB",
                "BDDTDDB",
                "BDTGTDB",
                "BDDTDDB",
                "BDDDDDB",
                "BBBBBBB"
        };
        assertEquals(List.of(expected), PridePattern.trimBlankBorder(raw));
    }

    @Test
    void internalBlankRowsAndColumnsStayInShape() {
        List<String> raw = List.of(
                "   A A   ",
                "   BBB   ",
                "         ",
                "   CCC   ",
                "   C C   ");
        List<String> expected = List.of(
                "A A",
                "BBB",
                "   ",
                "CCC",
                "C C");
        assertEquals(expected, PridePattern.trimBlankBorder(raw));
    }

    @Test
    void shorterRowsArePaddedToShapeWidth() {
        List<String> raw = List.of(
                "  AB",
                "  C ");
        assertEquals(List.of("AB", "C "), PridePattern.trimBlankBorder(raw));
    }

    @Test
    void allBlankPatternBecomesEmpty() {
        assertEquals(List.of(), PridePattern.trimBlankBorder(List.of("   ", "   ")));
        assertEquals(List.of(), PridePattern.trimBlankBorder(List.of()));
    }

    @Test
    void trimmingIsIdempotent() {
        List<String> raw = List.of(
                "         ",
                "   BMB   ",
                "   DBD   ",
                "   BBB   ",
                " BMBBBMB ",
                "  BBMBB  ",
                "   BMB   ",
                "   BBB   ",
                "         ");
        List<String> once = PridePattern.trimBlankBorder(raw);
        assertEquals(once, PridePattern.trimBlankBorder(once));
    }
}
