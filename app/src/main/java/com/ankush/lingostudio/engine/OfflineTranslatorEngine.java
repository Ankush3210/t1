package com.ankush.lingostudio.engine;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import java.util.List;
import java.util.Set;

public class OfflineTranslatorEngine {

    public interface TextCallback {
        void onSuccess(String translated);
        void onError(String message);
    }

    public interface BatchCallback {
        void onComplete(List<MultiScriptOcrEngine.DetectedLine> lines);
        void onError(String message);
    }

    public interface PackStatusCallback {
        void onDownloadedModels(Set<String> downloadedCodes);
    }

    private Translator currentTranslator;
    private String activePair = "";
    private final LanguageIdentifier langId = LanguageIdentification.getClient();

    private Translator getOrCreateTranslator(String src, String dst) {
        String pair = src + "->" + dst;
        if (currentTranslator == null || !pair.equals(activePair)) {
            if (currentTranslator != null) currentTranslator.close();
            TranslatorOptions options = new TranslatorOptions.Builder()
                    .setSourceLanguage(src)
                    .setTargetLanguage(dst)
                    .build();
            currentTranslator = Translation.getClient(options);
            activePair = pair;
        }
        return currentTranslator;
    }

    public void downloadPack(String src, String dst, Runnable onSuccess, TextCallback onError) {
        Translator t = getOrCreateTranslator(src, dst);
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        t.downloadModelIfNeeded(conditions)
                .addOnSuccessListener(unused -> onSuccess.run())
                .addOnFailureListener(e -> onError.onError("Connect to internet once to download offline pack."));
    }

    public void translateText(String text, String src, String dst, TextCallback callback) {
        if (text == null || text.trim().isEmpty()) {
            callback.onSuccess("");
            return;
        }
        if (src.equals(dst)) {
            callback.onSuccess(text);
            return;
        }
        Translator t = getOrCreateTranslator(src, dst);
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        t.downloadModelIfNeeded(conditions)
                .addOnSuccessListener(unused -> t.translate(text)
                        .addOnSuccessListener(callback::onSuccess)
                        .addOnFailureListener(e -> callback.onError(e.getMessage())))
                .addOnFailureListener(e -> callback.onError("Offline dictionary missing. Tap 'Get Offline Pack' once with internet."));
    }

    public void translateLinesBatch(List<MultiScriptOcrEngine.DetectedLine> lines, String src, String dst, BatchCallback callback) {
        if (lines.isEmpty()) {
            callback.onComplete(lines);
            return;
        }
        Translator t = getOrCreateTranslator(src, dst);
        DownloadConditions conditions = new DownloadConditions.Builder().build();
        t.downloadModelIfNeeded(conditions)
                .addOnSuccessListener(unused -> translateNextLine(t, lines, 0, callback))
                .addOnFailureListener(e -> callback.onError("Offline dictionary missing. Tap 'Get Offline Pack' once with internet."));
    }

    private void translateNextLine(Translator t, List<MultiScriptOcrEngine.DetectedLine> lines, int idx, BatchCallback callback) {
        if (idx >= lines.size()) {
            callback.onComplete(lines);
            return;
        }
        MultiScriptOcrEngine.DetectedLine item = lines.get(idx);
        t.translate(item.originalText)
                .addOnSuccessListener(res -> {
                    item.translatedText = res;
                    translateNextLine(t, lines, idx + 1, callback);
                })
                .addOnFailureListener(e -> translateNextLine(t, lines, idx + 1, callback));
    }

    public void detectLanguage(String text, TextCallback callback) {
        langId.identifyLanguage(text)
                .addOnSuccessListener(code -> {
                    if ("und".equals(code)) callback.onSuccess("Unknown");
                    else callback.onSuccess(LanguageRegistry.get(code).name);
                })
                .addOnFailureListener(e -> callback.onSuccess("Auto"));
    }

    public void listDownloadedModels(PackStatusCallback callback) {
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class)
                .addOnSuccessListener(models -> {
                    java.util.HashSet<String> codes = new java.util.HashSet<>();
                    for (TranslateRemoteModel m : models) {
                        codes.add(m.getLanguage());
                    }
                    callback.onDownloadedModels(codes);
                });
    }

    public void deleteModel(String langCode, Runnable onDone) {
        TranslateRemoteModel model = new TranslateRemoteModel.Builder(langCode).build();
        RemoteModelManager.getInstance().deleteDownloadedModel(model)
                .addOnSuccessListener(unused -> onDone.run())
                .addOnFailureListener(e -> onDone.run());
    }

    public void close() {
        if (currentTranslator != null) currentTranslator.close();
        langId.close();
    }
}
