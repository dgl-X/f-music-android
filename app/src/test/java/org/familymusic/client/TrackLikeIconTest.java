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
    @Test @Config(qualifiers="w390dp-h844dp-mdpi") public void heartUsesPlayerVectorInsideFixedActionColumn() {
        LinearLayout parent=new LinearLayout(RuntimeEnvironment.getApplication());
        TrackAdapter adapter=new TrackAdapter(null,null,null);
        TrackAdapter.Holder holder=adapter.onCreateViewHolder(parent,0);
        float density=parent.getResources().getDisplayMetrics().density;
        assertEquals(Math.round(48*density),holder.like.getLayoutParams().width);
        assertEquals(Math.round(54*density),holder.like.getLayoutParams().height);
        assertEquals(Math.round(144*density),holder.actions.getLayoutParams().width);
        assertEquals(ImageView.ScaleType.FIT_CENTER,holder.like.getScaleType());
        assertEquals(R.drawable.ic_player_heart,Shadows.shadowOf(holder.like.getDrawable()).getCreatedFromResId());
        assertEquals("Добавить в Мне нравится",holder.like.getContentDescription().toString());
    }
    @Test @Config(qualifiers="w320dp-h640dp-mdpi")
    public void narrowRowKeepsEveryActionAndGivesTheTitleItsOwnWidth() {
        LinearLayout parent=new LinearLayout(RuntimeEnvironment.getApplication());
        TrackAdapter.Holder holder=new TrackAdapter(null,null,null).onCreateViewHolder(parent,0);
        holder.title.setText("Длинное название композиции");holder.artist.setText("Исполнитель");
        holder.itemView.measure(android.view.View.MeasureSpec.makeMeasureSpec(320,android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(400,android.view.View.MeasureSpec.AT_MOST));
        holder.itemView.layout(0,0,320,holder.itemView.getMeasuredHeight());
        assertTrue(holder.title.getWidth()>180);
        assertEquals(48,holder.like.getWidth());
        assertEquals(android.view.View.VISIBLE,holder.download.getVisibility());
        assertEquals(android.view.View.VISIBLE,holder.more.getVisibility());
        assertTrue(holder.actions.getTop()>=((android.view.View)holder.title.getParent()).getBottom());
    }

}
