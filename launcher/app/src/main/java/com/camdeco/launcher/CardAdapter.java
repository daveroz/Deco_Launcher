package com.camdeco.launcher;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * The tiles of the Apps page's grid. One is chosen, the last the remote was on: it's in its full colour, the others are
 * darker, and the panel beside the grid ({@link AppPanel}) shows it. No tile ever changes size. (Until 5.2 the focused
 * one grew, over its name.)
 */
final class CardAdapter extends RecyclerView.Adapter<CardAdapter.Holder> {

    interface Listener {
        /** The remote came to this app. */
        void onFocused(AppEntry app);

        void onOpen(AppEntry app);

        void onOptions(AppEntry app);
    }

    /** Rows on screen: the tiles are as tall as makes them fill the grid. */
    static final int ROWS = 6;
    /** Logo sizes: a brand glyph, an app's one-colour icon (drawn with room around it), its own icon. */
    static final float[] LOGO_DP = {34f, 64f, 46f};
    /** The same, on the grid's tiles. */
    private static final float LOGO_SCALE = 0.75f;
    private static final int DARK_LOGO = 0xFF0B0D12;
    /** Cards for apps with no colour of their own and the darkest a card gets. */
    private static final int NO_COLOUR = 0xFF1C1D20, DARKEST = 0xFF1C1D20;

    private final List<AppEntry> apps = new ArrayList<>();
    private final Listener listener;
    private RecyclerView grid;
    private String chosen;
    private int up = View.NO_ID;

    CardAdapter(Listener listener) {
        this.listener = listener;
        setHasStableIds(true); // lets the grid keep focus on the same app across reloads
    }

    /** Shows these apps; going up from the first row leads to {@code upId} (the filter isn't straight above every tile). */
    void submit(List<AppEntry> list, int upId) {
        up = upId;
        apps.clear();
        apps.addAll(list);
        notifyDataSetChanged();
    }

    List<AppEntry> items() {
        return apps;
    }

    int indexOf(String packageName) {
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).packageName.equals(packageName)) return i;
        }
        return -1;
    }

    void move(int from, int to) {
        apps.add(to, apps.remove(from));
        notifyItemMoved(from, to);
    }

    /** Lights this app's tile, and darkens the one before it. */
    void choose(String packageName) {
        if (java.util.Objects.equals(packageName, chosen)) return;
        chosen = packageName;
        for (int i = 0; grid != null && i < grid.getChildCount(); i++) light((Holder) grid.getChildViewHolder(grid.getChildAt(i)), true);
    }

    private void light(Holder holder, boolean gliding) {
        AppEntry app = holder.app();
        if (app != null) holder.card.setLit(app.packageName.equals(chosen), gliding);
    }

    @Override
    public void onAttachedToRecyclerView(RecyclerView view) {
        grid = view;
    }

    @Override
    public void onViewAttachedToWindow(Holder holder) {
        light(holder, false); // it may have been out of sight, and kept as it was, while another was chosen
    }

    @Override
    public int getItemCount() {
        return apps.size();
    }

    @Override
    public long getItemId(int position) {
        return apps.get(position).packageName.hashCode();
    }

    @Override
    public Holder onCreateViewHolder(ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_card, parent, false);
        Holder holder = new Holder(view);
        view.setOnClickListener(v -> {
            AppEntry app = holder.app();
            if (app != null) listener.onOpen(app);
        });
        view.setOnLongClickListener(v -> {
            AppEntry app = holder.app();
            if (app != null) listener.onOptions(app);
            return true;
        });
        view.setOnFocusChangeListener((v, focused) -> {
            AppEntry app = holder.app();
            if (focused && app != null) listener.onFocused(app);
        });
        int gaps = (ROWS - 1) * parent.getResources().getDimensionPixelSize(R.dimen.card_gap);
        int height = parent.getHeight() - parent.getPaddingTop() - parent.getPaddingBottom() - gaps;
        if (height > 0) view.getLayoutParams().height = height / ROWS;
        return holder;
    }

    @Override
    public void onBindViewHolder(Holder holder, int position) {
        AppEntry app = apps.get(position);
        View view = holder.itemView;
        view.setTag(R.id.tag_app, app);
        view.setContentDescription(app.label);
        view.setNextFocusUpId(up);
        // One solid colour, the app's own, and its logo: all logos the same size and colour.
        int colour = cardColour(app.colour);
        holder.card.setBackground(background(colour, holder.card.getResources()));
        holder.logo.setImageDrawable(AppRepository.copy(app.logo));
        int size = Math.round(view.getResources().getDisplayMetrics().density * LOGO_DP[app.logoKind] * LOGO_SCALE);
        ViewGroup.LayoutParams lp = holder.logo.getLayoutParams();
        if (lp.width != size) {
            lp.width = size;
            lp.height = size;
            holder.logo.setLayoutParams(lp);
        }
        holder.logo.setImageTintList(app.logoKind == AppEntry.LOGO_ICON ? null
                : ColorStateList.valueOf(logoColour(colour)));
        holder.card.setLit(app.packageName.equals(chosen), false);
    }

    /** The card's colour: the app's own, or a dark grey for none; black is lifted a touch so it shows. */
    static int cardColour(int colour) {
        if (colour == AppColors.NONE) return NO_COLOUR;
        return Scene.luminance(colour) < Scene.luminance(DARKEST) ? DARKEST : colour | 0xFF000000;
    }

    /** A one-colour logo on a card of this colour: white, or near black on a light one. */
    static int logoColour(int colour) {
        return Scene.luminance(colour) > 0.55f ? DARK_LOGO : Color.WHITE;
    }

    /** The tile: flat in the app's colour, its corners round. */
    private static Drawable background(int colour, android.content.res.Resources res) {
        return new Glass.Button(colour, res.getDimension(R.dimen.card_radius));
    }

    final class Holder extends RecyclerView.ViewHolder {
        final TileView card;
        final ImageView logo;

        Holder(View view) {
            super(view);
            card = view.findViewById(R.id.card);
            logo = view.findViewById(R.id.logo);
        }

        AppEntry app() {
            int position = getBindingAdapterPosition();
            return position == RecyclerView.NO_POSITION ? null : apps.get(position);
        }
    }
}
