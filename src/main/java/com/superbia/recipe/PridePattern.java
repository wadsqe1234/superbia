package com.superbia.recipe;

import java.util.ArrayList;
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

    private static boolean isBlankRow(String row) {
        for (int i = 0; i < row.length(); i++) {
            if (row.charAt(i) != ' ') {
                return false;
            }
        }
        return true;
    }
}
