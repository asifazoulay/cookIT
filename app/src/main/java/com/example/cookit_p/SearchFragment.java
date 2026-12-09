package com.example.cookit_p;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cookit_p.model.Recipe;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

/**
 * Community feed + search. Without a text query the feed is a live Firestore listener
 * (SnapshotListener) filtered by category / prep time; with a query it searches by ingredients.
 * The chosen filters are remembered in SharedPreferences.
 */
public class SearchFragment extends Fragment {

    private final RecipeRepository repo = RecipeRepository.get();
    private PrefsManager prefs;
    private RecipeListController list;
    private TextInputEditText etSearch;
    private TextView tvEmpty;
    private ChipGroup chipsCategory, chipsTime;

    private String category = "";
    private int maxMinutes = 0;
    private ListenerRegistration feedReg;
    private boolean started;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_search, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        prefs = new PrefsManager(requireContext());
        category = prefs.getFilterCategory();
        maxMinutes = prefs.getFilterMaxMinutes();

        etSearch = v.findViewById(R.id.etSearch);
        tvEmpty = v.findViewById(R.id.tvEmpty);
        chipsCategory = v.findViewById(R.id.chipsCategory);
        chipsTime = v.findViewById(R.id.chipsTime);
        list = new RecipeListController(this, v.findViewById(R.id.rvRecipes), tvEmpty);

        buildCategoryChips();
        buildTimeChips();

        etSearch.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                reload();
                return true;
            }
            return false;
        });
    }

    private void buildCategoryChips() {
        chipsCategory.removeAllViews();
        addChip(chipsCategory, "הכל", category.isEmpty(), () -> setCategory(""));
        for (String c : Constants.CATEGORIES) {
            addChip(chipsCategory, c, c.equals(category), () -> setCategory(c));
        }
    }

    private void buildTimeChips() {
        chipsTime.removeAllViews();
        for (int m : Constants.TIME_FILTERS) {
            String label = m == 0 ? "כל זמן" : "עד " + m + " דק׳";
            addChip(chipsTime, label, m == maxMinutes, () -> setMaxMinutes(m));
        }
    }

    private void addChip(ChipGroup group, String text, boolean checked, Runnable onSelected) {
        Chip chip = new Chip(requireContext());
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setOnClickListener(x -> onSelected.run());
        group.addView(chip);
    }

    private void setCategory(String c) {
        category = c;
        prefs.setFilterCategory(c);
        reload();
    }

    private void setMaxMinutes(int m) {
        maxMinutes = m;
        prefs.setFilterMaxMinutes(m);
        reload();
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        list.start();
        reload();
    }

    @Override
    public void onStop() {
        super.onStop();
        started = false;
        list.stop();
        removeFeed();
    }

    private void removeFeed() {
        if (feedReg != null) {
            feedReg.remove();
            feedReg = null;
        }
    }

    private void reload() {
        if (!started) return;
        removeFeed();
        String query = String.valueOf(etSearch.getText()).trim();
        if (query.isEmpty()) {
            feedReg = repo.listenFeed(category, maxMinutes, new RecipeRepository.RecipesListener() {
                @Override
                public void onRecipes(List<Recipe> recipes) {
                    if (isAdded()) list.submit(recipes);
                }

                @Override
                public void onError(String message) {
                    if (isAdded()) Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                }
            });
        } else {
            List<String> names = new ArrayList<>();
            for (String s : query.split("[,،]")) if (!s.trim().isEmpty()) names.add(s.trim());
            repo.searchByIngredients(names).addOnSuccessListener(result -> {
                if (!isAdded()) return;
                List<Recipe> filtered = new ArrayList<>();
                for (Recipe r : result) {
                    boolean okCat = category.isEmpty() || category.equals(r.getCategory());
                    boolean okTime = maxMinutes == 0 || r.getPrepTimeMinutes() <= maxMinutes;
                    if (okCat && okTime) filtered.add(r);
                }
                list.submit(filtered);
            }).addOnFailureListener(e -> {
                if (isAdded()) Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
            });
        }
    }
}
