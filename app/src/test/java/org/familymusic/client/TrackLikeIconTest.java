package org.familymusic.client;

import android.app.Application;
import android.widget.LinearLayout;
import android.widget.ImageView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28,application=Application.class)
public class TrackLikeIconTest {
    @Test public void bindingBothStatesReplacesDrawableAndAccessibilityLabel() {
        ImageView image=new ImageView(RuntimeEnvironment.getApplication());
        LikeIcon.bind(image,true,android.graphics.Color.WHITE);
        assertEquals(R.drawable.ic_player_heart_filled,Shadows.shadowOf(image.getDrawable()).getCreatedFromResId());
        assertEquals("Убрать из Мне нравится",image.getContentDescription().toString());
        LikeIcon.bind(image,false,android.graphics.Color.WHITE);
        assertEquals(R.drawable.ic_player_heart,Shadows.shadowOf(image.getDrawable()).getCreatedFromResId());
        assertEquals("Добавить в Мне нравится",image.getContentDescription().toString());
    }
    @Test public void heartUsesPlayerVectorInsideUnchangedFixedActionColumn() {
        LinearLayout parent=new LinearLayout(RuntimeEnvironment.getApplication());
        TrackAdapter adapter=new TrackAdapter(null,null,null);
        TrackAdapter.Holder holder=adapter.onCreateViewHolder(parent,0);
        float density=parent.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(44*density),holder.like.getLayoutParams().width);
        assertEquals(Math.round(54*density),holder.like.getLayoutParams().height);
        assertEquals(Math.round(116*density),holder.actions.getLayoutParams().width);
        assertEquals(ImageView.ScaleType.FIT_CENTER,holder.like.getScaleType());
        assertEquals(R.drawable.ic_player_heart,Shadows.shadowOf(holder.like.getDrawable()).getCreatedFromResId());
        assertEquals("Добавить в Мне нравится",holder.like.getContentDescription().toString());
    }
}
