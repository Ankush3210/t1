package com.ankush.lingostudio.ui.docs;

import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.ankush.lingostudio.R;
import com.ankush.lingostudio.data.LingoDatabaseHelper;
import com.ankush.lingostudio.engine.OfflineTranslatorEngine;
import com.ankush.lingostudio.engine.SrtSubtitleParser;
import com.ankush.lingostudio.theme.ThemeEngine;
import com.google.android.material.button.MaterialButton;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class DocsSubtitleFragment extends Fragment {

    private TextView tvDocFileInfo, tvDocPreviewOutput;
    private MaterialButton btnExportTranslatedDoc;

    private ThemeEngine themeEngine;
    private LingoDatabaseHelper dbHelper;
    private OfflineTranslatorEngine translatorEngine;
    private String finalExportText = "";
    private boolean isSrtMode = false;

    private final ActivityResultLauncher<String[]> openDocLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) processImportedFile(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_docs_subtitle, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        themeEngine = new ThemeEngine(requireContext());
        dbHelper = new LingoDatabaseHelper(requireContext());
        translatorEngine = new OfflineTranslatorEngine();

        tvDocFileInfo = view.findViewById(R.id.tvDocFileInfo);
        tvDocPreviewOutput = view.findViewById(R.id.tvDocPreviewOutput);
        btnExportTranslatedDoc = view.findViewById(R.id.btnExportTranslatedDoc);

        view.findViewById(R.id.btnImportDocFile).setOnClickListener(v ->
                openDocLauncher.launch(new String[]{"text/*", "application/x-subrip", "*/*"}));

        btnExportTranslatedDoc.setOnClickListener(v -> exportTranslatedFile());
    }

    private void processImportedFile(Uri uri) {
        try (InputStream is = requireContext().getContentResolver().openInputStream(uri);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
            String raw = sb.toString();
            List<SrtSubtitleParser.SrtBlock> srtBlocks = SrtSubtitleParser.parse(raw);

            String src = themeEngine.getSrcLang();
            String dst = themeEngine.getDstLang();

            if (!srtBlocks.isEmpty()) {
                isSrtMode = true;
                tvDocFileInfo.setText("Detected SRT Subtitle (" + srtBlocks.size() + " cues) • Translating...");
                translateSrtBlocks(srtBlocks, 0, src, dst);
            } else {
                isSrtMode = false;
                tvDocFileInfo.setText("Translating text document...");
                String clipped = raw.length() > 3500 ? raw.substring(0, 3500) : raw;
                translatorEngine.translateText(clipped, src, dst, new OfflineTranslatorEngine.TextCallback() {
                    @Override
                    public void onSuccess(String translated) {
                        if (!isAdded()) return;
                        finalExportText = translated;
                        tvDocPreviewOutput.setText(translated);
                        btnExportTranslatedDoc.setEnabled(true);
                        tvDocFileInfo.setText("Document translated (" + src.toUpperCase() + " -> " + dst.toUpperCase() + ")");
                        dbHelper.insertHistory("DOC", src.toUpperCase() + "->" + dst.toUpperCase(), "Document File", translated.substring(0, Math.min(120, translated.length())));
                    }

                    @Override
                    public void onError(String message) {
                        if (isAdded()) tvDocFileInfo.setText(message);
                    }
                });
            }
        } catch (Exception e) {
            tvDocFileInfo.setText("Unable to read selected file");
        }
    }

    private void translateSrtBlocks(List<SrtSubtitleParser.SrtBlock> blocks, int idx, String src, String dst) {
        if (idx >= blocks.size() || idx >= 120) {
            if (!isAdded()) return;
            finalExportText = SrtSubtitleParser.rebuild(blocks);
            tvDocPreviewOutput.setText(finalExportText);
            btnExportTranslatedDoc.setEnabled(true);
            tvDocFileInfo.setText("SRT Subtitles Ready (" + Math.min(blocks.size(), 120) + " cues translated)");
            dbHelper.insertHistory("SRT", src.toUpperCase() + "->" + dst.toUpperCase(), "Subtitle File", blocks.get(0).translatedDialogue);
            return;
        }
        SrtSubtitleParser.SrtBlock b = blocks.get(idx);
        translatorEngine.translateText(b.dialogue, src, dst, new OfflineTranslatorEngine.TextCallback() {
            @Override
            public void onSuccess(String translated) {
                b.translatedDialogue = translated;
                translateSrtBlocks(blocks, idx + 1, src, dst);
            }

            @Override
            public void onError(String message) {
                translateSrtBlocks(blocks, idx + 1, src, dst);
            }
        });
    }

    private void exportTranslatedFile() {
        if (finalExportText.isEmpty()) return;
        String ext = isSrtMode ? ".srt" : ".txt";
        String filename = "LingoStudio_" + System.currentTimeMillis() + ext;

        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Files.FileColumns.DISPLAY_NAME, filename);
        cv.put(MediaStore.Files.FileColumns.MIME_TYPE, "text/plain");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cv.put(MediaStore.Files.FileColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/LingoStudio");
        }
        Uri uri = requireContext().getContentResolver().insert(MediaStore.Files.getContentUri("external"), cv);
        if (uri != null) {
            try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                os.write(finalExportText.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(requireContext(), "Exported to Documents/LingoStudio/" + filename, Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(requireContext(), "Export failed", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onDestroyView() {
        if (translatorEngine != null) translatorEngine.close();
        super.onDestroyView();
    }
}
