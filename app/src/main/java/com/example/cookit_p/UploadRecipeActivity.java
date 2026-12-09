package com.example.cookit_p;

import android.content.ActivityNotFoundException;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;

import com.bumptech.glide.Glide;
import com.example.cookit_p.model.Ingredient;
import com.example.cookit_p.model.Recipe;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Screen 6 - publish a recipe to the community. The photo can be taken with the camera or picked
 * from the gallery (ActivityResultContracts) and is uploaded to Firebase Storage.
 */
public class UploadRecipeActivity extends AppCompatActivity {

    private TextInputEditText etTitle, etMinutes, etIngredients, etSteps;
    private AutoCompleteTextView acCategory;
    private ImageView ivPreview;
    private Button btnPublish;
    private View progress;

    private Uri imageUri;
    private Uri cameraUri;

    private final ActivityResultLauncher<Uri> takePicture =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), ok -> {
                if (ok && cameraUri != null) setImage(cameraUri);
            });

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) setImage(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_upload_recipe);
        Ui.applyInsets(findViewById(R.id.root));

        ((MaterialToolbar) findViewById(R.id.toolbar)).setNavigationOnClickListener(v -> finish());

        etTitle = findViewById(R.id.etTitle);
        etMinutes = findViewById(R.id.etMinutes);
        etIngredients = findViewById(R.id.etIngredients);
        etSteps = findViewById(R.id.etSteps);
        acCategory = findViewById(R.id.acCategory);
        ivPreview = findViewById(R.id.ivPreview);
        btnPublish = findViewById(R.id.btnPublish);
        progress = findViewById(R.id.progress);

        acCategory.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, Constants.CATEGORIES));

        findViewById(R.id.btnCamera).setOnClickListener(v -> openCamera());
        findViewById(R.id.btnGallery).setOnClickListener(v -> pickImage.launch("image/*"));
        btnPublish.setOnClickListener(v -> publish());
    }

    private void openCamera() {
        try {
            File dir = new File(getCacheDir(), "camera");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File f = File.createTempFile("recipe_", ".jpg", dir);
            cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
            takePicture.launch(cameraUri);
        } catch (IOException | ActivityNotFoundException e) {
            Toast.makeText(this, "לא ניתן לפתוח את המצלמה", Toast.LENGTH_SHORT).show();
        }
    }

    private void setImage(Uri uri) {
        imageUri = uri;
        Glide.with(this).load(uri).centerCrop().into(ivPreview);
    }

    private void publish() {
        String title = text(etTitle);
        String category = acCategory.getText().toString().trim();
        String minutesText = text(etMinutes);
        List<Ingredient> ingredients = parseIngredients(text(etIngredients));
        List<String> steps = parseLines(text(etSteps));

        if (title.isEmpty()) { err("הכנס שם למתכון"); return; }
        if (category.isEmpty()) { err("בחר קטגוריה"); return; }
        int minutes;
        try {
            minutes = Integer.parseInt(minutesText);
            if (minutes <= 0) throw new NumberFormatException();
        } catch (NumberFormatException e) { err("הכנס זמן הכנה תקין (בדקות)"); return; }
        if (ingredients.isEmpty()) { err("הוסף לפחות מצרך אחד"); return; }
        if (steps.isEmpty()) { err("הוסף לפחות שלב הכנה אחד"); return; }

        Recipe r = new Recipe();
        r.setTitle(title);
        r.setCategory(category);
        r.setPrepTimeMinutes(minutes);
        r.setIngredients(ingredients);
        r.setSteps(steps);

        btnPublish.setEnabled(false);
        progress.setVisibility(View.VISIBLE);

        if (imageUri == null) {
            save(r);
            return;
        }
        StorageReference ref = FirebaseStorage.getInstance().getReference(
                "recipe_images/" + RecipeRepository.get().uid() + "/" + System.currentTimeMillis() + ".jpg");
        ref.putFile(imageUri)
                .continueWithTask(t -> {
                    if (!t.isSuccessful()) throw t.getException();
                    return ref.getDownloadUrl();
                })
                .addOnSuccessListener(url -> {
                    r.setImageUrl(url.toString());
                    save(r);
                })
                .addOnFailureListener(e -> {
                    fail("העלאת התמונה נכשלה: " + e.getMessage());
                });
    }

    private void save(Recipe r) {
        String name = new PrefsManager(this).getDisplayName();
        RecipeRepository.get().saveRecipe(r, name.isEmpty() ? "שף אנונימי" : name,
                new RecipeRepository.SaveCallback() {
                    @Override
                    public void onSuccess(String documentId) {
                        Toast.makeText(UploadRecipeActivity.this,
                                "המתכון פורסם בקהילה!", Toast.LENGTH_SHORT).show();
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        fail("הפרסום נכשל: " + message);
                    }
                });
    }

    private void fail(String msg) {
        progress.setVisibility(View.GONE);
        btnPublish.setEnabled(true);
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private void err(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private static String text(TextInputEditText e) {
        return e.getText() == null ? "" : e.getText().toString().trim();
    }

    private static List<String> parseLines(String s) {
        List<String> out = new ArrayList<>();
        for (String line : s.split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** Each line is "name - amount" (the amount is optional). */
    private static List<Ingredient> parseIngredients(String s) {
        List<Ingredient> out = new ArrayList<>();
        for (String line : parseLines(s)) {
            String[] parts = line.split("\\s[-–:]\\s|\\s*:\\s*", 2);
            String name = parts[0].trim();
            String amount = parts.length > 1 ? parts[1].trim() : "";
            if (!name.isEmpty()) out.add(new Ingredient(name, amount));
        }
        return out;
    }
}
