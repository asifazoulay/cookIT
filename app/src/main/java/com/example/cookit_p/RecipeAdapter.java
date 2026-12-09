package com.example.cookit_p;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.cookit_p.model.Recipe;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Custom RecyclerView adapter: a recipe card with image, title, prep time, category, rating and favorite. */
public class RecipeAdapter extends ListAdapter<Recipe, RecipeAdapter.VH> {

    public interface Listener {
        void onClick(Recipe recipe);
        void onFavorite(Recipe recipe, boolean add);
    }

    private final Listener listener;
    private Set<String> favoriteIds = new HashSet<>();

    public RecipeAdapter(Listener listener) {
        super(new DiffUtil.ItemCallback<Recipe>() {
            @Override
            public boolean areItemsTheSame(@NonNull Recipe a, @NonNull Recipe b) {
                return Objects.equals(a.getId(), b.getId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull Recipe a, @NonNull Recipe b) {
                return Objects.equals(a.getTitle(), b.getTitle())
                        && a.getPrepTimeMinutes() == b.getPrepTimeMinutes()
                        && Objects.equals(a.getCategory(), b.getCategory())
                        && Objects.equals(a.getImageUrl(), b.getImageUrl())
                        && a.getLikesCount() == b.getLikesCount()
                        && a.getRatingCount() == b.getRatingCount()
                        && a.getRatingAvg() == b.getRatingAvg();
            }
        });
        this.listener = listener;
    }

    public void setFavoriteIds(Collection<String> ids) {
        favoriteIds = new HashSet<>(ids);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Recipe r = getItem(position);
        h.tvTitle.setText(r.getTitle());
        h.tvMeta.setText(Ui.meta(r));
        h.tvRating.setText(Ui.ratingText(r));
        h.tvLikes.setText("❤ " + r.getLikesCount());

        Glide.with(h.ivImage)
                .load(r.getImageUrl())
                .placeholder(R.drawable.bg_placeholder)
                .error(R.drawable.bg_placeholder)
                .centerCrop()
                .into(h.ivImage);

        boolean fav = r.getId() != null && favoriteIds.contains(r.getId());
        h.btnFav.setImageResource(fav ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
        h.btnFav.setOnClickListener(v -> listener.onFavorite(r, !fav));
        h.itemView.setOnClickListener(v -> listener.onClick(r));
    }

    static class VH extends RecyclerView.ViewHolder {
        final ImageView ivImage;
        final TextView tvTitle, tvMeta, tvRating, tvLikes;
        final ImageButton btnFav;

        VH(@NonNull View v) {
            super(v);
            ivImage = v.findViewById(R.id.ivImage);
            tvTitle = v.findViewById(R.id.tvTitle);
            tvMeta = v.findViewById(R.id.tvMeta);
            tvRating = v.findViewById(R.id.tvRating);
            tvLikes = v.findViewById(R.id.tvLikes);
            btnFav = v.findViewById(R.id.btnFav);
        }
    }
}
