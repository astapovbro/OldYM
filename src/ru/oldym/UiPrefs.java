package ru.oldym;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import java.util.Locale;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import org.json.JSONObject;
import org.json.JSONException;

final class UiPrefs {
    static final String[] CODES={"", "ru", "az", "hy", "be", "kk", "ky", "ro", "tg", "tk", "uz", "en", "uk"};
    static final String[] NAMES={"", "Русский", "Azərbaycanca", "Հայերեն", "Беларуская", "Қазақша", "Кыргызча", "Română", "Тоҷикӣ", "Türkmençe", "O‘zbekcha", "English", "Українська"};

    private UiPrefs(){}

    private static SharedPreferences settings(Context context){
        return context.getSharedPreferences("appearance",Context.MODE_PRIVATE);
    }
    static SharedPreferences.Editor edit(Context context){return settings(context).edit();}
    static boolean dark(Context context){return settings(context).getBoolean("dark",false);}
    static int selected(Context context){
        String language=settings(context).getString("language","");
        for(int i=1;i<CODES.length;i++)if(CODES[i].equals(language))return i;
        return 0;
    }
    static final class Strings {
        private final Resources resources;
        private final Locale locale;
        private final JSONObject translated;

        Strings(Context context) {
            resources = context.getResources();
            int index = selected(context);
            if (index == 0) {
                Locale system = resources.getConfiguration().locale;
                for (int i = 1; system != null && i < CODES.length; i++) {
                    if (CODES[i].equals(system.getLanguage())) { index = i; break; }
                }
            }
            locale = new Locale(index == 0 ? "ru" : CODES[index]);
            translated = index <= 1 ? null : readTranslations(context, CODES[index]);
        }

        private static JSONObject readTranslations(Context context, String code) {
            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        context.getAssets().open("locales/" + code + ".json"), "UTF-8"));
                try {
                    StringBuilder json = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) json.append(line).append('\n');
                    return new JSONObject(json.toString());
                } finally {
                    reader.close();
                }
            } catch (IOException e) {
                android.util.Log.w("OldYM", "Could not open localization " + code, e);
            } catch (JSONException e) {
                android.util.Log.w("OldYM", "Could not read localization " + code, e);
            }
            return null;
        }

        String text(int id, Object... args) {
            String value = translated == null ? null : translated.optString(resources.getResourceEntryName(id), null);
            if (value == null) value = resources.getString(id);
            return args.length == 0 ? value : String.format(locale, value, args);
        }
    }
}
