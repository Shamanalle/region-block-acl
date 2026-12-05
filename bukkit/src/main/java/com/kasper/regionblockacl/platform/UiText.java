package com.kasper.regionblockacl.platform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Platform-neutral immutable rich-text AST rendered natively by {@link PaperPlatformUi} or {@link SpigotPlatformUi}.
 */
public final class UiText {

    public enum ClickAction {
        RUN_COMMAND,
        SUGGEST_COMMAND,
        OPEN_URL,
        COPY_TO_CLIPBOARD
    }

    private static final UiText EMPTY = new UiText("", null, null, null, null, null, null, null, null, List.of());

    private final String text;
    private final String translationKey;
    private final String translationFallback;
    private final String hexColor;
    private final Boolean bold;
    private final Boolean italic;
    private final ClickAction clickAction;
    private final String clickValue;
    private final UiText hoverText;
    private final List<UiText> children;

    private UiText(
            String text,
            String translationKey,
            String translationFallback,
            String hexColor,
            Boolean bold,
            Boolean italic,
            ClickAction clickAction,
            String clickValue,
            UiText hoverText,
            List<UiText> children
    ) {
        this.text = text;
        this.translationKey = translationKey;
        this.translationFallback = translationFallback;
        this.hexColor = hexColor;
        this.bold = bold;
        this.italic = italic;
        this.clickAction = clickAction;
        this.clickValue = clickValue;
        this.hoverText = hoverText;
        this.children = children;
    }

    public static UiText empty() {
        return EMPTY;
    }

    public static UiText text(String content) {
        return text(content, null);
    }

    public static UiText text(String content, String hexColor) {
        return new UiText(content == null ? "" : content, null, null, hexColor, null, null, null, null, null, List.of());
    }

    public static UiText translatable(String translationKey, String fallbackText, String hexColor) {
        return new UiText(
                null,
                translationKey == null ? "" : translationKey,
                fallbackText,
                hexColor,
                null,
                null,
                null,
                null,
                null,
                List.of()
        );
    }

    public UiText append(UiText child) {
        if (child == null) {
            return this;
        }
        List<UiText> next = new ArrayList<>(this.children.size() + 1);
        next.addAll(this.children);
        next.add(child);
        return new UiText(
                text, translationKey, translationFallback, hexColor,
                bold, italic, clickAction, clickValue, hoverText,
                Collections.unmodifiableList(next)
        );
    }

    public UiText append(String content, String color) {
        return append(UiText.text(content, color));
    }

    public UiText bold(boolean value) {
        return new UiText(
                text, translationKey, translationFallback, hexColor,
                value, italic, clickAction, clickValue, hoverText, children
        );
    }

    public UiText italic(boolean value) {
        return new UiText(
                text, translationKey, translationFallback, hexColor,
                bold, value, clickAction, clickValue, hoverText, children
        );
    }

    public UiText clickRun(String command) {
        return withClick(ClickAction.RUN_COMMAND, command);
    }

    public UiText clickSuggest(String command) {
        return withClick(ClickAction.SUGGEST_COMMAND, command);
    }

    public UiText clickUrl(String url) {
        return withClick(ClickAction.OPEN_URL, url);
    }

    public UiText clickCopy(String copyValue) {
        return withClick(ClickAction.COPY_TO_CLIPBOARD, copyValue);
    }

    public UiText hover(UiText hover) {
        return new UiText(
                text, translationKey, translationFallback, hexColor,
                bold, italic, clickAction, clickValue, hover, children
        );
    }

    public UiText hover(String content, String color) {
        return hover(UiText.text(content, color));
    }

    private UiText withClick(ClickAction action, String value) {
        return new UiText(
                text, translationKey, translationFallback, hexColor,
                bold, italic, action, value, hoverText, children
        );
    }

    public boolean isTranslatable() {
        return translationKey != null;
    }

    public String text() {
        return text;
    }

    public String translationKey() {
        return translationKey;
    }

    public String translationFallback() {
        return translationFallback;
    }

    public String hexColor() {
        return hexColor;
    }

    public Boolean bold() {
        return bold;
    }

    public Boolean italic() {
        return italic;
    }

    public ClickAction clickAction() {
        return clickAction;
    }

    public String clickValue() {
        return clickValue;
    }

    public UiText hoverText() {
        return hoverText;
    }

    public List<UiText> children() {
        return children;
    }

    public String toPlainText() {
        StringBuilder sb = new StringBuilder();
        appendPlain(sb);
        return sb.toString();
    }

    private void appendPlain(StringBuilder sb) {
        if (translationKey != null) {
            sb.append(translationFallback != null && !translationFallback.isEmpty() ? translationFallback : translationKey);
        } else if (text != null) {
            sb.append(text);
        }
        for (UiText child : children) {
            child.appendPlain(sb);
        }
    }
}
