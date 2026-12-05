package com.example.papersoft;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS_NAME = "PaperSoftPrefs";
    private static final String KEY_NIGHT_MODE = "night_mode";
    private static final String KEY_FILENAME = "editor_filename";
    private static final String PDF_MIME_TYPE = "application/pdf";

    Button selectImagesButton;
    Button generatePdfButton;
    EditText fileNameEditText;
    Button openPdfButton;
    Button sharePdfButton;
    Button themeToggleButton;
    RecyclerView pageList;
    ProgressBar exportProgress;

    private TextView imageCountText;
    private TextView exportStatus;
    private View exportActions;
    private ActivityResultLauncher<String> savePdfPicker;
    private PdfExportModel exportModel;
    private PageAdapter pageAdapter;
    private String editFeedback;

    private SharedPreferences preferences() {
        return getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
    }

    private int themeMode() {
        return preferences().getInt(KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    private String themeLabel(int mode) {
        if (mode == AppCompatDelegate.MODE_NIGHT_YES) return getString(R.string.theme_dark);
        if (mode == AppCompatDelegate.MODE_NIGHT_NO) return getString(R.string.theme_light);
        return getString(R.string.theme_system);
    }

    private void toggleTheme() {
        int mode = themeMode();
        int next;
        if (mode == AppCompatDelegate.MODE_NIGHT_YES) {
            next = AppCompatDelegate.MODE_NIGHT_NO;
        } else if (mode == AppCompatDelegate.MODE_NIGHT_NO) {
            next = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        } else {
            next = AppCompatDelegate.MODE_NIGHT_YES;
        }
        preferences().edit().putInt(KEY_NIGHT_MODE, next).apply();
        themeToggleButton.setContentDescription(getString(R.string.theme_description, themeLabel(next)));
        AppCompatDelegate.setDefaultNightMode(next);
        Toast.makeText(this, getString(R.string.theme_changed, themeLabel(next)), Toast.LENGTH_SHORT).show();
    }

    private void openPdf() {
        Uri pdf = exportModel.lastExport();
        if (pdf == null) return;
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(pdf, PDF_MIME_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_pdf_viewer, Toast.LENGTH_LONG).show();
        }
    }

    private void sharePdf() {
        Uri pdf = exportModel.lastExport();
        if (pdf == null) return;
        Intent intent = new Intent(Intent.ACTION_SEND)
                .setType(PDF_MIME_TYPE)
                .putExtra(Intent.EXTRA_STREAM, pdf)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("PDF", pdf));
        startActivity(Intent.createChooser(intent, getString(R.string.share_pdf)));
    }

    private void generatePdf() {
        editFeedback = null;
        if (!exportModel.beginSave()) return;
        try {
            savePdfPicker.launch(PdfFileName.suggest(fileNameEditText.getText().toString()));
        } catch (ActivityNotFoundException e) {
            exportModel.destinationChosen(getContentResolver(), null);
            Toast.makeText(this, R.string.no_document_picker, Toast.LENGTH_LONG).show();
        }
    }

    private void movePage(int position, int offset) {
        int destination = position + offset;
        if (!exportModel.editing() || destination < 0 || destination >= pageAdapter.getItemCount()) return;
        exportModel.move(position, destination);
        pageAdapter.notifyItemMoved(position, destination);
        pageAdapter.refreshLabels(Math.min(position, destination), 2);
        editFeedback = getString(R.string.page_moved, position + 1, destination + 1);
        renderState();
    }

    private void deletePage(int position) {
        if (!exportModel.editing()) return;
        exportModel.remove(position);
        pageAdapter.notifyItemRemoved(position);
        int firstChanged = Math.max(0, position - 1);
        pageAdapter.refreshLabels(firstChanged, pageAdapter.getItemCount() - firstChanged);
        editFeedback = getString(R.string.page_deleted, position + 1);
        renderState();
    }

    private void renderState() {
        boolean editing = exportModel.editing();
        boolean exporting = exportModel.phase().getValue() == PdfExportModel.Phase.WRITING;
        int count = exportModel.pages().size();
        generatePdfButton.setEnabled(editing && count > 0);
        selectImagesButton.setEnabled(editing);
        fileNameEditText.setEnabled(editing);
        boolean hasExport = exportModel.lastExport() != null;
        exportActions.setVisibility(hasExport && !exporting ? View.VISIBLE : View.GONE);
        openPdfButton.setEnabled(hasExport && !exporting);
        sharePdfButton.setEnabled(hasExport && !exporting);
        pageAdapter.setEditing(editing);
        imageCountText.setText(count == 0 ? getString(R.string.editor_empty)
                : getResources().getQuantityString(R.plurals.selected_pages, count, count));
        exportProgress.setVisibility(exporting ? View.VISIBLE : View.GONE);
        String status = editFeedback != null ? editFeedback : exportModel.message();
        if (exporting) {
            int completed = exportModel.pagesPrepared();
            boolean saving = completed == count;
            exportProgress.setIndeterminate(saving);
            if (!saving) {
                exportProgress.setMax(count);
                exportProgress.setProgress(completed);
            }
            status = saving ? getString(R.string.export_saving)
                    : getString(R.string.export_progress, completed, count);
        }
        exportStatus.setVisibility(status == null ? View.GONE : View.VISIBLE);
        if (status != null && !status.contentEquals(exportStatus.getText())) exportStatus.setText(status);
    }

    private void applyInsets() {
        View root = findViewById(R.id.editorRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        boolean light = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_YES;
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(light);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightNavigationBars(light);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(themeMode());
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);
        applyInsets();

        pageList = findViewById(R.id.pageList);
        pageList.setLayoutManager(new LinearLayoutManager(this));
        View header = getLayoutInflater().inflate(R.layout.editor_header, pageList, false);
        selectImagesButton = header.findViewById(R.id.selectImagesButton);
        imageCountText = header.findViewById(R.id.imageCountText);
        fileNameEditText = header.findViewById(R.id.fileNameEditText);
        themeToggleButton = header.findViewById(R.id.themeToggleButton);
        themeToggleButton.setContentDescription(getString(R.string.theme_description, themeLabel(themeMode())));
        ViewCompat.setAccessibilityHeading(header.findViewById(R.id.editorTitle), true);
        if (savedInstanceState != null) fileNameEditText.setText(savedInstanceState.getString(KEY_FILENAME));

        generatePdfButton = findViewById(R.id.generatePdfButton);
        openPdfButton = findViewById(R.id.openPdfButton);
        sharePdfButton = findViewById(R.id.sharePdfButton);
        exportActions = findViewById(R.id.exportActions);
        exportProgress = findViewById(R.id.exportProgress);
        exportStatus = findViewById(R.id.exportStatus);

        exportModel = new ViewModelProvider(this).get(PdfExportModel.class);
        pageAdapter = new PageAdapter(getContentResolver(), exportModel.pages(),
                this::movePage, this::deletePage);
        pageList.setAdapter(new ConcatAdapter(headerAdapter(header), pageAdapter));
        renderState();
        exportModel.phase().observe(this, phase -> renderState());
        exportModel.progress().observe(this, pages -> renderState());

        savePdfPicker = registerForActivityResult(new ActivityResultContracts.CreateDocument(PDF_MIME_TYPE),
                uri -> exportModel.destinationChosen(getApplicationContext().getContentResolver(), uri));
        ActivityResultLauncher<String> imagePicker = registerForActivityResult(
                new ActivityResultContracts.GetMultipleContents(), this::appendImages);
        selectImagesButton.setOnClickListener(v -> imagePicker.launch("image/*"));
        generatePdfButton.setOnClickListener(v -> generatePdf());
        openPdfButton.setOnClickListener(v -> openPdf());
        sharePdfButton.setOnClickListener(v -> sharePdf());
        themeToggleButton.setOnClickListener(v -> toggleTheme());
    }

    private void appendImages(List<Uri> uris) {
        if (uris.isEmpty() || !exportModel.editing()) return;
        int previousSize = pageAdapter.getItemCount();
        exportModel.append(uris);
        pageAdapter.notifyItemRangeInserted(previousSize, uris.size());
        if (previousSize > 0) pageAdapter.refreshLabels(previousSize - 1, 1);
        editFeedback = null;
        renderState();
    }

    private static RecyclerView.Adapter<RecyclerView.ViewHolder> headerAdapter(View header) {
        return new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
                return new RecyclerView.ViewHolder(header) {};
            }

            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}
            @Override public int getItemCount() { return 1; }
        };
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(KEY_FILENAME, fileNameEditText.getText().toString());
    }

    @Override
    protected void onDestroy() {
        pageList.setAdapter(null);
        pageAdapter.close();
        super.onDestroy();
    }
}
