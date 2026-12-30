package com.superbia.block;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the 3.1.2 Dark Matter Laboratory production-time rebalance. */
class DarkMatterLabBalanceTest {
    private static final Path CONFIG = Path.of("src/main/java/com/superbia/SuperbiaConfig.java");
    private static final Path LAB_BE = Path.of("src/main/java/com/superbia/block/DarkMatterLabBlockEntity.java");
    private static final Path JEI = Path.of("src/main/java/com/superbia/compat/jei/DarkMatterLabJeiCategory.java");
    private static final Path TERMINAL = Path.of("src/main/java/com/superbia/client/terminal/TerminalScreen.java");
    private static final Path LANG = Path.of("src/main/resources/assets/superbia/lang");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void configDefaultIs6000TicksFor300Seconds() throws IOException {
        String config = compact(CONFIG);
        assertTrue(config.contains("defineInRange(\"base_ticks\",6000,1,10_000_000)"),
                "Dark Matter Lab must default to 6000 ticks per Artificial Dark Matter");
        assertTrue(config.contains("default6000=300s"),
                "the config comment must document 6000 ticks = 300 seconds");
        assertFalse(config.contains("defineInRange(\"base_ticks\",24000,"),
                "the old 1200-second default must be gone");
    }

    @Test
    void guideTextStates300SecondsInBothLanguages() throws IOException {
        String zh = read(LANG.resolve("zh_cn.json"));
        String en = read(LANG.resolve("en_us.json"));
        assertTrue(zh.contains("每 300 秒生产 1 份。"));
        assertTrue(en.contains("one unit every 300 s."));
        assertFalse(zh.contains("每 1200 秒生产 1 份"), "old zh production time must be gone");
        assertFalse(en.contains("one unit every 1200 s"), "old en production time must be gone");
    }

    @Test
    void guiJeiAndTerminalReadTheConfiguredBaseTicks() throws IOException {
        String lab = compact(LAB_BE);
        assertTrue(lab.contains("returncom.superbia.SuperbiaConfig.labBaseTicks();"));
        assertTrue(lab.contains("returnbaseTicks();"),
                "the production cycle must use the configured base ticks");
        assertTrue(compact(JEI).contains("intseconds=DarkMatterLabBlockEntity.baseTicks()/20;"),
                "JEI must display the configured production time");
        assertTrue(compact(TERMINAL).contains(
                        "intseconds=Math.max(1,com.superbia.block.DarkMatterLabBlockEntity.baseTicks()/20);"),
                "the terminal recipe page must display the configured production time");
    }
}
