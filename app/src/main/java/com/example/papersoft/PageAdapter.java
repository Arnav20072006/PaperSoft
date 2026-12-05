package com.example.papersoft;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

final class PageAdapter extends RecyclerView.Adapter<PageAdapter.PageHolder> {
    private static final Object LABELS_ONLY = new Object();
    private static final int THUMBNAIL_EDGE = 240;
    private static final int CACHE_BYTES = 8 * 1024 * 1024;

    interface MovePage {
        void move(int position, int offset);
    }

    private final ContentResolver resolver;
    private final List<Uri> pages;
    private final MovePage move;
    private final IntConsumer delete;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor thumbnails = new ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
    private final LruCache<Uri, Bitmap> cache = new LruCache<Uri, Bitmap>(CACHE_BYTES) {
        @Override protected int sizeOf(Uri key, Bitmap thumbnail) {
            return thumbnail.getAllocationByteCount();
        }
    };
    private boolean editing = true;

    PageAdapter(ContentResolver resolver, List<Uri> pages, MovePage move, IntConsumer delete) {
        this.resolver = resolver;
        this.pages = pages;
        this.move = move;
        this.delete = delete;
    }

    @NonNull @Override
    public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.editor_page, parent, false);
        PageHolder holder = new PageHolder(row);
        holder.up.setOnClickListener(v -> actOn(holder, position -> move.move(position, -1)));
        holder.down.setOnClickListener(v -> actOn(holder, position -> move.move(position, 1)));
        holder.delete.setOnClickListener(v -> actOn(holder, delete));
        return holder;
    }

    private void actOn(PageHolder holder, IntConsumer action) {
        int position = holder.getBindingAdapterPosition();
        if (editing && position != RecyclerView.NO_POSITION) action.accept(position);
    }

    @Override
    public void onBindViewHolder(@NonNull PageHolder holder, int position) {
        bindLabels(holder, position);
        Uri uri = pages.get(position);
        cancelThumbnail(holder);
        holder.boundUri = uri;
        Bitmap cached = cache.get(uri);
        holder.thumbnail.setImageBitmap(cached);
        if (cached != null) return;

        holder.task = new FutureTask<>(() -> {
            try {
                Bitmap image = PhotoDecoder.decode(resolver, uri, THUMBNAIL_EDGE);
                if (Thread.currentThread().isInterrupted()) {
                    image.recycle();
                    return null;
                }
                cache.put(uri, image);
                main.post(() -> {
                    if (uri.equals(holder.boundUri)) holder.thumbnail.setImageBitmap(image);
                });
            } catch (IOException | RuntimeException ignored) {
                // A bad image remains in the draft so it can be removed.
            }
            return null;
        });
        thumbnails.execute(holder.task);
    }

    @Override
    public void onBindViewHolder(@NonNull PageHolder holder, int position,
                                 @NonNull List<Object> payloads) {
        if (payloads.isEmpty()) super.onBindViewHolder(holder, position, payloads);
        else bindLabels(holder, position);
    }

    private void bindLabels(PageHolder holder, int position) {
        Context context = holder.itemView.getContext();
        int number = position + 1;
        holder.number.setText(context.getString(R.string.page_number, number));
        holder.up.setContentDescription(context.getString(R.string.page_up_description, number));
        holder.down.setContentDescription(context.getString(R.string.page_down_description, number));
        holder.delete.setContentDescription(context.getString(R.string.page_delete_description, number));
        holder.up.setEnabled(editing && position > 0);
        holder.down.setEnabled(editing && position + 1 < pages.size());
        holder.delete.setEnabled(editing);
    }

    void setEditing(boolean enabled) {
        if (enabled == editing) return;
        editing = enabled;
        refreshLabels(0, getItemCount());
    }

    void refreshLabels(int first, int count) {
        if (count > 0) notifyItemRangeChanged(first, count, LABELS_ONLY);
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    @Override
    public void onViewRecycled(@NonNull PageHolder holder) {
        cancelThumbnail(holder);
        holder.thumbnail.setImageDrawable(null);
        super.onViewRecycled(holder);
    }

    private void cancelThumbnail(PageHolder holder) {
        holder.boundUri = null;
        if (holder.task != null) {
            holder.task.cancel(true);
            thumbnails.remove(holder.task);
            holder.task = null;
        }
    }

    void close() {
        thumbnails.shutdownNow();
        main.removeCallbacksAndMessages(null);
        cache.evictAll();
    }

    static final class PageHolder extends RecyclerView.ViewHolder {
        final ImageView thumbnail;
        final TextView number;
        final Button up;
        final Button down;
        final Button delete;
        Uri boundUri;
        FutureTask<Void> task;

        PageHolder(View row) {
            super(row);
            thumbnail = row.findViewById(R.id.pageThumbnail);
            number = row.findViewById(R.id.pageNumber);
            up = row.findViewById(R.id.movePageUp);
            down = row.findViewById(R.id.movePageDown);
            delete = row.findViewById(R.id.deletePage);
        }
    }
}
