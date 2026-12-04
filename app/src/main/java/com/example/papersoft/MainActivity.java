package com.example.papersoft;

import android.content.Intent;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "PaperSoftPrefs";
    private static final String KEY_NIGHT_MODE = "night_mode";

    Button selectImagesButton;
    Button generatePdfButton;
    TextView imageCountText;
    EditText fileNameEditText;

    Button openPdfButton;
    Button sharePdfButton;

    ImageButton themeToggleButton;

    ActivityResultLauncher<String> imagePicker;

    LinearLayout imageListContainer;

    private final ExecutorService previewWorker = Executors.newSingleThreadExecutor();
    private ActivityResultLauncher<String> savePdfPicker;
    private PdfExportModel exportModel;

    private void applySavedTheme() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int mode = prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    private void toggleTheme() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int currentMode = prefs.getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        int newMode;
        String toastText;

        if (currentMode == AppCompatDelegate.MODE_NIGHT_YES) {
            newMode = AppCompatDelegate.MODE_NIGHT_NO;
            toastText = "Light mode enabled";
        } else if (currentMode == AppCompatDelegate.MODE_NIGHT_NO) {
            newMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            toastText = "System default theme enabled";
        } else {
            newMode = AppCompatDelegate.MODE_NIGHT_YES;
            toastText = "Dark mode enabled";
        }

        prefs.edit().putInt(KEY_NIGHT_MODE, newMode).apply();
        AppCompatDelegate.setDefaultNightMode(newMode);
        Toast.makeText(this, toastText, Toast.LENGTH_SHORT).show();
    }

    private void openPdf() {

        Uri generatedPdf = exportModel.lastExport();
        if (generatedPdf == null) {
            return;
        }

        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(generatedPdf, "application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        try {
            startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(this, "No PDF viewer installed", Toast.LENGTH_LONG).show();
        }
    }

    private void sharePdf() {

        Uri generatedPdf = exportModel.lastExport();
        if (generatedPdf == null) {
            return;
        }

        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_STREAM, generatedPdf);
        intent.setClipData(ClipData.newRawUri("PDF", generatedPdf));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        startActivity(Intent.createChooser(intent, "Share PDF"));
    }

    private void generatePdf() {
        if (!exportModel.beginSave()) {
            return;
        }

        String name = fileNameEditText.getText().toString().trim()
                .replaceAll("[\\\\/:*?\"<>|]", "_");
        if (name.isEmpty()) {
            name = "PaperSoft_Doc";
        }
        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            name += ".pdf";
        }
        try {
            savePdfPicker.launch(name);
        } catch (android.content.ActivityNotFoundException e) {
            exportModel.destinationChosen(getContentResolver(), null);
            Toast.makeText(this, "No document picker installed", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onDestroy() {
        previewWorker.shutdownNow();
        super.onDestroy();
    }

    private void refreshImageList() {

        imageListContainer.removeAllViews();

        List<Uri> selectedImages = exportModel.pages();

        for (int i = 0; i < selectedImages.size(); i++) {

            final int position = i;

            LinearLayout row = new LinearLayout(this);
            row.setBackgroundResource(R.drawable.bg_card_shape);

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowParams.setMargins(0, 0, 0, 16);
            row.setLayoutParams(rowParams);

            row.setPadding(16, 16, 16, 16);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            ImageView imageView = new ImageView(this);
            Uri imageUri = selectedImages.get(i);
            ContentResolver resolver = getContentResolver();
            previewWorker.execute(() -> {
                try {
                    Bitmap thumbnail = PdfExportModel.decodeImage(resolver, imageUri, 240);
                    runOnUiThread(() -> {
                        if (!isDestroyed() && row.getParent() == imageListContainer) {
                            imageView.setImageBitmap(thumbnail);
                        }
                    });
                } catch (java.io.IOException | RuntimeException ignored) {
                    // Keep the row available for reordering or removal.
                }
            });
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);

            LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(120, 120);

            row.addView(imageView, imageParams);

            LinearLayout controls = new LinearLayout(this);
            controls.setOrientation(LinearLayout.VERTICAL);
            controls.setPadding(16, 0, 0, 0);

            Button upButton = new Button(this);
            upButton.setText("Up");
            upButton.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

            Button downButton = new Button(this);
            downButton.setText("Down");
            downButton.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

            Button deleteButton = new Button(this);
            deleteButton.setText("Delete");
            deleteButton.setTextColor(ContextCompat.getColor(this, R.color.outline_text));



            upButton.setOnClickListener(v -> {
                exportModel.move(position, position - 1);
                refreshImageList();
            });

            downButton.setOnClickListener(v -> {
                exportModel.move(position, position + 1);
                refreshImageList();
            });

            deleteButton.setOnClickListener(v -> {
                exportModel.remove(position);
                refreshImageList();
            });

            controls.addView(upButton);
            controls.addView(downButton);
            controls.addView(deleteButton);

            row.addView(controls);
            imageListContainer.addView(row);
        }

        renderState();
    }

    private void renderState() {
        boolean editing = exportModel.editing();
        int count = exportModel.pages().size();
        generatePdfButton.setEnabled(editing && count > 0);
        selectImagesButton.setEnabled(editing);
        fileNameEditText.setEnabled(editing);
        openPdfButton.setEnabled(exportModel.lastExport() != null);
        sharePdfButton.setEnabled(exportModel.lastExport() != null);
        for (int i = 0; i < imageListContainer.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) imageListContainer.getChildAt(i);
            LinearLayout controls = (LinearLayout) row.getChildAt(1);
            controls.getChildAt(0).setEnabled(editing && i > 0);
            controls.getChildAt(1).setEnabled(editing && i + 1 < count);
            controls.getChildAt(2).setEnabled(editing);
        }
        String status = exportModel.message();
        if (exportModel.phase().getValue() == PdfExportModel.Phase.WRITING) {
            status = "Creating PDF…";
        }
        imageCountText.setText(status == null ? getResources().getQuantityString(
                R.plurals.selected_pages, count, count) : status);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applySavedTheme();
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        selectImagesButton = findViewById(R.id.selectImagesButton);
        generatePdfButton = findViewById(R.id.generatePdfButton);
        imageCountText = findViewById(R.id.imageCountText);
        fileNameEditText = findViewById(R.id.fileNameEditText);
        imageListContainer = findViewById(R.id.imageListContainer);
        openPdfButton = findViewById(R.id.openPdfButton);
        sharePdfButton = findViewById(R.id.sharePdfButton);
        themeToggleButton = findViewById(R.id.themeToggleButton);

        exportModel = new ViewModelProvider(this).get(PdfExportModel.class);
        refreshImageList();
        exportModel.phase().observe(this, phase -> renderState());
        savePdfPicker = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/pdf"),
                uri -> exportModel.destinationChosen(getApplicationContext().getContentResolver(), uri)
        );

        imagePicker = registerForActivityResult(new ActivityResultContracts.GetMultipleContents(),
                uris -> {
                    if (!uris.isEmpty() && exportModel.editing()) {
                        exportModel.append(uris);
                        refreshImageList();
                    }
                });

        selectImagesButton.setOnClickListener(v -> imagePicker.launch("image/*"));
        generatePdfButton.setOnClickListener(v -> generatePdf());
        openPdfButton.setOnClickListener(v -> openPdf());
        sharePdfButton.setOnClickListener(v -> sharePdf());
        themeToggleButton.setOnClickListener(v -> toggleTheme());
    }
}
