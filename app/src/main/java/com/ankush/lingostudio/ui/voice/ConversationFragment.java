package com.ankush.lingostudio.ui.voice;

import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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
import com.ankush.lingostudio.engine.OfflineTranslatorEngine;
import com.ankush.lingostudio.theme.ThemeEngine;

import java.util.ArrayList;
import java.util.Locale;

public class ConversationFragment extends Fragment {

    private LinearLayout partnerHalfCard;
    private TextView tvPartnerOutput, tvMyOutput;
    private EditText etQuickChat;

    private ThemeEngine themeEngine;
    private LingoDatabaseHelper dbHelper;
    private OfflineTranslatorEngine translatorEngine;
    private TextToSpeech tts;
    private boolean isPartnerFlipped = false;
    private boolean listeningForPartner = false;

    private final ActivityResultLauncher<Intent> speechLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getData() != null) {
                    ArrayList<String> matches = res.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        handleSpokenText(matches.get(0), listeningForPartner);
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_conversation, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        themeEngine = new ThemeEngine(requireContext());
        dbHelper = new LingoDatabaseHelper(requireContext());
        translatorEngine = new OfflineTranslatorEngine();
        tts = new TextToSpeech(requireContext(), status -> {});

        partnerHalfCard = view.findViewById(R.id.partnerHalfCard);
        tvPartnerOutput = view.findViewById(R.id.tvPartnerOutput);
        tvMyOutput = view.findViewById(R.id.tvMyOutput);
        etQuickChat = view.findViewById(R.id.etQuickChat);

        view.findViewById(R.id.btnFlipPartnerView).setOnClickListener(v -> {
            isPartnerFlipped = !isPartnerFlipped;
            partnerHalfCard.setRotation(isPartnerFlipped ? 180f : 0f);
        });

        view.findViewById(R.id.btnMySpeakMic).setOnClickListener(v -> startVoiceCapture(false));
        view.findViewById(R.id.btnPartnerSpeakMic).setOnClickListener(v -> startVoiceCapture(true));

        view.findViewById(R.id.btnSendQuickChat).setOnClickListener(v -> {
            String msg = etQuickChat.getText().toString().trim();
            if (!msg.isEmpty()) {
                etQuickChat.setText("");
                handleSpokenText(msg, false);
            }
        });
    }

    private void startVoiceCapture(boolean isPartner) {
        listeningForPartner = isPartner;
        String lang = isPartner ? themeEngine.getDstLang() : themeEngine.getSrcLang();
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Voice service unavailable; use text input box", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleSpokenText(String spoken, boolean fromPartner) {
        String src = fromPartner ? themeEngine.getDstLang() : themeEngine.getSrcLang();
        String dst = fromPartner ? themeEngine.getSrcLang() : themeEngine.getDstLang();

        if (fromPartner) tvPartnerOutput.setText(spoken);
        else tvMyOutput.setText(spoken);

        translatorEngine.translateText(spoken, src, dst, new OfflineTranslatorEngine.TextCallback() {
            @Override
            public void onSuccess(String translated) {
                if (!isAdded()) return;
                if (fromPartner) tvMyOutput.setText(translated);
                else tvPartnerOutput.setText(translated);

                dbHelper.insertHistory("VOICE", src.toUpperCase() + "->" + dst.toUpperCase(), spoken, translated);
                if (tts != null) {
                    tts.setLanguage(new Locale(dst));
                    tts.speak(translated, TextToSpeech.QUEUE_FLUSH, null, "conv_tts");
                }
            }

            @Override
            public void onError(String message) {
                if (isAdded()) Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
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
