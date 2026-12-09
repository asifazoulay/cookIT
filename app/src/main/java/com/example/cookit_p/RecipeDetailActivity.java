package com.example.cookit_p;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import com.bumptech.glide.Glide;
import com.example.cookit_p.model.Recipe;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.gson.Gson;

import java.util.List;
import java.util.Locale;

/**
 * Recipe screen. For a saved recipe it listens live to Firestore (likes / rating update instantly
 * for everyone). Includes a CountDownTimer set to the recipe's prep time, backed by an AlarmManager
 * notification so the user is alerted even if they leave the app.
 */
public class RecipeDetailActivity extends AppCompatActivity {

    private final RecipeRepository repo = RecipeRepository.get();

    private Recipe recipe;
    private ListenerRegistration recipeReg, favReg;
    private boolean isFavorite;

    private ImageView ivImage;
    private TextView tvTitle, tvMeta, tvAuthor, tvLikes, tvRating, tvTimer;
    private ImageButton btnFav;
    private RatingBar ratingBar;
    private Button btnTimerStart;
    private View socialRow, rateRow;

    // Timer state
    private CountDownTimer timer;
    private long totalMs, remainingMs;
    private boolean running;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_recipe_detail);
        Ui.applyInsets(findViewById(R.id.root));

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        ivImage = findViewById(R.id.ivImage);
        tvTitle = findViewById(R.id.tvTitle);
        tvMeta = findViewById(R.id.tvMeta);
        tvAuthor = findViewById(R.id.tvAuthor);
        tvLikes = findViewById(R.id.tvLikes);
        tvRating = findViewById(R.id.tvRating);
        tvTimer = findViewById(R.id.tvTimer);
        btnFav = findViewById(R.id.btnFav);
        ratingBar = findViewById(R.id.ratingBar);
        btnTimerStart = findViewById(R.id.btnTimerStart);
        socialRow = findViewById(R.id.socialRow);
        rateRow = findViewById(R.id.rateRow);

        btnTimerStart.setOnClickListener(v -> toggleTimer());
        findViewById(R.id.btnTimerReset).setOnClickListener(v -> resetTimer());

        btnFav.setOnClickListener(v -> {
            if (recipe == null || recipe.getId() == null) return;
            repo.setFavorite(recipe, !isFavorite).addOnFailureListener(e ->
                    Toast.makeText(this, "שגיאה: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });
        ratingBar.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            if (!fromUser || recipe == null || recipe.getId() == null) return;
            repo.rateRecipe(recipe.getId(), (int) rating)
                    .addOnSuccessListener(x -> Toast.makeText(this, "תודה על הדירוג!", Toast.LENGTH_SHORT).show())
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "שגיאה: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });

        String json = getIntent().getStringExtra(Constants.EXTRA_RECIPE_JSON);
        if (json != null) {
            // A generated recipe that is not saved yet: no likes / rating
            socialRow.setVisibility(View.GONE);
            rateRow.setVisibility(View.GONE);
            display(new Gson().fromJson(json, Recipe.class));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        String id = getIntent().getStringExtra(Constants.EXTRA_RECIPE_ID);
        if (id == null) return;
        recipeReg = repo.listenRecipe(id, this::display);
        if (repo.uid() != null) {
            favReg = repo.listenFavoriteIds(ids -> {
                isFavorite = ids.contains(id);
                btnFav.setImageResource(isFavorite ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
            });
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (recipeReg != null) { recipeReg.remove(); recipeReg = null; }
        if (favReg != null) { favReg.remove(); favReg = null; }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timer != null) timer.cancel(); // the AlarmManager alarm keeps running on purpose
    }

    private void display(Recipe r) {
        boolean first = recipe == null;
        recipe = r;
        tvTitle.setText(r.getTitle());
        tvMeta.setText(Ui.meta(r));
        tvAuthor.setText(r.getAuthorName() == null ? "" : "מאת " + r.getAuthorName());
        tvLikes.setText(String.valueOf(r.getLikesCount()));
        tvRating.setText(Ui.ratingText(r));

        Glide.with(this).load(r.getImageUrl())
                .placeholder(R.drawable.bg_placeholder).error(R.drawable.bg_placeholder)
                .centerCrop().into(ivImage);

        Ui.fillIngredients(findViewById(R.id.ingredientsContainer), r.getIngredients());
        Ui.fillSteps(findViewById(R.id.stepsContainer), r.getSteps());

        if (first) {
            totalMs = Math.max(1, r.getPrepTimeMinutes()) * 60_000L;
            remainingMs = totalMs;
            renderTimer(remainingMs);
        }
    }

    // ---------- Countdown timer ----------

    private void toggleTimer() {
        if (running) {
            pauseTimer();
        } else {
            startTimer();
        }
    }

    private void startTimer() {
        if (remainingMs <= 0) remainingMs = totalMs;
        running = true;
        btnTimerStart.setText("השהה");
        final String title = recipe == null ? "" : recipe.getTitle();
        ReminderReceiver.scheduleTimer(this, remainingMs, title);
        timer = new CountDownTimer(remainingMs, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                remainingMs = millisUntilFinished;
                renderTimer(millisUntilFinished);
            }

            @Override
            public void onFinish() {
                running = false;
                remainingMs = 0;
                renderTimer(0);
                btnTimerStart.setText("התחל שוב");
                Toast.makeText(RecipeDetailActivity.this, "הזמן נגמר! בתיאבון 🍽", Toast.LENGTH_LONG).show();
            }
        }.start();
    }

    private void pauseTimer() {
        if (timer != null) timer.cancel();
        ReminderReceiver.cancelTimer(this);
        running = false;
        btnTimerStart.setText("המשך");
    }

    private void resetTimer() {
        if (timer != null) timer.cancel();
        ReminderReceiver.cancelTimer(this);
        running = false;
        remainingMs = totalMs;
        renderTimer(remainingMs);
        btnTimerStart.setText("התחל");
    }

    private void renderTimer(long ms) {
        long sec = (ms + 999) / 1000;
        tvTimer.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
    }
}
