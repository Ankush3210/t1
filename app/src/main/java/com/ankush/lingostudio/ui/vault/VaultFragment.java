package com.ankush.lingostudio.ui.vault;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.ankush.lingostudio.R;
import com.ankush.lingostudio.data.LingoDatabaseHelper;
import com.ankush.lingostudio.engine.LanguageRegistry;
import com.ankush.lingostudio.engine.OfflineTranslatorEngine;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VaultFragment extends Fragment {

    private RecyclerView rvVaultList;
    private EditText etVaultSearch;
    private LinearLayout flashcardDeckView;
    private TextView tvCardProgress, tvFlashcardFront, tvFlashcardBack;

    private LingoDatabaseHelper dbHelper;
    private OfflineTranslatorEngine translatorEngine;
    private Set<String> downloadedLangCodes = new HashSet<>();

    private List<LingoDatabaseHelper.PhraseEntry> phraseDeck = new ArrayList<>();
    private int currentCardIdx = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_vault, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        dbHelper = new LingoDatabaseHelper(requireContext());
        translatorEngine = new OfflineTranslatorEngine();

        rvVaultList = view.findViewById(R.id.rvVaultList);
        rvVaultList.setLayoutManager(new LinearLayoutManager(requireContext()));
        etVaultSearch = view.findViewById(R.id.etVaultSearch);
        flashcardDeckView = view.findViewById(R.id.flashcardDeckView);
        tvCardProgress = view.findViewById(R.id.tvCardProgress);
        tvFlashcardFront = view.findViewById(R.id.tvFlashcardFront);
        tvFlashcardBack = view.findViewById(R.id.tvFlashcardBack);

        view.findViewById(R.id.btnTabPacks).setOnClickListener(v -> showOfflinePacksTab());
        view.findViewById(R.id.btnTabHistory).setOnClickListener(v -> showHistoryTab(""));
        view.findViewById(R.id.btnTabFlashcards).setOnClickListener(v -> showFlashcardsTab());

        etVaultSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                showHistoryTab(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        view.findViewById(R.id.btnFlipFlashcard).setOnClickListener(v -> {
            if (!phraseDeck.isEmpty()) {
                tvFlashcardBack.setVisibility(View.VISIBLE);
                dbHelper.incrementMastery(phraseDeck.get(currentCardIdx).id);
            }
        });

        view.findViewById(R.id.btnNextFlashcard).setOnClickListener(v -> {
            if (!phraseDeck.isEmpty()) {
                currentCardIdx = (currentCardIdx + 1) % phraseDeck.size();
                renderFlashcard();
            }
        });

        showOfflinePacksTab();
    }

    private void showOfflinePacksTab() {
        etVaultSearch.setVisibility(View.GONE);
        flashcardDeckView.setVisibility(View.GONE);
        rvVaultList.setVisibility(View.VISIBLE);

        translatorEngine.listDownloadedModels(codes -> {
            if (!isAdded()) return;
            downloadedLangCodes = codes;
            String[] allCodes = LanguageRegistry.getAllCodes();

            rvVaultList.setAdapter(new RecyclerView.Adapter<RowVH>() {
                @NonNull
                @Override
                public RowVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                    View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vault_row, parent, false);
                    return new RowVH(v);
                }

                @Override
                public void onBindViewHolder(@NonNull RowVH h, int position) {
                    String code = allCodes[position];
                    LanguageRegistry.LangSpec spec = LanguageRegistry.get(code);
                    boolean installed = downloadedLangCodes.contains(code);

                    h.title.setText(spec.name + " (" + spec.scriptTag + ")");
                    h.sub.setText(installed ? "Installed (~30 MB • 100% Offline Ready)" : "Available for Offline Download (~30 MB)");
                    h.btn.setText(installed ? "Remove" : "Download");

                    h.btn.setOnClickListener(v -> {
                        if (installed) {
                            translatorEngine.deleteModel(code, () -> showOfflinePacksTab());
                        } else {
                            h.btn.setText("Downloading...");
                            translatorEngine.downloadPack("en", code,
                                    () -> showOfflinePacksTab(),
                                    err -> Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show());
                        }
                    });
                }

                @Override
                public int getItemCount() {
                    return allCodes.length;
                }
            });
        });
    }

    private void showHistoryTab(String query) {
        etVaultSearch.setVisibility(View.VISIBLE);
        flashcardDeckView.setVisibility(View.GONE);
        rvVaultList.setVisibility(View.VISIBLE);

        List<LingoDatabaseHelper.HistoryEntry> items = dbHelper.queryHistory(query);
        rvVaultList.setAdapter(new RecyclerView.Adapter<RowVH>() {
            @NonNull
            @Override
            public RowVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vault_row, parent, false);
                return new RowVH(v);
            }

            @Override
            public void onBindViewHolder(@NonNull RowVH h, int position) {
                LingoDatabaseHelper.HistoryEntry item = items.get(position);
                h.title.setText("[" + item.mode + " • " + item.langPair + "] " + item.dstText);
                h.sub.setText(item.srcText);
                h.btn.setText("Copy");
                h.btn.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(ClipData.newPlainText("History", item.dstText));
                    Toast.makeText(requireContext(), "Copied", Toast.LENGTH_SHORT).show();
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        });
    }

    private void showFlashcardsTab() {
        etVaultSearch.setVisibility(View.GONE);
        rvVaultList.setVisibility(View.GONE);
        flashcardDeckView.setVisibility(View.VISIBLE);

        phraseDeck = dbHelper.getAllPhrases();
        currentCardIdx = 0;
        renderFlashcard();
    }

    private void renderFlashcard() {
        if (phraseDeck.isEmpty()) {
            tvCardProgress.setText("0 Saved Phrases");
            tvFlashcardFront.setText("No saved phrases yet.\nSave words from Image or Text tabs to practice here.");
            tvFlashcardBack.setVisibility(View.GONE);
            return;
        }
        LingoDatabaseHelper.PhraseEntry card = phraseDeck.get(currentCardIdx);
        tvCardProgress.setText("Card " + (currentCardIdx + 1) + " / " + phraseDeck.size() + "  •  Mastery Lv." + card.mastery);
        tvFlashcardFront.setText(card.term);
        tvFlashcardBack.setText(card.translation);
        tvFlashcardBack.setVisibility(View.GONE);
    }

    static class RowVH extends RecyclerView.ViewHolder {
        final TextView title, sub;
        final MaterialButton btn;

        RowVH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tvRowTitle);
            sub = itemView.findViewById(R.id.tvRowSubtitle);
            btn = itemView.findViewById(R.id.btnRowAction);
        }
    }

    @Override
    public void onDestroyView() {
        if (translatorEngine != null) translatorEngine.close();
        super.onDestroyView();
    }
}
