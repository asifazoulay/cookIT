package com.example.cookit_p;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

/**
 * Main screen: a ViewPager2 with four Fragments (home + AI, feed/search, my recipes, profile)
 * that the user can swipe between.
 */
public class MainActivity extends AppCompatActivity {

    private ViewPager2 pager;
    private TabLayout tabs;
    private ExtendedFloatingActionButton fab;
    private View progress, errorView;
    private TextView tvError;
    private boolean pagerReady;

    private final ActivityResultLauncher<String> notifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        Ui.applyInsets(findViewById(R.id.main));

        pager = findViewById(R.id.viewPager);
        tabs = findViewById(R.id.tabLayout);
        fab = findViewById(R.id.fabAdd);
        progress = findViewById(R.id.progress);
        errorView = findViewById(R.id.errorView);
        tvError = findViewById(R.id.tvError);

        fab.setOnClickListener(v -> startActivity(new Intent(this, UploadRecipeActivity.class)));
        findViewById(R.id.btnRetry).setOnClickListener(v -> signIn());

        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
        ReminderReceiver.scheduleDaily(this);

        signIn();
    }

    private void signIn() {
        errorView.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        RecipeRepository.get().ensureSignedIn()
                .addOnSuccessListener(user -> {
                    progress.setVisibility(View.GONE);
                    setupPager();
                })
                .addOnFailureListener(e -> {
                    progress.setVisibility(View.GONE);
                    tvError.setText("ההתחברות נכשלה:\n" + e.getMessage()
                            + "\n\nבדוק שהפעלת Anonymous Authentication ב-Firebase ושיש אינטרנט.");
                    errorView.setVisibility(View.VISIBLE);
                });
    }

    private void setupPager() {
        if (pagerReady) return;
        pagerReady = true;

        final String[] titles = {
                getString(R.string.tab_home), getString(R.string.tab_search),
                getString(R.string.tab_my), getString(R.string.tab_profile)};

        pager.setAdapter(new FragmentStateAdapter(this) {
            @NonNull
            @Override
            public Fragment createFragment(int position) {
                switch (position) {
                    case 0: return new HomeFragment();
                    case 1: return new SearchFragment();
                    case 2: return new MyRecipesFragment();
                    default: return new ProfileFragment();
                }
            }

            @Override
            public int getItemCount() {
                return titles.length;
            }
        });
        new TabLayoutMediator(tabs, pager, (tab, pos) -> tab.setText(titles[pos])).attach();

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position == 3) fab.hide(); else fab.show();
            }
        });
        fab.show();
    }
}
