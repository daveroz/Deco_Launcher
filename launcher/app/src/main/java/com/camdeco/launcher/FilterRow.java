package com.camdeco.launcher;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;

/** The Apps page's All, TV and Phone. Focus coming from outside lands on the chosen one, as on the tab bar. */
public class FilterRow extends LinearLayout {
    public FilterRow(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    View chosen() {
        for (int i = 0; i < getChildCount(); i++) if (getChildAt(i).isSelected()) return getChildAt(i);
        return null;
    }

    @Override
    public void addFocusables(ArrayList<View> views, int direction, int focusableMode) {
        // It's beside the grid's first row, but only up and down lead to it: left goes to the panel under it.
        if (!hasFocus() && (direction == FOCUS_LEFT || direction == FOCUS_RIGHT)) return;
        View chosen = chosen();
        if (!hasFocus() && chosen != null && getVisibility() == VISIBLE && isShown()
                && direction != FOCUS_FORWARD && direction != FOCUS_BACKWARD) {
            views.add(chosen);
            return;
        }
        super.addFocusables(views, direction, focusableMode);
    }
}
