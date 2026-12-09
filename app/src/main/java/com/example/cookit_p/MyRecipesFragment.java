package com.example.cookit_p;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.cookit_p.model.Recipe;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

/** "My recipes": favorites and recipes I published, both live from Firestore. */
public class MyRecipesFragment extends Fragment {

    private final RecipeRepository repo = RecipeRepository.get();
    private RecipeListController list;
    private TextView tvEmpty;
    private MaterialButtonToggleGroup toggle;
    private ListenerRegistration reg;
    private boolean started;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_my_recipes, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        tvEmpty = v.findViewById(R.id.tvEmpty);
        toggle = v.findViewById(R.id.toggleGroup);
        list = new RecipeListController(this, v.findViewById(R.id.rvRecipes), tvEmpty);
        toggle.addOnButtonCheckedListener((g, id, checked) -> {
            if (checked) attach();
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        list.start();
        attach();
    }

    @Override
    public void onStop() {
        super.onStop();
        started = false;
        list.stop();
        detach();
    }

    private void detach() {
        if (reg != null) {
            reg.remove();
            reg = null;
        }
    }

    private void attach() {
        if (!started) return;
        detach();
        boolean favorites = toggle.getCheckedButtonId() == R.id.btnFavorites;
        tvEmpty.setText(favorites
                ? "עוד אין מועדפים. לחץ על הלב בכרטיס מתכון כדי להוסיף!"
                : "עוד לא פרסמת מתכונים. לחץ על 'מתכון חדש' כדי להתחיל.");
        RecipeRepository.RecipesListener l = new RecipeRepository.RecipesListener() {
            @Override
            public void onRecipes(List<Recipe> recipes) {
                if (isAdded()) list.submit(recipes);
            }

            @Override
            public void onError(String message) {
                if (isAdded()) Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
            }
        };
        reg = favorites ? repo.listenFavoriteRecipes(l) : repo.listenMyRecipes(l);
    }
}
