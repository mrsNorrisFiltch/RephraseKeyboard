package com.rephrase.keyboard;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class SettingsActivity extends Activity {
    private static final String[] IDS = {Ai.GEMINI, Ai.CLAUDE, Ai.CUSTOM};
    private static final String[] NAMES = {"Google Gemini", "Anthropic Claude", "Other (OpenAI-compatible)"};

    private SharedPreferences prefs;
    private LinearLayout page;
    private EditText key, model, url, extra;
    private String provider;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        provider = prefs.getString("provider", Ai.GEMINI);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);

        label("1. Turn the keyboard on");
        button("Enable Rephrase Keyboard", new View.OnClickListener() {
            public void onClick(View v) { startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)); }
        });
        button("Switch to it", new View.OnClickListener() {
            public void onClick(View v) {
                ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
            }
        });

        label("2. Choose the AI service");
        RadioGroup group = new RadioGroup(this);
        for (int i = 0; i < IDS.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setText(NAMES[i]);
            b.setId(i + 1);
            group.addView(b);
            if (IDS[i].equals(provider)) group.check(i + 1);
        }
        page.addView(group);

        label("API key");
        key = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        label("Model");
        model = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        label("Address (only for Other), full URL ending in /chat/completions");
        url = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        label("Your style preference (optional), e.g. \"use British spelling\"");
        extra = field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        url.setText(prefs.getString("url", ""));
        extra.setText(prefs.getString("extra", ""));
        load();

        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            public void onCheckedChanged(RadioGroup g, int id) {
                save();
                provider = IDS[id - 1];
                load();
                save();
            }
        });
        button("Save", new View.OnClickListener() {
            public void onClick(View v) {
                save();
                Toast.makeText(SettingsActivity.this, "Saved", Toast.LENGTH_SHORT).show();
            }
        });

        label("3. Try it here");
        field(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        label("Pressing Rephrase sends the text in the current box (or your selection) to the service you chose. "
                + "Nothing is sent while you type.");
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    private void load() {
        key.setText(prefs.getString("key_" + provider, ""));
        model.setText(prefs.getString("model_" + provider, Ai.defaultModel(provider)));
    }

    private void save() {
        prefs.edit()
                .putString("provider", provider)
                .putString("key_" + provider, key.getText().toString().trim())
                .putString("model_" + provider, model.getText().toString().trim())
                .putString("url", url.getText().toString().trim())
                .putString("extra", extra.getText().toString().trim())
                .apply();
    }

    private void label(String text) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(16);
        v.setPadding(0, 28, 0, 6);
        page.addView(v);
    }

    private EditText field(int type) {
        EditText e = new EditText(this);
        e.setInputType(type);
        page.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    private void button(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(click);
        page.addView(b, new LinearLayout.LayoutParams(-1, -2));
    }
}
