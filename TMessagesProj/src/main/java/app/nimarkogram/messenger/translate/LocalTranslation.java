package app.nimarkogram.messenger.translate;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

import org.telegram.messenger.ApplicationLoader;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class LocalTranslation {
    private static final String ENABLED_KEY = "extras_localTranslate";

    private LocalTranslation() {}

    private static SharedPreferences preferences() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nimarkoconfig", Context.MODE_PRIVATE);
    }

    public static boolean isEnabled() {
        return preferences().getBoolean(ENABLED_KEY, false);
    }

    public static void setEnabled(boolean enabled) {
        preferences().edit().putBoolean(ENABLED_KEY, enabled).apply();
    }

    public static void translate(String text, String target, BooleanSupplier isCurrent,
                                 Consumer<String> success, Runnable failure) {
        String targetCode = target == null ? null : TranslateLanguage.fromLanguageTag(target.replace('_', '-'));
        if (targetCode == null || text.trim().isEmpty()) {
            failure.run();
            return;
        }

        LanguageIdentifier identifier = LanguageIdentification.getClient();
        identifier.identifyLanguage(text).addOnCompleteListener(detected -> {
            identifier.close();
            if (!isCurrent.getAsBoolean()) {
                return;
            }
            String source = detected.isSuccessful() ? TranslateLanguage.fromLanguageTag(detected.getResult()) : null;
            if (source == null) {
                failure.run();
            } else if (source.equals(targetCode)) {
                success.accept(text);
            } else {
                Translator translator = Translation.getClient(new TranslatorOptions.Builder()
                        .setSourceLanguage(source).setTargetLanguage(targetCode).build());
                translator.downloadModelIfNeeded()
                        .onSuccessTask(unused -> isCurrent.getAsBoolean()
                                ? translator.translate(text) : Tasks.<String>forCanceled())
                        .addOnCompleteListener(result -> {
                            translator.close();
                            if (!isCurrent.getAsBoolean()) {
                                return;
                            }
                            if (result.isSuccessful()) {
                                success.accept(result.getResult());
                            } else {
                                failure.run();
                            }
                        });
            }
        });
    }
}
