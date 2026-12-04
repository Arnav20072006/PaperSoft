package com.example.papersoft;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Debug;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(AndroidJUnit4.class)
public class PdfExportBenchmark {
    private static final int IMAGE_COUNT = 8;
    private static final int WIDTH = 4000;
    private static final int HEIGHT = 3000;
    private static final int SAMPLE_MS = 25;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    @Rule public TemporaryFolder files = new TemporaryFolder(context.getCacheDir());

    @Test public void exportFixedPhotoBatch() throws Exception {
        assumeTrue("Enable with -e benchmark true",
                "true".equals(InstrumentationRegistry.getArguments().getString("benchmark")));
        List<Uri> photos = createPhotos();
        for (int run = 0; run <= 3; run++) {
            File output = files.newFile("run-" + run + ".pdf");
            measure(photos, output, run);
            try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(
                    output, ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer pdf = new PdfRenderer(descriptor)) {
                assertEquals(IMAGE_COUNT, pdf.getPageCount());
            }
        }
    }

    private void measure(List<Uri> photos, File output, int run) throws Exception {
        AtomicInteger peakPssKiB = new AtomicInteger();
        AtomicInteger samples = new AtomicInteger();
        ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor();
        try {
            sampler.scheduleAtFixedRate(() -> {
                // Query this process's total proportional set size, including native PDF memory.
                int pssKiB = (int) Debug.getPss();
                peakPssKiB.accumulateAndGet(pssKiB, Math::max);
                samples.incrementAndGet();
            }, 0, SAMPLE_MS, TimeUnit.MILLISECONDS);

            Uri destination = Uri.fromFile(output);
            long startNs = SystemClock.elapsedRealtimeNanos();
            PdfExportModel.writePdf(context.getContentResolver(), destination, photos);
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(SystemClock.elapsedRealtimeNanos() - startNs);
            sampler.shutdownNow();
            sampler.awaitTermination(5, TimeUnit.SECONDS);
            Log.i("PaperSoftBenchmark", "run=" + run + " elapsed_ms=" + elapsedMs
                    + " peak_pss_kib=" + peakPssKiB.get() + " samples=" + samples.get());
        } finally {
            sampler.shutdownNow();
        }
    }

    private List<Uri> createPhotos() throws Exception {
        List<Uri> photos = new ArrayList<>();
        int[] row = new int[WIDTH];
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        assertNotNull(bitmap);
        try {
            for (int page = 0; page < IMAGE_COUNT; page++) {
                for (int y = 0; y < HEIGHT; y++) {
                    for (int x = 0; x < WIDTH; x++) {
                        int red = (x + 3 * y + page * 29) & 255;
                        int green = (2 * x + y + page * 41) & 255;
                        int blue = (x / 8 ^ y / 8 ^ page * 19) & 255;
                        row[x] = 0xff000000 | red << 16 | green << 8 | blue;
                    }
                    bitmap.setPixels(row, 0, WIDTH, 0, y, WIDTH, 1);
                }
                File file = files.newFile("photo-" + page + ".jpg");
                try (FileOutputStream stream = new FileOutputStream(file)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)) {
                        throw new java.io.IOException("Could not create benchmark fixture " + page);
                    }
                }
                photos.add(Uri.fromFile(file));
            }
        } finally {
            bitmap.recycle();
        }
        return photos;
    }
}
