package com.example.papersoft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;

@RunWith(AndroidJUnit4.class)
public class PdfExportTest {
    @Test
    public void exportsLargeImagesInTheSelectedOrder() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File red = File.createTempFile("red", ".png", context.getCacheDir());
        File blue = File.createTempFile("blue", ".png", context.getCacheDir());
        File pdf = File.createTempFile("export", ".pdf", context.getCacheDir());
        try {
            writeImage(red, Color.RED);
            writeImage(blue, Color.BLUE);

            PdfExportModel.writePdf(context.getContentResolver(), Uri.fromFile(pdf),
                    Arrays.asList(Uri.fromFile(blue), Uri.fromFile(red)));

            PdfRenderer renderer = new PdfRenderer(
                    ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY));
            try {
                assertEquals(2, renderer.getPageCount());
                assertPageColor(renderer, 0, Color.BLUE);
                assertPageColor(renderer, 1, Color.RED);
            } finally {
                renderer.close();
            }
        } finally {
            red.delete();
            blue.delete();
            pdf.delete();
        }
    }

    private void writeImage(File destination, int color) throws Exception {
        Bitmap image = Bitmap.createBitmap(4096, 1024, Bitmap.Config.ARGB_8888);
        try (FileOutputStream output = new FileOutputStream(destination)) {
            image.eraseColor(color);
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            image.recycle();
        }
    }

    private void assertPageColor(PdfRenderer renderer, int index, int expected) {
        try (PdfRenderer.Page page = renderer.openPage(index)) {
            Bitmap rendered = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            try {
                page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                assertEquals(expected, rendered.getPixel(32, 32));
            } finally {
                rendered.recycle();
            }
        }
    }
}
