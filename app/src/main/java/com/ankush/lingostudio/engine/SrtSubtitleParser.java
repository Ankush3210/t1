package com.ankush.lingostudio.engine;

import java.util.ArrayList;
import java.util.List;

public class SrtSubtitleParser {

    public static class SrtBlock {
        public final String indexLine;
        public final String timeLine;
        public final String dialogue;
        public String translatedDialogue;

        public SrtBlock(String indexLine, String timeLine, String dialogue) {
            this.indexLine = indexLine;
            this.timeLine = timeLine;
            this.dialogue = dialogue;
            this.translatedDialogue = dialogue;
        }
    }

    public static List<SrtBlock> parse(String rawContent) {
        List<SrtBlock> blocks = new ArrayList<>();
        String normalized = rawContent.replace("\r\n", "\n").trim();
        String[] chunks = normalized.split("\n\n+");

        for (String chunk : chunks) {
            String[] lines = chunk.split("\n");
            if (lines.length >= 3 && lines[1].contains("-->")) {
                StringBuilder dlg = new StringBuilder();
                for (int i = 2; i < lines.length; i++) {
                    if (i > 2) dlg.append(" ");
                    dlg.append(lines[i].trim());
                }
                blocks.add(new SrtBlock(lines[0].trim(), lines[1].trim(), dlg.toString()));
            }
        }
        return blocks;
    }

    public static String rebuild(List<SrtBlock> blocks) {
        StringBuilder sb = new StringBuilder();
        for (SrtBlock b : blocks) {
            sb.append(b.indexLine).append("\n");
            sb.append(b.timeLine).append("\n");
            sb.append(b.translatedDialogue).append("\n\n");
        }
        return sb.toString().trim();
    }
}
