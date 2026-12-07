package org.familymusic.client;


import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;




/** Shared view factories only; no library, queue or session state. */
class MusicUi {
    protected final android.app.Activity activity;
    MusicUi(android.app.Activity activity) { this.activity = activity; }
    protected android.content.res.Resources getResources() { return activity.getResources(); }
    protected void setContentView(View view) { activity.setContentView(view); }
    protected void runOnUiThread(Runnable action) { activity.runOnUiThread(action); }
    protected boolean isFinishing() { return activity.isFinishing(); }
    protected boolean isDestroyed() { return activity.isDestroyed(); }
    protected LinearLayout column() { LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); view.setBackgroundColor(activity.getColor(R.color.signal_background)); return view; }

    protected TextView label(String text, int sp, int color) { TextView view = new TextView(activity); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); view.setIncludeFontPadding(false); view.setLineSpacing(0, 1.12f); return view; }

    protected EditText input(String hint, boolean password) { EditText view = new EditText(activity); view.setHint(hint); view.setTextColor(activity.getColor(R.color.signal_text)); view.setHintTextColor(activity.getColor(R.color.signal_muted)); view.setSingleLine(true); view.setBackground(round(activity.getColor(R.color.signal_surface), 10)); view.setPadding(dp(14), dp(12), dp(14), dp(12)); view.setMinHeight(dp(52)); view.setTextSize(15); if (password) view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); return view; }

    protected Button button(String text) { Button view = new Button(activity); view.setText(text); view.setTextColor(activity.getColor(R.color.signal_on_accent)); view.setAllCaps(false); view.setBackground(pressSurface(activity.getColor(R.color.signal_accent), 14)); view.setMinHeight(dp(48)); view.setPadding(dp(18), dp(10), dp(18), dp(10)); view.setTextSize(15); view.setTypeface(null, android.graphics.Typeface.BOLD); return view; }

    protected Button smallButton(String text) { Button view = new Button(activity); view.setText(text); view.setTextColor(activity.getColor(R.color.signal_text)); view.setTextSize(12); view.setAllCaps(false); view.setMinWidth(0); view.setMinimumWidth(0); view.setPadding(dp(12), dp(8), dp(12), dp(8)); view.setMinHeight(dp(48)); view.setBackground(pressSurface(activity.getColor(R.color.signal_raised), 12)); return view; }

    protected Button headerButton(String text, String description) { Button view = smallButton(text); view.setTextSize(21); view.setMinWidth(dp(48)); view.setMinHeight(dp(48)); view.setContentDescription(description); view.setPadding(0, 0, 0, 0); view.setBackground(round(Color.TRANSPARENT, 22)); return view; }

    protected Button menuRow(String text) { Button view = smallButton(text); view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); view.setTextSize(15); view.setPadding(dp(18), dp(12), dp(14), dp(12)); view.setMinHeight(dp(56)); view.setBackground(pressSurface(activity.getColor(R.color.signal_surface), 14)); return view; }

    protected View navItem(int drawable, String text) {
        LinearLayout item = new LinearLayout(activity); item.setOrientation(LinearLayout.VERTICAL); item.setGravity(Gravity.CENTER); item.setBackground(round(Color.TRANSPARENT, 14));
        ImageView icon = new ImageView(activity);
        icon.setImageResource(drawable);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setPadding(dp(7), dp(4), dp(7), dp(4));
        item.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(32)));
        TextView caption = label(text, 11, activity.getColor(R.color.signal_text)); caption.setGravity(Gravity.CENTER); caption.setSingleLine(true); caption.setEllipsize(android.text.TextUtils.TruncateAt.END); item.addView(caption, new LinearLayout.LayoutParams(-1, -2)); item.setMinimumHeight(dp(64)); item.setFocusable(true); item.setContentDescription(text); icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return item;
    }

    protected void setNavActive(View view, boolean active) {
        view.setSelected(active);
        view.setAlpha(1f);
        if (view instanceof LinearLayout) {
            LinearLayout item=(LinearLayout)view;
            int color = activity.getColor(active ? R.color.signal_accent : R.color.signal_muted);
            if (item.getChildCount() > 0 && item.getChildAt(0) instanceof ImageView icon) {
                icon.setColorFilter(color);
                icon.setBackground(round(active ? activity.getColor(R.color.signal_selected) : Color.TRANSPARENT, 16));
            }
            if(item.getChildCount()>1&&item.getChildAt(1) instanceof TextView){TextView caption=(TextView)item.getChildAt(1);caption.setTextColor(activity.getColor(active ? R.color.signal_text : R.color.signal_muted));caption.setTypeface(null,active?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);}
        }
    }

    protected TextView sectionTitle(String text){TextView value=label(text,12,activity.getColor(R.color.signal_muted));value.setPadding(dp(4),dp(14),0,dp(8));return value;}

    protected ImageButton iconButton(int drawable, String description, int backgroundColor) {
        ImageButton view = new ImageButton(activity);
        view.setImageResource(drawable);
        view.setContentDescription(description);
        view.setColorFilter(activity.getColor(R.color.signal_text));
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setPadding(dp(11), dp(11), dp(11), dp(11));
        view.setBackground(backgroundColor == Color.TRANSPARENT ? round(Color.TRANSPARENT, 28) : round(backgroundColor, 38));
        view.setMinimumWidth(dp(48)); view.setMinimumHeight(dp(48)); view.setElevation(0);
        return view;
    }

    protected android.graphics.drawable.Drawable pressSurface(int color, int radiusDp) {
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(activity.getColor(R.color.signal_selected)),
                round(color, radiusDp), null);
    }

    protected GradientDrawable round(int color, int radiusDp) { GradientDrawable value = new GradientDrawable(); value.setColor(color); value.setCornerRadius(dp(radiusDp)); return value; }

    protected void toast(String value) { Toast.makeText(activity, value, Toast.LENGTH_LONG).show(); }

    protected int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    protected LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) { return margin(width, height, left, top, right, bottom, 0); }

    protected LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom, float weight) { LinearLayout.LayoutParams value = new LinearLayout.LayoutParams(width, height, weight); value.setMargins(dp(left), dp(top), dp(right), dp(bottom)); return value; }

    protected void applySystemInsets(View view) {
        int left = view.getPaddingLeft(), top = view.getPaddingTop(), right = view.getPaddingRight(), bottom = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (target, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            target.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(view);
    }

    protected String qualityName(String value) { return SettingsPresentation.qualityName(value); }

    protected String libraryScopeName(String scope){ return SettingsPresentation.libraryScopeName(scope); }
}
