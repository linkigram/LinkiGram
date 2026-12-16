package app.exteraless.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import app.exteraless.appearance.AppearanceConfig;
import app.exteraless.motion.AvatarMask;
import app.exteraless.motion.LinkiMotion;
import app.exteraless.motion.LinkiMotion.Key;
import app.exteraless.motion.Physics;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.SeekBarView;

import static app.exteraless.motion.LinkiMotion.Key.*;
import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import static org.telegram.ui.Components.LayoutHelper.*;

public final class MotionActivity extends BaseFragment {
    private final boolean avatars;
    private LinearLayout controls;
    private Preview preview;

    public MotionActivity(boolean avatars) { this.avatars = avatars; }

    @Override public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(avatars ? R.string.LMAvatars : R.string.LMTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        preview = new Preview(context);
        root.addView(preview,createLinear(MATCH_PARENT,112));
        ScrollView scroll = new ScrollView(context);
        root.addView(scroll,createLinear(MATCH_PARENT,0,1f));
        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(0,0,0,dp(16));
        scroll.addView(controls,createFrame(MATCH_PARENT,WRAP_CONTENT));
        fragmentView = root;
        build();
        return root;
    }

    @Override public void onInsets(int left,int top,int right,int bottom) {
        if (fragmentView != null) fragmentView.setPadding(left,0,right,bottom);
    }

    private void build() {
        controls.removeAllViews();
        if (avatars) {
            header(R.string.LMAvatars);
            toggle(MASK,R.string.LMMask);
            choice(SHAPE,R.string.LMShape,R.string.LMShapes);
            header(R.string.LMMode);
            choice(MODE,R.string.LMMode,R.string.LMModes);
            range(PERIOD,R.string.LMPeriod,"");
            toggle(REVERSE,R.string.LMReverse);
            toggle(PHOTO,R.string.LMPhoto);
            toggle(LIST,R.string.LMList);
            toggle(CHAT,R.string.LMChat);
            toggle(PERSONAL,R.string.LMPersonal);
        } else {
            header(R.string.LMTitle);
            toggle(ENABLE,R.string.LMEnable);
            button(R.string.LMAvatars,() -> presentFragment(new MotionActivity(true)));
            choice(PROFILE,R.string.LMProfile,R.string.LMProfiles);
            range(SPEED,R.string.LMSpeed,"%");
            if (PROFILE.value == 3) {
                range(FORCE,R.string.LMForce,"");
                range(DAMP,R.string.LMDamp,"%");
            }
            range(STRETCH,R.string.LMStretch,"%");
            header(R.string.LMNav);
            toggle(NAV,R.string.LMNav);
            toggle(SHARED,R.string.LMShared);
            toggle(PLAYER,R.string.LMPlayer);
            toggle(GLASS,R.string.LMGlass);
            toggle(MICRO,R.string.LMMicro);
            toggle(ADAPT,R.string.LMAdapt);
            toggle(SYSTEM,R.string.LMSystem);
        }
        button(R.string.LMReset,() -> {
            for (Key key : Key.values()) if (avatars == (key.ordinal() >= MASK.ordinal())) key.set(key.def);
            build();
        });
        if (AppearanceConfig.dividerStyle() == AppearanceConfig.DIVIDER_SEGMENTS)
            TabStyleActivity.styleRows(controls,getThemedColor(Theme.key_windowBackgroundWhite));
        preview.invalidate();
    }

    private void add(View row) {
        row.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        controls.addView(row,createLinear(MATCH_PARENT,WRAP_CONTENT));
    }

    private void header(int id) {
        HeaderCell row = new HeaderCell(controls.getContext());
        row.setText(getString(id));
        controls.addView(row,createLinear(MATCH_PARENT,WRAP_CONTENT));
    }

    private void button(int id,Runnable action) {
        TextSettingsCell row = new TextSettingsCell(controls.getContext());
        row.setText(getString(id),false);
        row.setOnClickListener(v -> action.run());
        add(row);
    }

    private void toggle(Key key,int id) {
        TextCheckCell row = new TextCheckCell(controls.getContext());
        row.setTextAndCheck(getString(id),key.on(),false);
        row.setOnClickListener(v -> {
            key.set(key.on()?0:1);
            row.setChecked(key.on());
            preview.invalidate();
        });
        add(row);
    }

    private void choice(Key key,int id,int values) {
        String[] items = getString(values).split("[|]");
        TextSettingsCell row = new TextSettingsCell(controls.getContext());
        row.setTextAndValue(getString(id),items[key.value],false);
        row.setOnClickListener(v -> showDialog(new AlertDialog.Builder(getParentActivity(),getResourceProvider())
                .setTitle(getString(id)).setItems(items,(d,index) -> {
                    key.set(index);
                    if (key == SHAPE || key == MODE) MASK.set(1);
                    build();
                    preview.play();
                }).create()));
        add(row);
    }

    private void range(Key key,int id,String suffix) {
        TextSettingsCell label = new TextSettingsCell(controls.getContext());
        label.setTextAndValue(getString(id),key.value+suffix,false);
        add(label);
        SeekBarView slider = new SeekBarView(controls.getContext(),getResourceProvider());
        slider.setProgress((key.value-key.min)/(float)(key.max-key.min));
        slider.setReportChanges(true);
        slider.setDelegate(new SeekBarView.SeekBarViewDelegate() {
            @Override public void onSeekBarDrag(boolean stop,float progress) {
                int value = key.min+Math.round(progress*(key.max-key.min));
                if (value != key.value) {
                    key.set(value);
                    label.setTextAndValue(getString(id),key.value+suffix,false);
                    preview.invalidate();
                }
                if (stop && !avatars) preview.play();
            }
            @Override public int getStepsCount() { return key.max-key.min+1; }
            @Override public CharSequence getContentDescription() { return getString(id)+" "+key.value+suffix; }
        });
        slider.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        controls.addView(slider,createLinear(MATCH_PARENT,40));
    }

    private final class Preview extends View {
        final Physics spring = new Physics();
        final AvatarMask mask = new AvatarMask();
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        long last;
        float start;
        boolean drag;

        Preview(Context context) {
            super(context);
            setContentDescription(getString(avatars ? R.string.LMAvatars : R.string.LMTitle));
            setOnClickListener(v -> play());
        }

        void play() {
            spring.target = spring.target > 0 ? -1 : 1;
            invalidate();
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: start=x; setPressed(true); invalidate(); return true;
                case MotionEvent.ACTION_MOVE:
                    if (Math.abs(x-start)>dp(5)) drag=true;
                    if (drag) spring.snap(Math.max(-1,Math.min(1,(x-getWidth()*.5f)/travel())));
                    break;
                case MotionEvent.ACTION_UP:
                    if (!drag) performClick();
                    else spring.target = 0;
                    drag=false; setPressed(false); break;
                case MotionEvent.ACTION_CANCEL: drag=false; spring.target=0; setPressed(false); break;
            }
            invalidate();
            return true;
        }

        float travel() { return Math.max(1,getWidth()*.5f-dp(64)); }

        @Override protected void onDraw(Canvas c) {
            long now = getDrawingTime();
            if (!LinkiMotion.active(ENABLE)) spring.snap(spring.target);
            if (spring.step(Math.min(32,now-last)*.001f*LinkiMotion.speed(),
                    LinkiMotion.force(),LinkiMotion.damping(),.001f)) invalidate();
            last=now;
            c.save();
            c.translate(getWidth()*.5f+travel()*spring.x,getHeight()*.5f);
            float r=dp(38);
            paint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
            if (avatars) {
                if (MASK.on()) {
                    mask.prepare(this,true);
                    mask.clip(c,-r,-r,r*2,r*2);
                } else c.clipPath(circle);
                c.drawColor(paint.getColor());
                paint.setColor(getThemedColor(Theme.key_windowBackgroundWhite));
                paint.setTextSize(dp(32));
                paint.setTextAlign(Paint.Align.CENTER);
                c.drawText("L",0,dp(11),paint);
            } else {
                float stretch = Math.min(.25f,Math.abs(spring.velocity)*.012f)*LinkiMotion.stretch();
                c.scale(1+stretch,1-stretch*.5f);
                c.drawRoundRect(-r,-r*.55f,r,r*.55f,r,r,paint);
            }
            c.restore();
        }
        final android.graphics.Path circle = new android.graphics.Path();
        { circle.addCircle(0,0,dp(38),android.graphics.Path.Direction.CW); }
    }
}
