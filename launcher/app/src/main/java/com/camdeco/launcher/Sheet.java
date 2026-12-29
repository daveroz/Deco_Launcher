package com.camdeco.launcher;

import android.app.Dialog;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Menus and questions, on a card over the page: a row for each choice, lighter where the remote is ({@link Glass}). */
final class Sheet {
    interface OnPick {
        void onPick(int which);
    }

    interface OnConfirm {
        void onConfirm(boolean[] checked);
    }

    private Sheet() {
    }

    /** A list of choices; picking one closes the sheet. */
    static Dialog pick(HomeActivity activity, CharSequence title, CharSequence message,
                       List<? extends CharSequence> items, OnPick onPick) {
        Dialog dialog = create(activity, title, message);
        LinearLayout rows = dialog.findViewById(R.id.sheet_rows);
        for (int i = 0; i < items.size(); i++) {
            int which = i;
            addRow(rows, items.get(i)).setOnClickListener(v -> {
                dialog.dismiss();
                onPick.onPick(which);
            });
        }
        show(dialog, rows);
        return dialog;
    }

    /** One of these, the one it is now ticked and chosen first; picking one closes the sheet. */
    static Dialog choose(HomeActivity activity, CharSequence title, List<? extends CharSequence> items, int now, OnPick onPick) {
        Dialog dialog = pick(activity, title, null, items, onPick);
        LinearLayout rows = dialog.findViewById(R.id.sheet_rows);
        if (now < 0) return dialog;
        TextView row = (TextView) rows.getChildAt(now);
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.check, 0);
        row.setActivated(true);
        rows.getChildAt(0).setFocusedByDefault(false);
        row.setFocusedByDefault(true);
        row.post(row::requestFocus);
        return dialog;
    }

    /**
     * The light shows, on a narrow card under the switch with the page in its full light: each plays as the remote comes to
     * it. OK keeps it, Back leaves the one before.
     */
    static Dialog shows(HomeActivity activity, List<? extends CharSequence> items, int now, OnPick onCome, OnPick onPick, Runnable onGone) {
        Dialog dialog = choose(activity, null, items, now, onPick);
        LinearLayout rows = dialog.findViewById(R.id.sheet_rows);
        for (int i = 0; i < rows.getChildCount(); i++) {
            int which = i;
            rows.getChildAt(i).setOnFocusChangeListener((v, on) -> {
                if (on) onCome.onPick(which);
            });
        }
        dialog.setOnDismissListener(d -> onGone.run());
        float dp = activity.getResources().getDisplayMetrics().density;
        View card = dialog.findViewById(R.id.sheet_card);
        card.getLayoutParams().width = Math.round(250 * dp);
        int pad = Math.round(4 * dp);
        card.setPadding(pad, pad, pad, pad);
        android.view.Window window = dialog.getWindow();
        window.setDimAmount(0f);
        window.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        android.view.WindowManager.LayoutParams place = window.getAttributes();
        int edge = activity.getResources().getDimensionPixelSize(R.dimen.edge);
        place.x = edge;
        place.y = edge + activity.getResources().getDimensionPixelSize(R.dimen.top_bar_height) + Math.round(12 * dp);
        window.setAttributes(place);
        return dialog;
    }

    /** Tick any number of items, then confirm or cancel. */
    static Dialog checklist(HomeActivity activity, CharSequence title, List<? extends CharSequence> items,
                            CharSequence confirm, OnConfirm onConfirm) {
        Dialog dialog = create(activity, title, null);
        LinearLayout rows = dialog.findViewById(R.id.sheet_rows);
        boolean[] checked = new boolean[items.size()];
        for (int i = 0; i < items.size(); i++) {
            int which = i;
            TextView row = addRow(rows, items.get(i));
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.check, 0);
            row.setOnClickListener(v -> {
                checked[which] = !checked[which];
                v.setActivated(checked[which]);
            });
        }
        TextView done = addRow(rows, confirm);
        ((LinearLayout.LayoutParams) done.getLayoutParams()).topMargin = activity.getResources().getDimensionPixelSize(R.dimen.card_gap);
        done.setOnClickListener(v -> {
            dialog.dismiss();
            onConfirm.onConfirm(checked);
        });
        addRow(rows, activity.getString(R.string.cancel)).setOnClickListener(v -> dialog.dismiss());
        show(dialog, rows);
        return dialog;
    }

    interface OnText {
        void onText(String text);
    }

    /** Something to type, after {@code start}, which is there already; then confirm or cancel. */
    static Dialog ask(HomeActivity activity, CharSequence title, CharSequence message, CharSequence start, CharSequence hint, CharSequence text,
                      CharSequence confirm, OnText onText) {
        Dialog dialog = create(activity, title, message);
        LinearLayout rows = dialog.findViewById(R.id.sheet_rows);
        EditText field = new EditText(activity);
        field.setId(R.id.sheet_field);
        field.setText(text);
        field.setHint(hint);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setTextSize(15);
        field.setTextColor(Glass.ON);
        field.setHintTextColor(Glass.OFF);
        field.setBackground(Glass.key(activity, Glass.NONE, Glass.RAISED));
        int room = (int) (16 * activity.getResources().getDisplayMetrics().density);
        field.setPadding(room, room * 3 / 4, room, room * 3 / 4);
        LinearLayout line = new LinearLayout(activity);
        line.setBaselineAligned(true);
        TextView before = new TextView(activity);
        before.setText(start);
        before.setTextSize(15);
        before.setTextColor(Glass.OFF);
        before.setPadding(room, room * 3 / 4, room / 2, room * 3 / 4);
        line.addView(before);
        line.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        rows.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Runnable done = () -> {
            dialog.dismiss();
            onText.onText(field.getText().toString());
        };
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            done.run();
            return true;
        });
        addRow(rows, confirm).setOnClickListener(v -> done.run());
        addRow(rows, activity.getString(R.string.cancel)).setOnClickListener(v -> dialog.dismiss());
        show(dialog, rows);
        return dialog;
    }

    private static Dialog create(HomeActivity activity, CharSequence title, CharSequence message) {
        Dialog dialog = new Dialog(activity, R.style.Theme_Launcher_Sheet) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                activity.used();
                return super.dispatchKeyEvent(event);
            }
        };
        activity.sheet = dialog;
        dialog.setContentView(R.layout.sheet);
        dialog.findViewById(R.id.sheet_card).setBackground(new Glass.Card(activity));
        TextView name = dialog.findViewById(R.id.sheet_title);
        name.setText(title);
        if (title == null) name.setVisibility(View.GONE);
        if (message != null) {
            TextView text = dialog.findViewById(R.id.sheet_message);
            text.setText(message);
            text.setVisibility(View.VISIBLE);
        }
        return dialog;
    }

    /** A row; what follows a tab in its words is what it's set to. */
    private static TextView addRow(LinearLayout rows, CharSequence label) {
        RowView row = (RowView) LayoutInflater.from(rows.getContext())
                .inflate(R.layout.sheet_row, rows, false);
        String[] parts = label.toString().split("\t", 2);
        row.setText(parts[0]);
        if (parts.length > 1) row.setValue(parts[1]);
        row.setBackground(Glass.key(rows.getContext(), Glass.NONE, Glass.RAISED));
        rows.addView(row);
        return row;
    }

    private static void show(Dialog dialog, LinearLayout rows) {
        int count = rows.getChildCount();
        if (count > 0) {
            // The ones at the card's corners are rounder there. Under a title the first isn't at its top.
            boolean alone = dialog.findViewById(R.id.sheet_title).getVisibility() == View.GONE;
            if (alone) rows.getChildAt(0).setBackground(Glass.key(rows.getContext(), Glass.START_TOP | Glass.END_TOP | (count == 1 ? Glass.BOTTOM : 0), Glass.RAISED));
            View last = rows.getChildAt(count - 1);
            if (count > 1 || !alone) last.setBackground(Glass.key(rows.getContext(), Glass.BOTTOM, Glass.RAISED));
            ((LinearLayout.LayoutParams) last.getLayoutParams()).bottomMargin = 0;
            View first = rows.getChildAt(0);
            first.setFocusedByDefault(true); // what the window focuses when it opens
            dialog.show();
            first.requestFocus();
            first.post(first::requestFocus);
        } else {
            dialog.show();
        }
    }
}
