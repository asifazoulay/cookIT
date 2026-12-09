package com.example.cookit_p;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.cookit_p.gemini.GeminiRecipeService;
import com.example.cookit_p.model.Recipe;
import com.google.android.material.textfield.TextInputEditText;
import com.google.gson.Gson;

import java.util.List;

/** Home tab: the "What's in the fridge?" AI recipe generator. */
public class HomeFragment extends Fragment {

    private TextInputEditText etIngredients, etMinutes;
    private TextView tvDiet, tvTitle, tvMeta;
    private Button btnGenerate, btnSave, btnCook;
    private ProgressBar progressBar;
    private View resultCard;
    private android.widget.LinearLayout ingredientsContainer, stepsContainer;

    private final GeminiRecipeService service = new GeminiRecipeService();
    private Recipe current;
    private boolean saved;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        etIngredients = v.findViewById(R.id.etIngredients);
        etMinutes = v.findViewById(R.id.etMinutes);
        tvDiet = v.findViewById(R.id.tvDiet);
        tvTitle = v.findViewById(R.id.tvTitle);
        tvMeta = v.findViewById(R.id.tvMeta);
        btnGenerate = v.findViewById(R.id.btnGenerate);
        btnSave = v.findViewById(R.id.btnSave);
        btnCook = v.findViewById(R.id.btnCook);
        progressBar = v.findViewById(R.id.progressBar);
        resultCard = v.findViewById(R.id.resultCard);
        ingredientsContainer = v.findViewById(R.id.ingredientsContainer);
        stepsContainer = v.findViewById(R.id.stepsContainer);

        btnGenerate.setOnClickListener(x -> generate());
        btnSave.setOnClickListener(x -> saveToCommunity());
        btnCook.setOnClickListener(x -> {
            if (current == null) return;
            Intent i = new Intent(requireContext(), RecipeDetailActivity.class);
            i.putExtra(Constants.EXTRA_RECIPE_JSON, new Gson().toJson(current));
            startActivity(i);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        List<String> diet = new PrefsManager(requireContext()).dietRestrictions();
        tvDiet.setText(diet.isEmpty()
                ? "אין מגבלות תזונה (אפשר להגדיר בלשונית הפרופיל)"
                : "מגבלות תזונה פעילות: " + String.join(", ", diet));
    }

    private void generate() {
        String items = String.valueOf(etIngredients.getText()).trim();
        String timeText = String.valueOf(etMinutes.getText()).trim();
        if (items.isEmpty() || timeText.isEmpty()) {
            toast("מלא מצרכים וזמן הכנה");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(timeText);
        } catch (NumberFormatException e) {
            toast("הזמן חייב להיות מספר");
            return;
        }

        progressBar.setVisibility(View.VISIBLE);
        resultCard.setVisibility(View.GONE);
        btnGenerate.setEnabled(false);

        List<String> diet = new PrefsManager(requireContext()).dietRestrictions();
        service.getRecipe(items, minutes, diet, new GeminiRecipeService.RecipeCallback() {
            @Override
            public void onSuccess(Recipe recipe) {
                if (!isAdded()) return;
                progressBar.setVisibility(View.GONE);
                btnGenerate.setEnabled(true);
                show(recipe);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                progressBar.setVisibility(View.GONE);
                btnGenerate.setEnabled(true);
                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void show(Recipe r) {
        current = r;
        saved = false;
        tvTitle.setText(r.getTitle());
        tvMeta.setText(Ui.meta(r));
        Ui.fillIngredients(ingredientsContainer, r.getIngredients());
        Ui.fillSteps(stepsContainer, r.getSteps());
        btnSave.setEnabled(true);
        btnSave.setText("שמור לקהילה");
        resultCard.setVisibility(View.VISIBLE);
    }

    private void saveToCommunity() {
        if (current == null || saved) return;
        btnSave.setEnabled(false);
        String name = new PrefsManager(requireContext()).getDisplayName();
        RecipeRepository.get().saveRecipe(current, name.isEmpty() ? "שף אנונימי" : name,
                new RecipeRepository.SaveCallback() {
                    @Override
                    public void onSuccess(String documentId) {
                        if (!isAdded()) return;
                        saved = true;
                        btnSave.setText("נשמר ✓");
                        toast("המתכון פורסם בקהילה!");
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) return;
                        btnSave.setEnabled(true);
                        Toast.makeText(requireContext(), "השמירה נכשלה: " + message,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void toast(String s) {
        Toast.makeText(requireContext(), s, Toast.LENGTH_SHORT).show();
    }
}
