package com.ankush.lingostudio.ui.main;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.ankush.lingostudio.R;
import com.ankush.lingostudio.engine.LanguageRegistry;
import com.ankush.lingostudio.theme.ThemeEngine;
import com.ankush.lingostudio.ui.docs.DocsSubtitleFragment;
import com.ankush.lingostudio.ui.floating.FloatingBubbleService;
import com.ankush.lingostudio.ui.image.ImageStudioFragment;
import com.ankush.lingostudio.ui.text.TextStudioFragment;
import com.ankush.lingostudio.ui.vault.VaultFragment;
import com.ankush.lingostudio.ui.voice.ConversationFragment;

public class MainActivity extends AppCompatActivity {

    private ThemeEngine themeEngine;
    private LinearLayout rootLayout, bottomNavBar;
    private TextView tvAppBrand, btnSrcLang, btnDstLang;
    private TextView tvNavImage, tvNavText, tvNavVoice, tvNavDocs, tvNavVault;
    private int activeTab = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        themeEngine = new ThemeEngine(this);

        rootLayout = findViewById(R.id.rootLayout);
        bottomNavBar = findViewById(R.id.bottomNavBar);
        tvAppBrand = findViewById(R.id.tvAppBrand);
        btnSrcLang = findViewById(R.id.btnSrcLang);
        btnDstLang = findViewById(R.id.btnDstLang);

        tvNavImage = findViewById(R.id.tvNavImage);
        tvNavText = findViewById(R.id.tvNavText);
        tvNavVoice = findViewById(R.id.tvNavVoice);
        tvNavDocs = findViewById(R.id.tvNavDocs);
        tvNavVault = findViewById(R.id.tvNavVault);

        refreshLanguageLabels();
        applyThemeColors();

        btnSrcLang.setOnClickListener(v -> openLanguagePicker(true));
        btnDstLang.setOnClickListener(v -> openLanguagePicker(false));

        findViewById(R.id.btnSwapLangs).setOnClickListener(v -> {
            String s = themeEngine.getSrcLang();
            String d = themeEngine.getDstLang();
            themeEngine.setLanguages(d, s);
            refreshLanguageLabels();
            Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
            if (f instanceof ImageStudioFragment) {
                ((ImageStudioFragment) f).onLanguagePairChanged();
            }
        });

        findViewById(R.id.btnThemeSwitcher).setOnClickListener(v -> openThemePicker());
        findViewById(R.id.btnFloatingBubble).setOnClickListener(v -> toggleFloatingBubble());

        findViewById(R.id.navImage).setOnClickListener(v -> switchTab(0, null));
        findViewById(R.id.navText).setOnClickListener(v -> switchTab(1, null));
        findViewById(R.id.navVoice).setOnClickListener(v -> switchTab(2, null));
        findViewById(R.id.navDocs).setOnClickListener(v -> switchTab(3, null));
        findViewById(R.id.navVault).setOnClickListener(v -> switchTab(4, null));

        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String type = intent.getType();
            if (type != null && type.startsWith("image/")) {
                Uri uri;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    uri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
                } else {
                    uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
                }
                if (uri != null) {
                    Bundle args = new Bundle();
                    args.putString("shared_uri", uri.toString());
                    switchTab(0, args);
                    return;
                }
            } else if ("text/plain".equals(type)) {
                switchTab(1, null);
                return;
            }
        }
        switchTab(0, null);
    }

    private void switchTab(int index, Bundle args) {
        activeTab = index;
        Fragment frag;
        if (index == 0) frag = new ImageStudioFragment();
        else if (index == 1) frag = new TextStudioFragment();
        else if (index == 2) frag = new ConversationFragment();
        else if (index == 3) frag = new DocsSubtitleFragment();
        else frag = new VaultFragment();

        if (args != null) frag.setArguments(args);
        getSupportFragmentManager().beginTransaction().replace(R.id.fragmentContainer, frag).commit();
        updateBottomNavHighlights();
    }

    private void updateBottomNavHighlights() {
        ThemeEngine.Palette p = themeEngine.current();
        TextView[] labels = {tvNavImage, tvNavText, tvNavVoice, tvNavDocs, tvNavVault};
        for (int i = 0; i < labels.length; i++) {
            labels[i].setTextColor(i == activeTab ? p.accent : p.textSecondary);
        }
    }

    private void refreshLanguageLabels() {
        btnSrcLang.setText(LanguageRegistry.get(themeEngine.getSrcLang()).name);
        btnDstLang.setText(LanguageRegistry.get(themeEngine.getDstLang()).name);
    }

    private void applyThemeColors() {
        ThemeEngine.Palette p = themeEngine.current();
        rootLayout.setBackgroundColor(p.bgCanvas);
        bottomNavBar.setBackgroundColor(p.bgCard);
        tvAppBrand.setTextColor(p.textPrimary);
        btnSrcLang.setTextColor(p.textPrimary);
        btnDstLang.setTextColor(p.accent);
        updateBottomNavHighlights();
    }

    private void openLanguagePicker(boolean isSource) {
        String[] codes = LanguageRegistry.getAllCodes();
        String[] names = LanguageRegistry.getAllDisplayNames();
        new AlertDialog.Builder(this)
                .setTitle(isSource ? "Select Source Language" : "Select Target Language")
                .setItems(names, (d, which) -> {
                    String chosen = codes[which];
                    if (isSource) themeEngine.setLanguages(chosen, themeEngine.getDstLang());
                    else themeEngine.setLanguages(themeEngine.getSrcLang(), chosen);
                    refreshLanguageLabels();
                    Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                    if (f instanceof ImageStudioFragment) {
                        ((ImageStudioFragment) f).onLanguagePairChanged();
                    }
                })
                .show();
    }

    private void openThemePicker() {
        new AlertDialog.Builder(this)
                .setTitle("Select Studio Theme")
                .setItems(themeEngine.getAllNames(), (d, which) -> {
                    themeEngine.setThemeId(which);
                    applyThemeColors();
                    Toast.makeText(this, "Theme applied", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void toggleFloatingBubble() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            Toast.makeText(this, "Allow 'Display over other apps' for floating bubble", Toast.LENGTH_LONG).show();
            return;
        }
        startService(new Intent(this, FloatingBubbleService.class));
        Toast.makeText(this, "Floating Translation Bubble active", Toast.LENGTH_SHORT).show();
    }
}
