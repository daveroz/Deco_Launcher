package com.camdeco.launcher;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * App cards of the Apps grid. The focused card grows a little and
 * brightens in Nova's lit frame (TileView); the others step back, so focus is the brightest thing on
 * screen. No shadow and no glow (until 4.0 it lifted, glowing in the scene's colour).
 *
 * The growth is the whole item's, not the card's inside it: the item scales about the card's middle.
 * Grown inside its item, the card was cut off at the item's sides, which leave no room for it to grow
 * (the grid, the item's parent, spans the screen).
 */
final class CardAdapter extends RecyclerView.Adapter<CardAdapter.Holder> {

    interface Listener {
        void onOpen(AppEntry app);

        void onOptions(AppEntry app);
    }

    private static final float FOCUS_SCALE = 1.06f;
    /** Logo sizes: a brand glyph, an app's one-colour icon (drawn with room around it), its own icon. */
    static final float[] LOGO_DP = {34f, 64f, 46f};
    /** The same, on the grid's cards. */
    private static final float LOGO_SCALE = 0.88f;
    private static final int DARK_LOGO = 0xFF0B0D12;
    /** Cards for apps with no colour of their own (Nova's navy glass, a breath lighter), and the darkest a card gets in the black room. */
    private static final int NO_COLOUR = 0xFF1A1A1A, DARKEST = 0xFF181818;
    /** How strong the cards without focus are. */
    private static final float DIM = 0.78f;

    private final List<AppEntry> apps = new ArrayList<>();
    private final Listener listener;
    private String movingPackage;

    CardAdapter(Listener listener) {
        this.listener = listener;
        setHasStableIds(true); // lets the grid keep focus on the same app across reloads
    }

    void submit(List<AppEntry> list) {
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

    /** Marks the card being moved, or none when packageName is null. */
    void setMoving(String packageName) {
        int old = indexOf(String.valueOf(movingPackage));
        movingPackage = packageName;
        if (old >= 0) notifyItemChanged(old);
        int now = indexOf(String.valueOf(packageName));
        if (now >= 0) notifyItemChanged(now);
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
        float density = parent.getResources().getDisplayMetrics().density;
        float rise = density * 4;
        view.setAlpha(DIM);
        cardShaped(view, holder.card);
        view.setOnFocusChangeListener((v, focused) -> {
            v.animate()
                    .scaleX(focused ? FOCUS_SCALE : 1f)
                    .scaleY(focused ? FOCUS_SCALE : 1f)
                    .translationY(focused ? -rise : 0f)
                    .alpha(focused ? 1f : DIM)
                    .setDuration(150)
                    .start();
        });
        return holder;
    }

    @Override
    public void onBindViewHolder(Holder holder, int position) {
        AppEntry app = apps.get(position);
        View view = holder.itemView;
        view.setTag(R.id.tag_app, app);
        view.setContentDescription(app.label);
        boolean moving = app.packageName.equals(movingPackage);
        view.setActivated(moving);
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
        // Each app's name, and when it's moving, that.
        holder.title.setText(app.label);
        holder.subtitle.setVisibility(moving ? View.VISIBLE : View.GONE);
        holder.subtitle.setText(R.string.moving);
        // A recycled view may still carry the focus growth of the app it showed before.
        boolean focused = view.isFocused();
        float density = view.getResources().getDisplayMetrics().density;
        view.setScaleX(focused ? FOCUS_SCALE : 1f);
        view.setScaleY(focused ? FOCUS_SCALE : 1f);
        view.setTranslationY(focused ? -4 * density : 0f);
        view.setTranslationZ(0f);
        view.setAlpha(focused ? 1f : DIM);
    }

    /**
     * Shapes an item round its card: its outline (so its glow) is the card's rounded rectangle, and it scales about the
     * card's middle, so a name under the card (on the Apps page) doesn't push the card off centre as it grows.
     */
    private static void cardShaped(View item, View card) {
        float radius = card.getResources().getDimension(R.dimen.card_radius);
        item.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(card.getLeft(), card.getTop(), card.getRight(), card.getBottom(), radius);
            }
        });
        item.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            v.setPivotX((card.getLeft() + card.getRight()) / 2f);
            v.setPivotY((card.getTop() + card.getBottom()) / 2f);
            v.invalidateOutline();
        });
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

    /** The card: flat in the app's colour, square, as Nova's (crystal with a glass rim until 4.0). */
    private static Drawable background(int colour, android.content.res.Resources res) {
        float d = res.getDisplayMetrics().density;
        return new Glass.Button(colour, res.getDimension(R.dimen.card_radius), 1.5f * d, colour, Glass.LIT_RIM);
    }

    final class Holder extends RecyclerView.ViewHolder {
        final View card;
        final ImageView logo;
        final TextView title;
        final TextView subtitle;

        Holder(View view) {
            super(view);
            card = view.findViewById(R.id.card);
            logo = view.findViewById(R.id.logo);
            title = view.findViewById(R.id.title);
            subtitle = view.findViewById(R.id.subtitle);
        }

        AppEntry app() {
            int position = getBindingAdapterPosition();
            return position == RecyclerView.NO_POSITION ? null : apps.get(position);
        }
    }
}
