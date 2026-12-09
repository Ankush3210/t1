package com.ankush.lingostudio.ui.text;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.ankush.lingostudio.R;
import com.ankush.lingostudio.data.LingoDatabaseHelper;
import com.ankush.lingostudio.engine.OfflineTranslatorEngine;
import com.ankush.lingostudio.theme.ThemeEngine;

import java.util.Locale;

public class TextStudioFragment extends Fragment {

    private EditText etSourceText;
    private TextView tvDetectedLang, tvCharCount, tvTargetResult, tvWordBreakdown;

    private ThemeEngine themeEngine;
    private LingoDatabaseHelper dbHelper;
    private OfflineTranslatorEngine translatorEngine;
    private TextToSpeech tts;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_text_studio, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        themeEngine = new ThemeEngine(requireContext());
        dbHelper = new LingoDatabaseHelper(requireContext());
        translatorEngine = new OfflineTranslatorEngine();

        etSourceText = view.findViewById(R.id.etSourceText);
        tvDetectedLang = view.findViewById(R.id.tvDetectedLang);
        tvCharCount = view.findViewById(R.id.tvCharCount);
        tvTargetResult = view.findViewById(R.id.tvTargetResult);
        tvWordBreakdown = view.findViewById(R.id.tvWordBreakdown);

        tts = new TextToSpeech(requireContext(), status -> {});

        etSourceText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                tvCharCount.setText(s.length() + " chars");
                if (s.length() >= 4) {
                    translatorEngine.detectLanguage(s.toString(), lang -> {
                        if (isAdded()) tvDetectedLang.setText("DETECTED: " + lang.toUpperCase());
                    });
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        view.findViewById(R.id.btnPasteText).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence clip = cm.getPrimaryClip().getItemAt(0).getText();
                if (clip != null) etSourceText.setText(clip.toString());
            }
        });

        view.findViewById(R.id.btnClearText).setOnClickListener(v -> {
            etSourceText.setText("");
            tvTargetResult.setText("Translated output appears here...");
            tvWordBreakdown.setText("Translate a sentence to inspect individual word meanings.");
        });

        view.findViewById(R.id.btnTranslateNow).setOnClickListener(v -> runTranslation());

        view.findViewById(R.id.btnSpeakNormal).setOnClickListener(v -> speakOut(1.0f));
        view.findViewById(R.id.btnSpeakSlow).setOnClickListener(v -> speakOut(0.7f));

        view.findViewById(R.id.btnCopyTranslation).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Translation", tvTargetResult.getText().toString()));
            Toast.makeText(requireContext(), "Copied", Toast.LENGTH_SHORT).show();
        });

        view.findViewById(R.id.btnSaveTextVault).setOnClickListener(v -> {
            String src = etSourceText.getText().toString().trim();
            String dst = tvTargetResult.getText().toString().trim();
            if (!src.isEmpty()) {
                dbHelper.insertPhrase(src, dst);
                Toast.makeText(requireContext(), "Saved to Flashcard Vault", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void runTranslation() {
        String input = etSourceText.getText().toString().trim();
        if (input.isEmpty()) return;

        String src = themeEngine.getSrcLang();
        String dst = themeEngine.getDstLang();
        tvTargetResult.setText("Translating offline...");

        translatorEngine.translateText(input, src, dst, new OfflineTranslatorEngine.TextCallback() {
            @Override
            public void onSuccess(String translated) {
                if (!isAdded()) return;
                tvTargetResult.setText(translated);
                dbHelper.insertHistory("TEXT", src.toUpperCase() + "->" + dst.toUpperCase(), input, translated);
                buildWordGlossary(input, src, dst);
            }

            @Override
            public void onError(String message) {
                if (isAdded()) tvTargetResult.setText(message);
            }
        });
    }

    private void buildWordGlossary(String input, String src, String dst) {
        String[] tokens = input.split("\\s+");
        int limit = Math.min(tokens.length, 6);
        StringBuilder sb = new StringBuilder();
        tvWordBreakdown.setText("Analyzing word glossary...");
        translateTokenAt(tokens, 0, limit, src, dst, sb);
    }

    private void translateTokenAt(String[] tokens, int idx, int limit, String src, String dst, StringBuilder sb) {
        if (idx >= limit) {
            if (isAdded()) tvWordBreakdown.setText(sb.toString().trim());
            return;
        }
        String clean = tokens[idx].replaceAll("[^\\p{L}\\p{N}]", "");
        if (clean.isEmpty()) {
            translateTokenAt(tokens, idx + 1, limit, src, dst, sb);
            return;
        }
        translatorEngine.translateText(clean, src, dst, new OfflineTranslatorEngine.TextCallback() {
            @Override
            public void onSuccess(String wordTrans) {
                sb.append("• ").append(clean).append("  ->  ").append(wordTrans).append("\n");
                translateTokenAt(tokens, idx + 1, limit, src, dst, sb);
            }

            @Override
            public void onError(String message) {
                translateTokenAt(tokens, idx + 1, limit, src, dst, sb);
            }
        });
    }

    private void speakOut(float rate) {
        String out = tvTargetResult.getText().toString();
        if (out.isEmpty() || tts == null) return;
        tts.setLanguage(new Locale(themeEngine.getDstLang()));
        tts.setSpeechRate(rate);
        tts.speak(out, TextToSpeech.QUEUE_FLUSH, null, "lingo_tts");
    }

    @Override
    public void onDestroyView() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (translatorEngine != null) translatorEngine.close();
        super.onDestroyView();
    }
}
