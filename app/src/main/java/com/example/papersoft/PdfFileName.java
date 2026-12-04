package com.example.papersoft;

import java.util.Locale;

final class PdfFileName {
    private PdfFileName() {}

    static String suggest(String input) {
        String name = input.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.isEmpty()) {
            return "PaperSoft_Doc.pdf";
        }
        return name.toLowerCase(Locale.ROOT).endsWith(".pdf") ? name : name + ".pdf";
    }
}
