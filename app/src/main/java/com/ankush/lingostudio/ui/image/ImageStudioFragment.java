package com.ankush.lingostudio.ui.image;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.ankush.lingostudio.R;
import com.ankush.lingostudio.data.LingoDatabaseHelper;
import com.ankush.lingostudio.engine.LanguageRegistry;
import com.ankush.lingostudio.engine.MultiScriptOcrEngine;
import com.ankush.lingostudio.engine.OfflineTranslatorEngine;
import com.ankush.lingostudio.engine.SmartInpaintRenderer;
import com.ankush.lingostudio.theme.ThemeEngine;
import com.google.android.material.button.MaterialButton;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class ImageStudioFragment extends Fragment {

    private ZoomableCanvasView zoomCanvas;
    private LinearLayout emptyCanvasGuide, boxInspectorCard;
    private TextView tvImageStatus, tvInspectedOrig, tvInspectedTrans;
    private MaterialButton btnSaveTranslatedImg, btnShareTranslatedImg;

    private ThemeEngine themeEngine;
    private LingoDatabaseHelper dbHelper;
    private MultiScriptOcrEngine ocrEngine;
    private OfflineTranslatorEngine translatorEngine;

    private Uri activeImageUri;
    private Bitmap originalBitmap;
    private Bitmap translatedBitmap;
    private List<MultiScriptOcrEngine.DetectedLine> currentLines = new ArrayList<>();
    private MultiScriptOcrEngine.DetectedLine inspectedLine;
    private boolean inspectOutlineMode = false;

    private final ActivityResultLauncher<String> pickGalleryLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) loadAndTranslateImage(uri);
            });

    private final ActivityResultLauncher<Void> takePhotoLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), bmp -> {
                if (bmp != null) {
                    Bitmap mutable = bmp.copy(Bitmap.Config.ARGB_8888, true);
                    runPipelineOnBitmap(mutable);
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_image_studio, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        themeEngine = new ThemeEngine(requireContext());
        dbHelper = new LingoDatabaseHelper(requireContext());
        ocrEngine = new MultiScriptOcrEngine();
        translatorEngine = new OfflineTranslatorEngine();

        zoomCanvas = view.findViewById(R.id.zoomCanvas);
        emptyCanvasGuide = view.findViewById(R.id.emptyCanvasGuide);
        boxInspectorCard = view.findViewById(R.id.boxInspectorCard);
        tvImageStatus = view.findViewById(R.id.tvImageStatus);
        tvInspectedOrig = view.findViewById(R.id.tvInspectedOrig);
        tvInspectedTrans = view.findViewById(R.id.tvInspectedTrans);
        btnSaveTranslatedImg = view.findViewById(R.id.btnSaveTranslatedImg);
        btnShareTranslatedImg = view.findViewById(R.id.btnShareTranslatedImg);

        view.findViewById(R.id.btnPickGallery).setOnClickListener(v -> pickGalleryLauncher.launch("image/*"));
        view.findViewById(R.id.btnCaptureCam).setOnClickListener(v -> takePhotoLauncher.launch(null));

        view.findViewById(R.id.btnModeFull).setOnClickListener(v -> {
            inspectOutlineMode = false;
            rerenderOverlay();
            zoomCanvas.setInteractionMode(ZoomableCanvasView.MODE_FULL);
            tvImageStatus.setText("Mode: Full On-Image Overlay (Pinch to zoom)");
        });

        view.findViewById(R.id.btnModeSplit).setOnClickListener(v -> {
            zoomCanvas.setInteractionMode(ZoomableCanvasView.MODE_SPLIT);
            tvImageStatus.setText("Mode: Drag vertical slider to compare Before / After");
        });

        view.findViewById(R.id.btnModeRub).setOnClickListener(v -> {
            zoomCanvas.setInteractionMode(ZoomableCanvasView.MODE_RUB);
            tvImageStatus.setText("Mode: Rub your finger over any graph label to translate it");
        });

        view.findViewById(R.id.btnModeInspect).setOnClickListener(v -> {
            inspectOutlineMode = true;
            rerenderOverlay();
            zoomCanvas.setInteractionMode(ZoomableCanvasView.MODE_INSPECT);
            tvImageStatus.setText("Mode: Tap any highlighted text box on the image to inspect");
        });

        view.findViewById(R.id.btnDownloadPackImg).setOnClickListener(v -> {
            String src = themeEngine.getSrcLang();
            String dst = themeEngine.getDstLang();
            tvImageStatus.setText("Downloading " + LanguageRegistry.get(src).name + " -> " + LanguageRegistry.get(dst).name + " offline pack...");
            translatorEngine.downloadPack(src, dst,
                    () -> tvImageStatus.setText("Offline pack ready (" + src.toUpperCase() + " -> " + dst.toUpperCase() + ")"),
                    err -> tvImageStatus.setText(err));
        });

        zoomCanvas.setBoxTapListener(line -> {
            inspectedLine = line;
            tvInspectedOrig.setText("Original: " + line.originalText);
            tvInspectedTrans.setText(line.translatedText);
            boxInspectorCard.setVisibility(View.VISIBLE);
        });

        view.findViewById(R.id.btnCopyBox).setOnClickListener(v -> {
            if (inspectedLine != null) {
                ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Label", inspectedLine.translatedText));
                Toast.makeText(requireContext(), "Copied", Toast.LENGTH_SHORT).show();
            }
        });

        view.findViewById(R.id.btnSaveBoxPhrase).setOnClickListener(v -> {
            if (inspectedLine != null) {
                dbHelper.insertPhrase(inspectedLine.originalText, inspectedLine.translatedText);
                Toast.makeText(requireContext(), "Saved to Vocabulary Vault", Toast.LENGTH_SHORT).show();
            }
        });

        view.findViewById(R.id.btnCloseInspector).setOnClickListener(v -> boxInspectorCard.setVisibility(View.GONE));

        btnSaveTranslatedImg.setOnClickListener(v -> {
            if (translatedBitmap != null) {
                Uri saved = savePng(translatedBitmap);
                Toast.makeText(requireContext(), saved != null ? "Saved to Pictures/LingoStudio" : "Save failed", Toast.LENGTH_SHORT).show();
            }
        });

        btnShareTranslatedImg.setOnClickListener(v -> {
            if (translatedBitmap != null) {
                Uri saved = savePng(translatedBitmap);
                if (saved != null) {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("image/png");
                    share.putExtra(Intent.EXTRA_STREAM, saved);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(share, "Share Translated Image"));
                }
            }
        });

        if (getArguments() != null && getArguments().containsKey("shared_uri")) {
            String u = getArguments().getString("shared_uri");
            if (u != null) loadAndTranslateImage(Uri.parse(u));
        }
    }

    public void onLanguagePairChanged() {
        if (originalBitmap != null) {
            runPipelineOnBitmap(originalBitmap);
        }
    }

    public void loadAndTranslateImage(Uri uri) {
        activeImageUri = uri;
        try {
            Bitmap raw;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.Source src = ImageDecoder.createSource(requireContext().getContentResolver(), uri);
                raw = ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setMutableRequired(true);
                });
            } else {
                raw = MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), uri);
            }
            runPipelineOnBitmap(raw.copy(Bitmap.Config.ARGB_8888, true));
        } catch (Exception e) {
            tvImageStatus.setText("Could not open image");
        }
    }

    private void runPipelineOnBitmap(Bitmap bmp) {
        originalBitmap = bmp;
        emptyCanvasGuide.setVisibility(View.GONE);
        boxInspectorCard.setVisibility(View.GONE);
        zoomCanvas.setBitmaps(originalBitmap, null, null);

        String src = themeEngine.getSrcLang();
        String dst = themeEngine.getDstLang();
        tvImageStatus.setText("Detecting text & graph labels (" + LanguageRegistry.get(src).scriptTag + ")...");

        ocrEngine.detectLines(originalBitmap, src, new MultiScriptOcrEngine.OcrCallback() {
            @Override
            public void onLinesDetected(List<MultiScriptOcrEngine.DetectedLine> lines) {
                if (!isAdded()) return;
                currentLines = lines;
                if (lines.isEmpty()) {
                    tvImageStatus.setText("No text found for " + LanguageRegistry.get(src).name);
                    return;
                }
                tvImageStatus.setText("Translating " + lines.size() + " detected labels offline...");
                translatorEngine.translateLinesBatch(lines, src, dst, new OfflineTranslatorEngine.BatchCallback() {
                    @Override
                    public void onComplete(List<MultiScriptOcrEngine.DetectedLine> translatedLines) {
                        if (!isAdded()) return;
                        currentLines = translatedLines;
                        rerenderOverlay();
                        btnSaveTranslatedImg.setEnabled(true);
                        btnShareTranslatedImg.setEnabled(true);
                        tvImageStatus.setText("Overlay complete (" + translatedLines.size() + " labels • " + src.toUpperCase() + " -> " + dst.toUpperCase() + ")");

                        StringBuilder summarySrc = new StringBuilder();
                        StringBuilder summaryDst = new StringBuilder();
                        for (int i = 0; i < Math.min(5, translatedLines.size()); i++) {
                            if (i > 0) {
                                summarySrc.append(" | ");
                                summaryDst.append(" | ");
                            }
                            summarySrc.append(translatedLines.get(i).originalText);
                            summaryDst.append(translatedLines.get(i).translatedText);
                        }
                        dbHelper.insertHistory("IMAGE", src.toUpperCase() + "->" + dst.toUpperCase(), summarySrc.toString(), summaryDst.toString());
                    }

                    @Override
                    public void onError(String message) {
                        if (isAdded()) tvImageStatus.setText(message);
                    }
                });
            }

            @Override
            public void onError(String error) {
                if (isAdded()) tvImageStatus.setText("OCR Error: " + error);
            }
        });
    }

    private void rerenderOverlay() {
        if (originalBitmap == null || currentLines.isEmpty()) return;
        translatedBitmap = SmartInpaintRenderer.renderFullOverlay(originalBitmap, currentLines, inspectOutlineMode);
        zoomCanvas.setBitmaps(originalBitmap, translatedBitmap, currentLines);
    }

    private Uri savePng(Bitmap bmp) {
        String name = "LingoStudio_" + System.currentTimeMillis() + ".png";
        ContentValues cv = new ContentValues();
        cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/LingoStudio");
        }
        Uri uri = requireContext().getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
        if (uri != null) {
            try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                if (bmp.compress(Bitmap.CompressFormat.PNG, 100, os)) return uri;
            } catch (Exception ignored) {}
        }
        return null;
    }

    @Override
    public void onDestroyView() {
        if (ocrEngine != null) ocrEngine.close();
        if (translatorEngine != null) translatorEngine.close();
        super.onDestroyView();
    }
}
