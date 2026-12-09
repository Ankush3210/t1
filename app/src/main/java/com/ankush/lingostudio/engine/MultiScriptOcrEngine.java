package com.ankush.lingostudio.engine;

import android.graphics.Bitmap;
import android.graphics.Rect;

import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MultiScriptOcrEngine {

    public static class DetectedLine {
        public final Rect box;
        public final String originalText;
        public String translatedText;

        public DetectedLine(Rect box, String originalText) {
            this.box = box;
            this.originalText = originalText;
            this.translatedText = originalText;
        }
    }

    public interface OcrCallback {
        void onLinesDetected(List<DetectedLine> lines);
        void onError(String error);
    }

    private final TextRecognizer latinOcr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final TextRecognizer devanagariOcr = TextRecognition.getClient(new DevanagariTextRecognizerOptions.Builder().build());
    private final TextRecognizer koreanOcr = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
    private final TextRecognizer chineseOcr = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
    private final TextRecognizer japaneseOcr = TextRecognition.getClient(new JapaneseTextRecognizerOptions.Builder().build());

    private TextRecognizer selectRecognizer(String srcLangCode) {
        if (TranslateLanguage.HINDI.equals(srcLangCode)) return devanagariOcr;
        if (TranslateLanguage.KOREAN.equals(srcLangCode)) return koreanOcr;
        if (TranslateLanguage.CHINESE.equals(srcLangCode)) return chineseOcr;
        if (TranslateLanguage.JAPANESE.equals(srcLangCode)) return japaneseOcr;
        return latinOcr;
    }

    public void detectLines(Bitmap bitmap, String srcLangCode, OcrCallback callback) {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        TextRecognizer recognizer = selectRecognizer(srcLangCode);

        recognizer.process(image)
                .addOnSuccessListener(visionText -> {
                    List<DetectedLine> lines = new ArrayList<>();
                    for (Text.TextBlock block : visionText.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) {
                            Rect r = line.getBoundingBox();
                            String text = line.getText().trim();
                            if (r != null && !text.isEmpty() && r.width() > 6 && r.height() > 6) {
                                lines.add(new DetectedLine(r, text));
                            }
                        }
                    }
                    // Sort top-to-bottom, left-to-right for natural chart/graph reading order
                    Collections.sort(lines, (a, b) -> {
                        if (Math.abs(a.box.top - b.box.top) < 16) {
                            return Integer.compare(a.box.left, b.box.left);
                        }
                        return Integer.compare(a.box.top, b.box.top);
                    });
                    callback.onLinesDetected(lines);
                })
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void close() {
        latinOcr.close();
        devanagariOcr.close();
        koreanOcr.close();
        chineseOcr.close();
        japaneseOcr.close();
    }
}
