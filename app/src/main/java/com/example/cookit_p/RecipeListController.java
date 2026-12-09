package com.example.cookit_p;

import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cookit_p.model.Recipe;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

/** Shared glue for any screen that shows a RecyclerView of recipes (feed, search, my recipes). */
public class RecipeListController {

    private final Fragment fragment;
    private final RecyclerView rv;
    private final View emptyView;
    private final RecipeAdapter adapter;
    private final RecipeRepository repo = RecipeRepository.get();
    private ListenerRegistration favReg;

    public RecipeListController(Fragment fragment, RecyclerView rv, View emptyView) {
        this.fragment = fragment;
        this.rv = rv;
        this.emptyView = emptyView;
        this.adapter = new RecipeAdapter(new RecipeAdapter.Listener() {
            @Override
            public void onClick(Recipe recipe) {
                if (recipe.getId() == null) return;
                Intent i = new Intent(fragment.requireContext(), RecipeDetailActivity.class);
                i.putExtra(Constants.EXTRA_RECIPE_ID, recipe.getId());
                fragment.startActivity(i);
            }

            @Override
            public void onFavorite(Recipe recipe, boolean add) {
                if (recipe.getId() == null) return;
                repo.setFavorite(recipe, add).addOnFailureListener(e ->
                        Toast.makeText(fragment.requireContext(),
                                "שגיאה: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
        rv.setAdapter(adapter);
    }

    /** Call from the fragment's onStart. */
    public void start() {
        boolean grid = new PrefsManager(fragment.requireContext()).isGridMode();
        rv.setLayoutManager(grid
                ? new GridLayoutManager(fragment.requireContext(), 2)
                : new LinearLayoutManager(fragment.requireContext()));
        stop();
        if (repo.uid() != null) favReg = repo.listenFavoriteIds(adapter::setFavoriteIds);
    }

    /** Call from the fragment's onStop. */
    public void stop() {
        if (favReg != null) {
            favReg.remove();
            favReg = null;
        }
    }

    public void submit(List<Recipe> list) {
        adapter.submitList(new ArrayList<>(list));
        emptyView.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
