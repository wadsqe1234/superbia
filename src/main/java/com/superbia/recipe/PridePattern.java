package com.superbia.recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 精密物质工作台配方图案的纯字符串处理。 */
final class PridePattern {
    private PridePattern() {}

    /** 去掉四周全空的行与列，只留下需要匹配的形状；内部空格保留。 */
    static List<String> trimBlankBorder(List<String> raw) {
        int top = 0;
        int bottom = raw.size() - 1;
        while (top <= bottom && isBlankRow(raw.get(top))) {
            top++;
        }
        while (bottom >= top && isBlankRow(raw.get(bottom))) {
            bottom--;
        }
        if (top > bottom) {
            return List.of();
        }
        int cols = 0;
        for (String row : raw) {
            cols = Math.max(cols, row.length());
        }
        int left = cols;
        int right = -1;
        for (int y = top; y <= bottom; y++) {
            String row = raw.get(y);
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) != ' ') {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                }
            }
        }
        if (right < left) {
            return List.of();
        }
        List<String> trimmed = new ArrayList<>(bottom - top + 1);
        for (int y = top; y <= bottom; y++) {
            String row = raw.get(y);
            StringBuilder line = new StringBuilder(right - left + 1);
            for (int x = left; x <= right; x++) {
                line.append(x < row.length() ? row.charAt(x) : ' ');
            }
            trimmed.add(line.toString());
        }
        return List.copyOf(trimmed);
    }

    /**
     * Places an already-trimmed shape in the middle of a square {@code grid} x {@code grid} preview.
     * Odd leftover space is split in favour of the bottom/right side (same floor rule as the guide
     * book card): e.g. a 5x5 shape in 9x9 starts at row 2, column 2. Shapes that are empty or do not
     * fit return an empty list (nothing to display). This is display-only and never affects matching.
     */
    static List<String> centerInGrid(List<String> shape, int grid) {
        if (shape == null || grid <= 0 || shape.isEmpty() || shape.size() > grid) {
            return List.of();
        }
        int width = 0;
        for (String row : shape) {
            width = Math.max(width, row.length());
        }
        if (width == 0 || width > grid) {
            return List.of();
        }
        int offRow = (grid - shape.size()) / 2;
        int offCol = (grid - width) / 2;
        List<String> centered = new ArrayList<>(grid);
        for (int y = 0; y < grid; y++) {
            char[] line = new char[grid];
            Arrays.fill(line, ' ');
            int sy = y - offRow;
            if (sy >= 0 && sy < shape.size()) {
                String row = shape.get(sy);
                for (int sx = 0; sx < row.length(); sx++) {
                    char c = row.charAt(sx);
                    if (c != ' ') {
                        line[offCol + sx] = c;
                    }
                }
            }
            centered.add(new String(line));
        }
        return List.copyOf(centered);
    }

    private static boolean isBlankRow(String row) {
        for (int i = 0; i < row.length(); i++) {
            if (row.charAt(i) != ' ') {
                return false;
            }
        }
        return true;
    }
}
