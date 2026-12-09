package com.example.cookit_p;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.cookit_p.model.Ingredient;
import com.example.cookit_p.model.Recipe;

import java.util.List;
import java.util.Locale;

public final class Ui {
    private Ui() {}

    /** Keeps content out from under the status / navigation bars (edge-to-edge). */
    public static void applyInsets(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
    }

    public static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static String meta(Recipe r) {
        String cat = r.getCategory() == null ? "" : " · " + r.getCategory();
        return "⏱ " + r.getPrepTimeMinutes() + " דק׳" + cat;
    }

    public static String ratingText(Recipe r) {
        if (r.getRatingCount() == 0) return "אין דירוגים עדיין";
        return String.format(Locale.US, "⭐ %.1f (%d)", r.getRatingAvg(), r.getRatingCount());
    }

    /** Fills a container with "• name - amount" lines. */
    public static void fillIngredients(ViewGroup container, List<Ingredient> list) {
        container.removeAllViews();
        if (list == null) return;
        for (Ingredient i : list) {
            String amount = (i.getAmount() == null || i.getAmount().isEmpty()) ? "" : " - " + i.getAmount();
            container.addView(line(container.getContext(), "• " + i.getName() + amount));
        }
    }

    /** Fills a container with numbered steps. */
    public static void fillSteps(ViewGroup container, List<String> steps) {
        container.removeAllViews();
        if (steps == null) return;
        for (int n = 0; n < steps.size(); n++) {
            container.addView(line(container.getContext(), (n + 1) + ". " + steps.get(n)));
        }
    }

    private static TextView line(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(15);
        tv.setTextColor(c.getColor(R.color.text_main));
        tv.setLineSpacing(Ui.dp(c, 2), 1f);
        tv.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
        return tv;
    }
}
