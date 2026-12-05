package com.example.papersoft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import androidx.exifinterface.media.ExifInterface;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;

@RunWith(AndroidJUnit4.class)
public class PhotoOrientationTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Rule public TemporaryFolder files = new TemporaryFolder(context.getCacheDir());

    @Test public void rendersExifRotatedPhotoUprightInPdf() throws Exception {
        File output = files.newFile("upright.pdf");
        Uri input = fixture(ExifInterface.ORIENTATION_ROTATE_90);
        PdfExportModel.writePdf(context.getContentResolver(), Uri.fromFile(output),
                Collections.singletonList(input));
        try (PdfRenderer pdf = new PdfRenderer(
                ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY))) {
            assertEquals(1, pdf.getPageCount());
            try (PdfRenderer.Page page = pdf.openPage(0)) {
                Bitmap rendered = Bitmap.createBitmap(100, 142, Bitmap.Config.ARGB_8888);
                try {
                    page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    assertQuadrants(rendered, Color.BLUE, Color.RED, Color.YELLOW, Color.GREEN);
                } finally {
                    rendered.recycle();
                }
            }
        }
    }

    @Test public void previewHonorsMirroredExifOrientation() throws Exception {
        Uri input = fixture(ExifInterface.ORIENTATION_TRANSPOSE);
        Bitmap preview = PhotoDecoder.decode(context.getContentResolver(), input, 60);
        try {
            assertEquals(40, preview.getWidth());
            assertEquals(60, preview.getHeight());
            assertQuadrants(preview, Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW);
        } finally {
            preview.recycle();
        }
    }

    private Uri fixture(int orientation) throws Exception {
        File file = files.newFile("quarters.jpg");
        Bitmap bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888);
        try (FileOutputStream output = new FileOutputStream(file)) {
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint();
            paint.setColor(Color.RED);
            canvas.drawRect(0, 0, 60, 40, paint);
            paint.setColor(Color.GREEN);
            canvas.drawRect(60, 0, 120, 40, paint);
            paint.setColor(Color.BLUE);
            canvas.drawRect(0, 40, 60, 80, paint);
            paint.setColor(Color.YELLOW);
            canvas.drawRect(60, 40, 120, 80, paint);
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output));
        } finally {
            bitmap.recycle();
        }
        ExifInterface metadata = new ExifInterface(file.getPath());
        metadata.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(orientation));
        metadata.saveAttributes();
        return Uri.fromFile(file);
    }

    private static void assertQuadrants(Bitmap image, int... colors) {
        int x = image.getWidth() / 4;
        int y = image.getHeight() / 4;
        assertColor(colors[0], image.getPixel(x, y));
        assertColor(colors[1], image.getPixel(3 * x, y));
        assertColor(colors[2], image.getPixel(x, 3 * y));
        assertColor(colors[3], image.getPixel(3 * x, 3 * y));
    }

    private static void assertColor(int expected, int actual) {
        assertTrue(String.format("Expected #%08X but rendered #%08X", expected, actual),
                Math.abs(Color.red(expected) - Color.red(actual)) <= 12
                        && Math.abs(Color.green(expected) - Color.green(actual)) <= 12
                        && Math.abs(Color.blue(expected) - Color.blue(actual)) <= 12);
    }
}
