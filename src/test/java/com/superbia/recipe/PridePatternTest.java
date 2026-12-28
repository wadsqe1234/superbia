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

    @Test
    void fiveByFiveShapeIsCenteredWithTwoBlankRowsAndColumnsOnEachSide() {
        List<String> shape = List.of(
                "G   G",
                "GTDTG",
                "GTBTG",
                "GTDTG",
                "G   G");
        List<String> centered = PridePattern.centerInGrid(shape, 9);
        assertEquals(9, centered.size());
        assertTrue(centered.stream().allMatch(row -> row.length() == 9));
        List<String> expected = List.of(
                "         ",
                "         ",
                "  G   G  ",
                "  GTDTG  ",
                "  GTBTG  ",
                "  GTDTG  ",
                "  G   G  ",
                "         ",
                "         ");
        assertEquals(expected, centered);
    }

    @Test
    void centeringUsesTheTrimmedFootprintNotRawLeadingPadding() {
        // Raw recipe has two leading blank rows and one leading blank column; display still centres the real shape.
        List<String> raw = List.of(
                "         ",
                "         ",
                " AAAAAAA ",
                " AAAAAAA ",
                " AAAAAAA ",
                " AAAAAAA ",
                " AAAAAAA ");
        List<String> centered = PridePattern.centerInGrid(PridePattern.trimBlankBorder(raw), 9);
        assertEquals("         ", centered.get(0));
        assertEquals("         ", centered.get(1));
        assertEquals(" AAAAAAA ", centered.get(2));
        assertEquals(" AAAAAAA ", centered.get(6));
        assertEquals("         ", centered.get(7));
        assertEquals("         ", centered.get(8));
    }

    @Test
    void fullBoardIsUnchangedAndOversizedOrEmptyShapesCannotBeDisplayed() {
        List<String> full = List.of(
                "AAAAAAAAA", "BBBBBBBBB", "CCCCCCCCC",
                "DDDDDDDDD", "EEEEEEEEE", "FFFFFFFFF",
                "GGGGGGGGG", "HHHHHHHHH", "IIIIIIIII");
        assertEquals(full, PridePattern.centerInGrid(full, 9));
        assertEquals(List.of(), PridePattern.centerInGrid(List.of(), 9));
        assertEquals(List.of(), PridePattern.centerInGrid(List.of("AAAAAAAAAA"), 9));
        assertEquals(List.of(), PridePattern.centerInGrid(
                List.of("A", "B", "C", "D", "E", "F", "G", "H", "I", "J"), 9));
    }
}
