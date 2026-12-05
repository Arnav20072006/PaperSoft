package com.example.papersoft;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Test APK activity with a separate app UID to verify VIEW and SEND URI grants. */
public final class PdfAttachmentActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        Uri pdf = Intent.ACTION_SEND.equals(intent.getAction())
                ? intent.getParcelableExtra(Intent.EXTRA_STREAM) : intent.getData();

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        TextView result = new TextView(this);
        layout.addView(result);
        setContentView(layout);

        try (ParcelFileDescriptor descriptor = getContentResolver().openFileDescriptor(pdf, "r");
             PdfRenderer renderer = new PdfRenderer(descriptor)) {
            StringBuilder details = new StringBuilder();
            for (int i = 0; i < renderer.getPageCount(); i++) {
                try (PdfRenderer.Page page = renderer.openPage(i)) {
                    Bitmap image = Bitmap.createBitmap(90, 128, Bitmap.Config.ARGB_8888);
                    image.eraseColor(Color.WHITE);
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    details.append(String.format(Locale.ROOT, " #%06X",
                            image.getPixel(45, 64) & 0xffffff));
                    ImageView preview = new ImageView(this);
                    preview.setImageBitmap(image);
                    layout.addView(preview);
                }
            }
            String summary = intent.getAction() + " rendered " + renderer.getPageCount()
                    + " pages:" + details;
            result.setText(summary);
            Log.i("PaperSoftReceiver", summary);
        } catch (Exception failure) {
            result.setText("Unable to read PDF");
            Log.e("PaperSoftReceiver", "Unable to read PDF", failure);
        }
    }
}
