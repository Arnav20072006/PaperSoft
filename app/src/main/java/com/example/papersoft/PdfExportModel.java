package com.example.papersoft;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

public class PdfExportModel extends ViewModel {
    private static final String TAG = "PaperSoftExport";
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MAX_IMAGE_EDGE = 2048;

    enum Phase { EDITING, CHOOSING_DESTINATION, WRITING }

    private final SavedStateHandle saved;
    private final ArrayList<Uri> pages;
    private final MutableLiveData<Phase> phase;
    private final MutableLiveData<Integer> progress = new MutableLiveData<>(0);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private String message;

    public PdfExportModel(SavedStateHandle saved) {
        this.saved = saved;
        ArrayList<Uri> restored = saved.get("pages");
        pages = restored == null ? new ArrayList<>() : new ArrayList<>(restored);
        phase = new MutableLiveData<>(Boolean.TRUE.equals(saved.get("choosing"))
                ? Phase.CHOOSING_DESTINATION : Phase.EDITING);
    }

    LiveData<Phase> phase() { return phase; }
    LiveData<Integer> progress() { return progress; }
    int pagesPrepared() { return progress.getValue(); }
    boolean editing() { return phase.getValue() == Phase.EDITING; }
    List<Uri> pages() { return Collections.unmodifiableList(pages); }
    Uri lastExport() { return saved.get("lastExport"); }
    String message() { return message; }

    void append(List<Uri> additions) {
        if (!editing() || additions.isEmpty()) return;
        pages.addAll(additions);
        draftChanged();
    }

    void move(int from, int to) {
        if (!editing()) return;
        pages.add(to, pages.remove(from));
        draftChanged();
    }

    void remove(int index) {
        if (!editing()) return;
        pages.remove(index);
        draftChanged();
    }

    private void draftChanged() {
        saved.set("pages", new ArrayList<>(pages));
        message = null;
    }

    boolean beginSave() {
        if (!editing() || pages.isEmpty()) return false;
        saved.set("choosing", true);
        phase.setValue(Phase.CHOOSING_DESTINATION);
        return true;
    }

    void destinationChosen(ContentResolver resolver, Uri destination) {
        if (phase.getValue() != Phase.CHOOSING_DESTINATION) return;
        saved.set("choosing", false);
        if (destination == null) {
            phase.setValue(Phase.EDITING);
            return;
        }

        List<Uri> snapshot = new ArrayList<>(pages);
        progress.setValue(0);
        phase.setValue(Phase.WRITING);
        worker.execute(() -> {
            try {
                writePdf(resolver, destination, snapshot, progress::postValue);
                main.post(() -> {
                    saved.set("lastExport", destination);
                    message = "PDF saved";
                    phase.setValue(Phase.EDITING);
                });
            } catch (IOException | RuntimeException failure) {
                Log.w(TAG, "Could not export PDF", failure);
                boolean removed = false;
                try {
                    removed = DocumentsContract.deleteDocument(resolver, destination);
                } catch (IOException | RuntimeException cleanupFailure) {
                    Log.w(TAG, "Could not remove failed export", cleanupFailure);
                }
                String reason = failure instanceof PageReadException
                        ? failure.getMessage() : "Could not write PDF.";
                String error = reason + (removed ? "" : " The destination may contain an incomplete file.");
                main.post(() -> {
                    message = error;
                    phase.setValue(Phase.EDITING);
                });
            }
        });
    }

    private static final class PageReadException extends IOException {
        PageReadException(int page, Exception cause) {
            super("Could not read page " + page + ". Replace the image and try again.", cause);
        }
    }

    static void writePdf(ContentResolver resolver, Uri destination, List<Uri> images)
            throws IOException {
        writePdf(resolver, destination, images, completed -> {});
    }

    private static void writePdf(ContentResolver resolver, Uri destination, List<Uri> images,
                                 IntConsumer pagePrepared) throws IOException {
        if (images.isEmpty()) {
            throw new IOException("No images selected");
        }

        PdfDocument document = new PdfDocument();
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        try {
            for (int index = 0; index < images.size(); index++) {
                Bitmap bitmap;
                try {
                    bitmap = PhotoDecoder.decode(resolver, images.get(index), MAX_IMAGE_EDGE);
                } catch (IOException | RuntimeException e) {
                    throw new PageReadException(index + 1, e);
                }
                try {
                    PdfDocument.Page page = document.startPage(
                            new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1)
                                    .create());
                    try {
                        float scale = Math.min((float) PAGE_WIDTH / bitmap.getWidth(),
                                (float) PAGE_HEIGHT / bitmap.getHeight());
                        float width = bitmap.getWidth() * scale;
                        float height = bitmap.getHeight() * scale;
                        float left = (PAGE_WIDTH - width) / 2f;
                        float top = (PAGE_HEIGHT - height) / 2f;
                        page.getCanvas().drawBitmap(bitmap, null,
                                new RectF(left, top, left + width, top + height), paint);
                    } finally {
                        document.finishPage(page);
                    }
                } finally {
                    bitmap.recycle();
                }
                pagePrepared.accept(index + 1);
            }
            try (OutputStream output = resolver.openOutputStream(destination, "wt")) {
                if (output == null) {
                    throw new IOException("Could not open PDF destination");
                }
                document.writeTo(output);
            }
        } finally {
            document.close();
        }
    }

    @Override
    protected void onCleared() {
        worker.shutdown();
    }

}
