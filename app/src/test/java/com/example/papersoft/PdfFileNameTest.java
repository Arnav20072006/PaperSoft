package com.example.papersoft;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PdfFileNameTest {
    @Test public void usesDefaultForBlankName() {
        assertEquals("PaperSoft_Doc.pdf", PdfFileName.suggest("   "));
    }

    @Test public void sanitizesForbiddenCharactersAndAppendsExtension() {
        assertEquals("Notes_ Week 1.pdf", PdfFileName.suggest("  Notes: Week 1  "));
    }

    @Test public void retainsExistingExtensionRegardlessOfCase() {
        assertEquals("Notes.PdF", PdfFileName.suggest("Notes.PdF"));
    }
}
