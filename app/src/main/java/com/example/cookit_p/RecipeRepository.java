package com.example.cookit_p;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.cookit_p.model.Ingredient;
import com.example.cookit_p.model.Recipe;
import com.example.cookit_p.model.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Single access point to Firestore.
 * Collections: users/{uid}, recipes/{id}, users/{uid}/favorites/{recipeId}, recipes/{id}/ratings/{uid}.
 * Queries are designed to need no composite indexes.
 */
public class RecipeRepository {

    public interface SaveCallback {
        void onSuccess(String documentId);
        void onError(String message);
    }

    public interface RecipesListener {
        void onRecipes(List<Recipe> recipes);
        void onError(String message);
    }

    private static RecipeRepository instance;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public static synchronized RecipeRepository get() {
        if (instance == null) instance = new RecipeRepository();
        return instance;
    }

    // ---------- Auth / Users ----------

    /** Signs in anonymously if needed and makes sure users/{uid} exists. */
    public Task<FirebaseUser> ensureSignedIn() {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            return Tasks.forResult(auth.getCurrentUser());
        }
        return auth.signInAnonymously().continueWith(t -> {
            FirebaseUser u = t.getResult().getUser();
            if (u != null) {
                db.collection("users").document(u.getUid())
                        .set(new User("שף " + u.getUid().substring(0, 4)));
            }
            return u;
        });
    }

    @Nullable
    public String uid() {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        return u == null ? null : u.getUid();
    }

    public Task<DocumentSnapshot> getUser() {
        return db.collection("users").document(uid()).get();
    }

    public Task<Void> updateDisplayName(String name) {
        Map<String, Object> m = new HashMap<>();
        m.put("displayName", name);
        return db.collection("users").document(uid()).set(m, com.google.firebase.firestore.SetOptions.merge());
    }

    // ---------- Recipes ----------

    public void saveRecipe(Recipe recipe, String authorName, SaveCallback callback) {
        recipe.setAuthorId(uid());
        recipe.setAuthorName(authorName);
        recipe.setCreatedAt(new Date());
        List<String> names = new ArrayList<>();
        if (recipe.getIngredients() != null) {
            for (Ingredient i : recipe.getIngredients()) {
                if (i.getName() != null && !i.getName().trim().isEmpty()) {
                    names.add(i.getName().toLowerCase(Locale.ROOT).trim());
                }
            }
        }
        recipe.setIngredientNames(names);
        db.collection("recipes")
                .add(recipe)
                .addOnSuccessListener(ref -> callback.onSuccess(ref.getId()))
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    /**
     * Live community feed. Category / time filtering is done by Firestore queries:
     *  - category only  -> whereEqualTo(category)
     *  - time only      -> whereLessThanOrEqualTo(prepTimeMinutes)
     *  - both           -> category query + time filter applied on the result
     *  - none           -> orderBy(createdAt desc)
     * The result is always sorted newest-first.
     */
    public ListenerRegistration listenFeed(@Nullable String category, int maxMinutes,
                                           @NonNull RecipesListener l) {
        Query q = db.collection("recipes");
        boolean hasCat = category != null && !category.isEmpty();
        if (hasCat) {
            q = q.whereEqualTo("category", category);
        } else if (maxMinutes > 0) {
            q = q.whereLessThanOrEqualTo("prepTimeMinutes", maxMinutes);
        } else {
            q = q.orderBy("createdAt", Query.Direction.DESCENDING).limit(200);
        }
        final boolean filterTimeLocally = hasCat && maxMinutes > 0;
        return q.addSnapshotListener((snap, e) -> {
            if (e != null) { l.onError(e.getMessage()); return; }
            if (snap == null) return;
            List<Recipe> list = snap.toObjects(Recipe.class);
            if (filterTimeLocally) {
                List<Recipe> filtered = new ArrayList<>();
                for (Recipe r : list) if (r.getPrepTimeMinutes() <= maxMinutes) filtered.add(r);
                list = filtered;
            }
            sortNewestFirst(list);
            l.onRecipes(list);
        });
    }

    /** Recipes that contain at least one of the given ingredients (Firestore allows up to 10). */
    public Task<List<Recipe>> searchByIngredients(List<String> names) {
        List<String> lower = new ArrayList<>();
        for (String n : names) {
            String t = n.toLowerCase(Locale.ROOT).trim();
            if (!t.isEmpty()) lower.add(t);
        }
        if (lower.isEmpty()) return Tasks.forResult(new ArrayList<>());
        if (lower.size() > 10) lower = lower.subList(0, 10);
        return db.collection("recipes")
                .whereArrayContainsAny("ingredientNames", lower)
                .get()
                .continueWith(t -> {
                    List<Recipe> list = t.getResult().toObjects(Recipe.class);
                    sortNewestFirst(list);
                    return list;
                });
    }

    public ListenerRegistration listenMyRecipes(@NonNull RecipesListener l) {
        return db.collection("recipes").whereEqualTo("authorId", uid())
                .addSnapshotListener((snap, e) -> {
                    if (e != null) { l.onError(e.getMessage()); return; }
                    if (snap == null) return;
                    List<Recipe> list = snap.toObjects(Recipe.class);
                    sortNewestFirst(list);
                    l.onRecipes(list);
                });
    }

    public ListenerRegistration listenRecipe(String id, @NonNull Consumer<Recipe> cb) {
        return db.collection("recipes").document(id).addSnapshotListener((doc, e) -> {
            if (e != null || doc == null || !doc.exists()) return;
            cb.accept(doc.toObject(Recipe.class));
        });
    }

    // ---------- Favorites (= likes) ----------

    public Task<Void> setFavorite(Recipe r, boolean add) {
        DocumentReference fav = db.collection("users").document(uid())
                .collection("favorites").document(r.getId());
        DocumentReference rec = db.collection("recipes").document(r.getId());
        return db.runBatch(b -> {
            if (add) {
                Map<String, Object> m = new HashMap<>();
                m.put("recipeId", r.getId());
                m.put("addedAt", new Date());
                b.set(fav, m);
                b.update(rec, "likesCount", FieldValue.increment(1));
            } else {
                b.delete(fav);
                b.update(rec, "likesCount", FieldValue.increment(-1));
            }
        });
    }

    /** Live set of the current user's favorite recipe ids. */
    public ListenerRegistration listenFavoriteIds(@NonNull Consumer<List<String>> cb) {
        return db.collection("users").document(uid()).collection("favorites")
                .addSnapshotListener((snap, e) -> {
                    if (e != null || snap == null) return;
                    List<String> ids = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) ids.add(d.getId());
                    cb.accept(ids);
                });
    }

    /** Live list of the current user's favorite recipes. */
    public ListenerRegistration listenFavoriteRecipes(@NonNull RecipesListener l) {
        return listenFavoriteIds(ids -> {
            if (ids.isEmpty()) { l.onRecipes(new ArrayList<>()); return; }
            List<Task<QuerySnapshot>> tasks = new ArrayList<>();
            for (int i = 0; i < ids.size(); i += 10) {
                List<String> chunk = ids.subList(i, Math.min(i + 10, ids.size()));
                tasks.add(db.collection("recipes").whereIn(FieldPath.documentId(), chunk).get());
            }
            Tasks.whenAllSuccess(tasks).addOnSuccessListener(results -> {
                List<Recipe> all = new ArrayList<>();
                for (Object o : results) all.addAll(((QuerySnapshot) o).toObjects(Recipe.class));
                sortNewestFirst(all);
                l.onRecipes(all);
            }).addOnFailureListener(e -> l.onError(e.getMessage()));
        });
    }

    // ---------- Rating ----------

    /** One rating per user per recipe; keeps ratingAvg / ratingCount up to date atomically. */
    public Task<Void> rateRecipe(String recipeId, int stars) {
        DocumentReference rec = db.collection("recipes").document(recipeId);
        DocumentReference mine = rec.collection("ratings").document(uid());
        return db.runTransaction(tx -> {
            DocumentSnapshot recSnap = tx.get(rec);
            DocumentSnapshot mySnap = tx.get(mine);
            double avg = recSnap.getDouble("ratingAvg") == null ? 0 : recSnap.getDouble("ratingAvg");
            long count = recSnap.getLong("ratingCount") == null ? 0 : recSnap.getLong("ratingCount");
            double sum = avg * count;
            if (mySnap.exists() && mySnap.getLong("stars") != null) {
                sum -= mySnap.getLong("stars");
            } else {
                count++;
            }
            sum += stars;
            Map<String, Object> upd = new HashMap<>();
            upd.put("ratingAvg", count == 0 ? 0 : sum / count);
            upd.put("ratingCount", count);
            tx.update(rec, upd);
            Map<String, Object> m = new HashMap<>();
            m.put("stars", stars);
            tx.set(mine, m);
            return null;
        });
    }

    private static void sortNewestFirst(List<Recipe> list) {
        Collections.sort(list, (a, b) -> {
            if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
            if (a.getCreatedAt() == null) return 1;
            if (b.getCreatedAt() == null) return -1;
            return b.getCreatedAt().compareTo(a.getCreatedAt());
        });
    }
}
