package com.kasper.regionblockacl.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;

/**
 * Shared typography and color palette helpers building platform-independent {@link UiText} cards and GUI labels.
 */
public final class ChatUi {

    public static final String GOLD = "#FFE082";
    public static final String GUI_TITLE = "#D97706";
    public static final String AMBER = "#E08A1E";
    public static final String SAND = "#DCD5CB";
    public static final String MUTED = "#9E9589";
    public static final String RAIL = "#555555";
    public static final String MINT = "#6EE7B7";
    public static final String CYAN = "#A9DFFF";
    public static final String CORAL = "#FF8080";
    public static final String WHITE = "#FFFFFF";
    public static final String PURPLE = "#C4B5FD";

    private ChatUi() {
    }

    public static UiText empty() {
        return UiText.empty();
    }

    public static UiText text(String content, String color) {
        return UiText.text(content, color);
    }

    public static UiText translatableBlock(Material material, String color) {
        Material safe = material != null ? material : Material.STONE;
        return UiText.translatable(
                VersionCompat.materialTranslationKey(safe),
                humanizeMaterialName(safe),
                color
        );
    }

    public static UiText header(String title, String subtitle) {
        UiText sub = (subtitle != null && !subtitle.isBlank()) ? UiText.text(subtitle, SAND) : null;
        return header(title, sub);
    }

    public static UiText header(String title, UiText subtitle) {
        UiText root = UiText.text("▋ ", GOLD).append(UiText.text(title, GOLD));
        if (subtitle != null) {
            root = root.append(UiText.text(" · ", RAIL)).append(subtitle.bold(false));
        }
        return root;
    }

    public static UiText rail(String label, String value, String valueColor) {
        return rail(label, UiText.text(value, valueColor));
    }

    public static UiText rail(String label, UiText value) {
        return UiText.text("│ ", RAIL)
                .append(UiText.text(label + " ", SAND))
                .append(UiText.text("· ", RAIL))
                .append(value != null ? value.bold(false) : UiText.empty());
    }

    public static UiText railText(String body, String color) {
        return railText(UiText.text(body, color));
    }

    public static UiText railText(UiText body) {
        return UiText.text("│ ", RAIL).append(body != null ? body : UiText.empty());
    }

    public static UiText pillRun(String label, String color, String command, String hoverText) {
        UiText pill = UiText.text("[" + label + "]", color).clickRun(command);
        if (hoverText != null && !hoverText.isBlank()) {
            pill = pill.hover(hoverText, SAND);
        }
        return pill;
    }

    public static UiText pillSuggest(String label, String color, String command, String hoverText) {
        UiText pill = UiText.text("[" + label + "]", color).clickSuggest(command);
        if (hoverText != null && !hoverText.isBlank()) {
            pill = pill.hover(hoverText, SAND);
        }
        return pill;
    }

    public static UiText actions(UiText... pills) {
        UiText row = UiText.text("│ ", RAIL);
        boolean first = true;
        if (pills != null) {
            for (UiText pill : pills) {
                if (pill == null) {
                    continue;
                }
                if (!first) {
                    row = row.append(UiText.text("  ", RAIL));
                }
                row = row.append(pill);
                first = false;
            }
        }
        return row;
    }

    public static UiText helpLine(String cmd, String desc, String hoverPrompt) {
        String safeCmd = cmd == null ? "" : cmd;
        String base = safeCmd.split(" ")[0];
        UiText cmdPart = UiText.text(safeCmd, CYAN).clickSuggest(base + " ");
        if (hoverPrompt != null && !hoverPrompt.isBlank()) {
            cmdPart = cmdPart.hover(hoverPrompt, SAND);
        }
        return UiText.text("│ ", RAIL)
                .append(cmdPart)
                .append(UiText.text(" · ", RAIL))
                .append(UiText.text(desc, SAND));
    }

    public static UiText guiTitle(String title) {
        return guiTitle(UiText.text(title, GUI_TITLE));
    }

    public static UiText guiTitle(UiText title) {
        return UiText.text("▸ ", RAIL)
                .append(title != null ? title : UiText.empty())
                .italic(false);
    }

    public static UiText loreRail(String label, String value, String valueColor) {
        return loreRail(label, UiText.text(value, valueColor));
    }

    public static UiText loreRail(String label, UiText value) {
        return UiText.text("│ ", RAIL)
                .append(UiText.text(label + " ", SAND))
                .append(UiText.text("· ", RAIL))
                .append(value != null ? value : UiText.empty());
    }

    public static UiText loreAction(String key, String desc) {
        return UiText.text("▶ ", GOLD)
                .append(UiText.text(key + " ", SAND))
                .append(UiText.text("· ", RAIL))
                .append(UiText.text(desc, WHITE));
    }

    public static UiText loreSecondaryAction(String key, String desc) {
        return UiText.text("▶ ", CYAN)
                .append(UiText.text(key + " ", SAND))
                .append(UiText.text("· ", RAIL))
                .append(UiText.text(desc, WHITE));
    }

    public static UiText loreDangerAction(String key, String desc) {
        return UiText.text("▶ ", CORAL)
                .append(UiText.text(key + " ", SAND))
                .append(UiText.text("· ", RAIL))
                .append(UiText.text(desc, WHITE));
    }

    public static List<UiText> wrapText(String text, String color, int maxLineLength) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        int limit = Math.max(12, maxLineLength);
        List<UiText> out = new ArrayList<>();
        String[] paragraphs = text.split("\\r?\\n");
        for (String paragraph : paragraphs) {
            String trimmed = paragraph.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] words = trimmed.split("\\s+");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                if (line.isEmpty()) {
                    line.append(word);
                } else if (line.length() + 1 + word.length() <= limit) {
                    line.append(' ').append(word);
                } else {
                    out.add(UiText.text(line.toString(), color));
                    line.setLength(0);
                    line.append(word);
                }
            }
            if (!line.isEmpty()) {
                out.add(UiText.text(line.toString(), color));
            }
        }
        return out;
    }

    private static String humanizeMaterialName(Material material) {
        String[] parts = material.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                sb.append(part.substring(1));
            }
        }
        return sb.toString();
    }
}
