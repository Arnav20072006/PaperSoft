package com.example.papersoft;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.view.View;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 29)
public class ExportWorkflowTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();

    @Rule public TemporaryFolder files = new TemporaryFolder(context.getCacheDir());

    private Uri image() throws Exception {
        File file = files.newFile();
        Bitmap bitmap = Bitmap.createBitmap(24, 32, Bitmap.Config.ARGB_8888);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
        return Uri.fromFile(file);
    }

    private static PdfExportModel model(MainActivity activity) {
        return new ViewModelProvider(activity).get(PdfExportModel.class);
    }

    private void await(BooleanSupplier check) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 20000;
        while (!check.getAsBoolean()) {
            assertTrue("Timed out waiting for the workflow", android.os.SystemClock.elapsedRealtime() < deadline);
            Thread.sleep(50);
        }
    }

    private void onPage(ActivityScenario<MainActivity> scene, int position,
                        java.util.function.Consumer<PageAdapter.PageHolder> action) throws Exception {
        int adapterPosition = position + 1; // The editor header is the first RecyclerView item.
        scene.onActivity(a -> a.pageList.scrollToPosition(adapterPosition));
        await(() -> {
            AtomicBoolean available = new AtomicBoolean();
            scene.onActivity(a -> {
                RecyclerView.ViewHolder holder = a.pageList.findViewHolderForAdapterPosition(adapterPosition);
                if (holder instanceof PageAdapter.PageHolder) {
                    action.accept((PageAdapter.PageHolder) holder);
                    available.set(true);
                }
            });
            return available.get();
        });
    }

    // Intercept the external activity while exercising the actual launcher and result callback.
    private Intent pick(ActivityScenario<MainActivity> scenario, String action, int code, Intent result) {
        AtomicReference<Intent> launched = new AtomicReference<>();
        Instrumentation.ActivityMonitor monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!action.equals(intent.getAction())) return null;
                launched.set(intent);
                return new Instrumentation.ActivityResult(code, result);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            scenario.onActivity(a -> {
                if (Intent.ACTION_GET_CONTENT.equals(action)) a.selectImagesButton.performClick();
                else a.generatePdfButton.performClick();
            });
            instrumentation.waitForIdleSync();
            assertNotNull(launched.get());
            return launched.get();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test public void appendReorderDeleteAndCancelPreserveDraftAndLastExport() throws Exception {
        Uri first = image(), second = image(), third = image();
        Uri output = Uri.fromFile(files.newFile());
        try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            pick(scene, Intent.ACTION_GET_CONTENT, Activity.RESULT_OK, new Intent().setData(first));
            ClipData clip = ClipData.newRawUri("pages", second);
            clip.addItem(new ClipData.Item(third));
            Intent additional = new Intent();
            additional.setClipData(clip);
            pick(scene, Intent.ACTION_GET_CONTENT, Activity.RESULT_OK, additional);
            scene.onActivity(a -> assertEquals(Arrays.asList(first, second, third), model(a).pages()));
            onPage(scene, 1, page -> {
                assertEquals("Page 2", page.number.getText().toString());
                assertEquals("Move page 2 up", page.up.getContentDescription().toString());
                assertTrue(page.up.isEnabled());
                page.up.performClick();
            });
            onPage(scene, 2, page -> {
                assertEquals("Delete page 3", page.delete.getContentDescription().toString());
                page.delete.performClick();
            });
            onPage(scene, 1, page -> {
                assertEquals("Page 2", page.number.getText().toString());
                assertFalse(page.down.isEnabled());
            });
            scene.onActivity(a -> {
                assertEquals(Arrays.asList(second, first), model(a).pages());
                assertEquals(3, a.pageList.getAdapter().getItemCount()); // Two pages and the header.
                a.fileNameEditText.setText("My Notes");
            });
            Intent save = pick(scene, Intent.ACTION_CREATE_DOCUMENT, Activity.RESULT_OK, new Intent().setData(output));
            assertEquals("My Notes.pdf", save.getStringExtra(Intent.EXTRA_TITLE));
            assertEquals("application/pdf", save.getType());
            await(() -> {
                AtomicBoolean done = new AtomicBoolean();
                scene.onActivity(a -> done.set(output.equals(model(a).lastExport())));
                return done.get();
            });
            pick(scene, Intent.ACTION_GET_CONTENT, Activity.RESULT_CANCELED, null);
            pick(scene, Intent.ACTION_CREATE_DOCUMENT, Activity.RESULT_CANCELED, null);
            scene.recreate();
            scene.onActivity(a -> a.themeToggleButton.performClick());
            instrumentation.waitForIdleSync();
            scene.onActivity(a -> {
                assertEquals(Arrays.asList(second, first), model(a).pages());
                assertEquals("My Notes", a.fileNameEditText.getText().toString());
                assertEquals(output, model(a).lastExport());
                assertTrue(a.openPdfButton.isEnabled() && a.sharePdfButton.isEnabled());
                assertTrue(a.generatePdfButton.isEnabled());
            });
        }
    }

    @Test public void rotateDuringWriteThenFailAndRetry() throws Exception {
        Uri page = image(), missing = Uri.fromFile(new File(files.getRoot(), "missing"));
        Uri good = DocumentsContract.buildDocumentUri("papersoft.test", "good");
        Uri bad = DocumentsContract.buildDocumentUri("papersoft.test", "bad");
        GateProvider provider = new GateProvider(files.newFile());
        provider.attachInfo(context, null);
        ContentResolver resolver = ContentResolver.wrap(provider);
        try (ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            pick(scene, Intent.ACTION_GET_CONTENT, Activity.RESULT_OK, new Intent().setData(page));
            AtomicReference<MainActivity> before = new AtomicReference<>();
            AtomicReference<PdfExportModel> retained = new AtomicReference<>();
            AtomicInteger completions = new AtomicInteger();
            scene.onActivity(a -> {
                before.set(a);
                PdfExportModel m = model(a);
                retained.set(m);
                assertTrue(m.beginSave());
                m.phase().observeForever(phase -> {
                    if (phase == PdfExportModel.Phase.EDITING) completions.incrementAndGet();
                });
                m.destinationChosen(resolver, files.getRoot(), good,
                        () -> resolver.openOutputStream(good, "wt"));
                m.destinationChosen(resolver, files.getRoot(), bad,
                        () -> resolver.openOutputStream(bad, "wt"));
                m.append(Collections.singletonList(missing));
                m.remove(0);
                assertFalse(m.beginSave());
                assertFalse(a.generatePdfButton.isEnabled() || a.selectImagesButton.isEnabled()
                        || a.fileNameEditText.isEnabled() || a.openPdfButton.isEnabled());
            });
            assertTrue(provider.writing.await(15, TimeUnit.SECONDS));
            scene.onActivity(a -> a.setRequestedOrientation(
                    a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT
                            ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            await(() -> {
                AtomicBoolean rotated = new AtomicBoolean();
                scene.onActivity(a -> rotated.set(a != before.get()));
                return rotated.get();
            });
            scene.onActivity(a -> {
                assertSame(retained.get(), model(a));
                assertFalse(a.generatePdfButton.isEnabled());
                assertEquals(View.VISIBLE, a.exportProgress.getVisibility());
                assertTrue(a.exportProgress.isIndeterminate());
                assertEquals(1, model(a).pagesPrepared());
                assertEquals(Collections.singletonList(page), model(a).pages());
            });
            onPage(scene, 0, row -> assertFalse(row.delete.isEnabled()));
            provider.release.countDown();
            await(() -> completions.get() == 1);
            byte[] originalPdf = Files.readAllBytes(provider.file.toPath());
            assertTrue(originalPdf.length > 0);
            scene.onActivity(a -> {
                PdfExportModel m = model(a);
                assertEquals(good, m.lastExport());
                assertEquals(1, provider.opens.get());
                m.append(Collections.singletonList(missing));
                assertTrue(m.beginSave());
                m.destinationChosen(resolver, files.getRoot(), good,
                        () -> resolver.openOutputStream(good, "wt"));
            });
            await(() -> completions.get() == 2);
            assertArrayEquals(originalPdf, Files.readAllBytes(provider.file.toPath()));
            scene.onActivity(a -> {
                PdfExportModel m = model(a);
                assertTrue(m.message(), m.message().contains("page 2"));
                assertFalse(m.message().contains("incomplete"));
                assertEquals(1, provider.opens.get());
                assertEquals(0, provider.deleteRequests.get());
                assertEquals(good, m.lastExport());
                assertEquals(Arrays.asList(page, missing), m.pages());
                m.remove(1);
                assertTrue(m.beginSave());
                m.destinationChosen(resolver, files.getRoot(), bad,
                        () -> resolver.openOutputStream(bad, "wt"));
            });
            await(() -> completions.get() == 3);
            scene.onActivity(a -> assertEquals(bad, model(a).lastExport()));
        } finally {
            provider.release.countDown();
        }
    }

    // A local provider blocks the destination open until the test has rotated the editor.
    private static final class GateProvider extends ContentProvider {
        final CountDownLatch writing = new CountDownLatch(1), release = new CountDownLatch(1);
        final AtomicInteger opens = new AtomicInteger();
        final AtomicInteger deleteRequests = new AtomicInteger();
        final File file;

        GateProvider(File file) { this.file = file; }

        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            opens.incrementAndGet();
            writing.countDown();
            try {
                if (!release.await(35, TimeUnit.SECONDS)) throw new FileNotFoundException("Write timed out");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FileNotFoundException("Interrupted");
            }
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
        }
        @Override public Bundle call(String method, String arg, Bundle extras) {
            if (!"android:deleteDocument".equals(method)) throw new UnsupportedOperationException(method);
            deleteRequests.incrementAndGet();
            return new Bundle();
        }

        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] args, String order) { throw new UnsupportedOperationException(); }
        @Override public String getType(Uri u) { return "application/pdf"; }
        @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
        @Override public int delete(Uri u, String s, String[] args) { throw new UnsupportedOperationException(); }
        @Override public int update(Uri u, ContentValues v, String s, String[] args) { throw new UnsupportedOperationException(); }
    }
}
