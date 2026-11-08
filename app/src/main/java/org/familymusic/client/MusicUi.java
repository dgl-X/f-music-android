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
    protected LinearLayout column() { LinearLayout view = new LinearLayout(activity); view.setOrientation(LinearLayout.VERTICAL); view.setBackgroundColor(Color.rgb(14, 16, 20)); return view; }

    protected TextView label(String text, int sp, int color) { TextView view = new TextView(activity); view.setText(text); view.setTextSize(sp); view.setTextColor(color); view.setGravity(Gravity.CENTER_VERTICAL); return view; }

    protected EditText input(String hint, boolean password) { EditText view = new EditText(activity); view.setHint(hint); view.setTextColor(Color.WHITE); view.setHintTextColor(Color.rgb(130, 134, 145)); view.setSingleLine(true); view.setBackground(round(Color.rgb(25, 28, 35), 10)); view.setPadding(dp(14), 0, dp(14), 0); if (password) view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); return view; }

    protected Button button(String text) { Button view = new Button(activity); view.setText(text); view.setTextColor(Color.WHITE); view.setAllCaps(false); view.setBackground(round(Color.rgb(255, 77, 115), 12)); return view; }

    protected Button smallButton(String text) { Button view = new Button(activity); view.setText(text); view.setTextColor(Color.WHITE); view.setTextSize(12); view.setAllCaps(false); view.setMinWidth(0); view.setMinimumWidth(0); view.setPadding(dp(10), 0, dp(10), 0); view.setBackground(round(Color.rgb(41, 45, 56), 10)); return view; }

    protected Button headerButton(String text, String description) { Button view = smallButton(text); view.setTextSize(21); view.setContentDescription(description); view.setPadding(0, 0, 0, 0); view.setBackground(round(Color.TRANSPARENT, 22)); return view; }

    protected Button menuRow(String text) { Button view = smallButton(text); view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL); view.setTextSize(15); view.setPadding(dp(18), 0, dp(14), 0); view.setBackground(round(Color.rgb(25, 28, 35), 14)); return view; }

    protected View navItem(int drawable, String text) {
        LinearLayout item = new LinearLayout(activity); item.setOrientation(LinearLayout.VERTICAL); item.setGravity(Gravity.CENTER); item.setBackground(round(Color.TRANSPARENT, 14));
        ImageView icon = new ImageView(activity); icon.setImageResource(drawable); icon.setColorFilter(Color.WHITE); item.addView(icon, new LinearLayout.LayoutParams(dp(25), dp(25)));
        TextView caption = label(text, 10, Color.WHITE); caption.setGravity(Gravity.CENTER); caption.setSingleLine(true); item.addView(caption, new LinearLayout.LayoutParams(-1, dp(23)));
        return item;
    }

    protected void setNavActive(View view, boolean active) {
        view.setAlpha(1f);
        view.setBackground(round(active ? Color.rgb(57, 31, 43) : Color.TRANSPARENT, 14));
        if (view instanceof LinearLayout) {
            LinearLayout item=(LinearLayout)view;
            int color=active?Color.rgb(255,77,115):Color.rgb(145,149,160);
            if(item.getChildCount()>0&&item.getChildAt(0) instanceof ImageView)((ImageView)item.getChildAt(0)).setColorFilter(color);
            if(item.getChildCount()>1&&item.getChildAt(1) instanceof TextView){TextView caption=(TextView)item.getChildAt(1);caption.setTextColor(active?Color.WHITE:Color.rgb(145,149,160));caption.setTypeface(null,active?android.graphics.Typeface.BOLD:android.graphics.Typeface.NORMAL);}
        }
    }

    protected TextView sectionTitle(String text){TextView value=label(text,12,Color.rgb(145,149,160));value.setPadding(dp(4),dp(14),0,dp(8));return value;}

    protected ImageButton iconButton(int drawable, String description, int backgroundColor) {
        ImageButton view = new ImageButton(activity);
        view.setImageResource(drawable);
        view.setContentDescription(description);
        view.setColorFilter(Color.WHITE);
        view.setScaleType(ImageView.ScaleType.CENTER);
        view.setPadding(dp(11), dp(11), dp(11), dp(11));
        view.setBackground(backgroundColor == Color.TRANSPARENT ? round(Color.TRANSPARENT, 28) : round(backgroundColor, 38));
        view.setElevation(backgroundColor == Color.TRANSPARENT ? 0 : dp(5));
        return view;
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
