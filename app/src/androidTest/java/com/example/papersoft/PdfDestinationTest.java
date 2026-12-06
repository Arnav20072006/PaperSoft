package com.example.papersoft;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class PdfDestinationTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final ContentResolver resolver = context.getContentResolver();

    @Rule public TemporaryFolder files = new TemporaryFolder(context.getCacheDir());

    @Test public void preparationFailureLeavesExistingPdfUntouched() throws Exception {
        File savedPdf = files.newFile();
        File staging = files.newFolder();
        Uri destination = Uri.fromFile(savedPdf);
        Uri page = image();
        Uri missing = Uri.fromFile(new File(files.getRoot(), "missing"));
        try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            scene.onActivity(activity -> model(activity).append(Collections.singletonList(page)));
            export(scene, staging, destination, () -> resolver.openOutputStream(destination, "wt"));
            byte[] originalPdf = readBytes(savedPdf);
            assertTrue(originalPdf.length > 0);
            scene.onActivity(activity -> model(activity).append(Collections.singletonList(missing)));

            export(scene, staging, destination, () -> {
                throw new AssertionError("The destination must stay unopened");
            });

            assertArrayEquals(originalPdf, readBytes(savedPdf));
            scene.onActivity(activity -> {
                PdfExportModel model = model(activity);
                assertTrue(model.message().contains("Could not read page 2"));
                assertFalse(model.message().contains("incomplete"));
                assertEquals(destination, model.lastExport());
                assertEquals(Arrays.asList(page, missing), model.pages());
                assertTrue(activity.openPdfButton.isEnabled());
                assertTrue(activity.sharePdfButton.isEnabled());
            });
        }
    }

    @Test public void destinationWriteFailureInvalidatesThatExport() throws Exception {
        checkDestinationFailure(false, true);
    }

    @Test public void destinationCloseFailureInvalidatesThatExport() throws Exception {
        checkDestinationFailure(true, true);
    }

    @Test public void destinationFailureKeepsPreviousExportAtAnotherUri() throws Exception {
        checkDestinationFailure(false, false);
    }

    private void checkDestinationFailure(boolean failOnClose, boolean replaceLastExport)
            throws Exception {
        File savedPdf = files.newFile();
        File staging = files.newFolder();
        Uri previous = Uri.fromFile(savedPdf);
        Uri destination = replaceLastExport ? previous : Uri.fromFile(files.newFile());
        Uri page = image();
        try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            scene.onActivity(activity -> model(activity).append(Collections.singletonList(page)));
            export(scene, staging, previous, () -> resolver.openOutputStream(previous, "wt"));
            byte[] originalPdf = readBytes(savedPdf);
            assertTrue(originalPdf.length > 0);

            ExportFailure failure = new ExportFailure(failOnClose);
            export(scene, staging, destination, () -> failure);
            assertTrue("Expected an attempted write", failure.bytesWritten > 0);
            assertTrue("Expected the destination stream to be closed", failure.closed);
            scene.onActivity(activity -> {
                PdfExportModel model = model(activity);
                assertTrue(model.message().contains("The destination may contain an incomplete file"));
                if (replaceLastExport) {
                    assertNull(model.lastExport());
                    assertFalse(activity.openPdfButton.isEnabled());
                    assertFalse(activity.sharePdfButton.isEnabled());
                } else {
                    assertEquals(previous, model.lastExport());
                }
                assertEquals(Collections.singletonList(page), model.pages());
                assertTrue(activity.generatePdfButton.isEnabled());
            });
            if (!replaceLastExport) assertArrayEquals(originalPdf, readBytes(savedPdf));
        }
    }

    private void export(ActivityScenario<MainActivity> scene, File staging, Uri destination,
                        PdfExportModel.DestinationStream stream) throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        scene.onActivity(activity -> {
            PdfExportModel model = model(activity);
            assertTrue(model.beginSave());
            model.phase().observe(activity, phase -> {
                if (phase == PdfExportModel.Phase.EDITING) finished.countDown();
            });
            model.destinationChosen(resolver, staging, destination, stream);
        });
        assertTrue("Export did not finish", finished.await(15, TimeUnit.SECONDS));
        String[] stagedFiles = staging.list();
        assertNotNull(stagedFiles);
        assertEquals("Staged PDFs should be removed", 0, stagedFiles.length);
    }

    private static PdfExportModel model(MainActivity activity) {
        return new ViewModelProvider(activity).get(PdfExportModel.class);
    }

    private Uri image() throws IOException {
        File file = files.newFile();
        Bitmap bitmap = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888);
        try (FileOutputStream output = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }
        return Uri.fromFile(file);
    }

    private static byte[] readBytes(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private static final class ExportFailure extends OutputStream {
        private final boolean failOnClose;
        int bytesWritten;
        boolean closed;

        ExportFailure(boolean failOnClose) {
            this.failOnClose = failOnClose;
        }

        @Override public void write(int value) throws IOException {
            bytesWritten++;
            if (!failOnClose) throw new IOException("Destination write failed");
        }

        @Override public void close() throws IOException {
            closed = true;
            if (failOnClose) throw new IOException("Destination close failed");
        }
    }
}
