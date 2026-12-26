package dev.dran1kkk.wearmath;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import org.json.*;

public final class MainActivity extends Activity {
    private static final int WHITE=0xffeff4ff, BLUE=0xff82b5ff, GOLD=0xffffd27f,
            GREEN=0xff82e9a0, CARD=0xff1e2430;
    private static final int HOME=0, LIST=1, READ=2, SETTINGS=3, ZOOM=4;
    private static final int[] SIZES={85, 100, 115, 130, 150};
    private JSONArray tickets;
    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout content;
    private int page, ticket, question, size, zoomLevel, width, generation;
    private final int[] offsets=new int[5];
    private boolean awake, ready, failed;
    private String formula, kind;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("reader", MODE_PRIVATE);
        size=Math.max(0,Math.min(SIZES.length-1,prefs.getInt("size",1)));
        awake=prefs.getBoolean("awake",true);
        width=getResources().getDisplayMetrics().widthPixels;
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff000000);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusableInTouchMode(true);
        content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        // Wide enough for formulas. Allow first and last lines to reach the centre.
        boolean round=getResources().getConfiguration().isScreenRound();
        // Half-chord at 20% of the diameter is 40% of the diameter.
        int inset=round ? Math.round(width*.10f)+dp(3) : dp(10);
        content.setPadding(inset,round ? width/4 : dp(12),inset,round ? width/3 : dp(16));
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        setContentView(scroll);
        scroll.requestFocus();
        try {
            tickets=Tickets.load(getAssets());
            int t=Tickets.find(tickets,"n",prefs.getInt("ticket",-1));
            if (t>=0) {
                ticket=t;
                int q=Tickets.find(tickets.getJSONObject(t).optJSONArray("questions"),"num",prefs.getInt("question",-1));
                if (q>=0) {
                    question=q;
                    page=READ;
                    offsets[READ]=prefs.getInt("scroll",0);
                }
            }
            render();
        } catch(IOException | JSONException e) {
            failure(e);
        }
    }

    private JSONArray questions() throws JSONException {
        return tickets.getJSONObject(ticket).getJSONArray("questions");
    }

    private void remember() {
        if (ready && !failed) offsets[page]=scroll.getScrollY();
        if (tickets==null || failed) return;
        SharedPreferences.Editor edit=prefs.edit().putInt("size",size).putBoolean("awake",awake);
        if (page==READ || page==ZOOM) {
            try {
                edit.putInt("ticket",tickets.getJSONObject(ticket).getInt("n"))
                    .putInt("question",questions().getJSONObject(question).getInt("num"))
                    .putInt("scroll",offsets[READ]);
            } catch(JSONException e) {
                Log.w("WearMath","Cannot persist question",e);
                return;
            }
        } else {
            edit.remove("ticket").remove("question").remove("scroll");
        }
        edit.apply();
    }

    @Override protected void onPause() {
        remember();
        super.onPause();
    }

    private void navigate(int next, boolean reset) {
        remember();
        if (reset) offsets[next]=0;
        page=next;
        render();
    }

    @Override public void onBackPressed() {
        if (tickets==null || page==HOME) super.onBackPressed();
        else navigate(page==ZOOM ? READ : page==READ ? LIST : HOME,false);
    }

    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction()==MotionEvent.ACTION_SCROLL &&
                event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) {
            float step=ViewConfiguration.get(this).getScaledVerticalScrollFactor();
            scroll.scrollBy(0,Math.round(-step*event.getAxisValue(MotionEvent.AXIS_SCROLL)));
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    private void render() {
        ready=false;
        failed=false;
        int current=++generation;
        content.removeAllViews();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {
            switch(page) {
                case HOME: menu(); break;
                case LIST: list(); break;
                case READ: read(); break;
                case SETTINGS: settings(); break;
                case ZOOM: zoom(); break;
            }
            if (page!=HOME) button("← Назад",v->onBackPressed());
            if (awake && (page==READ || page==ZOOM))
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            remember();
            // Restore after layout so the new scroll range is known.
            scroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                @Override public boolean onPreDraw(){
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (current==generation) {
                        scroll.scrollTo(0,offsets[page]);
                        ready=true;
                    }
                    return true;
                }
            });
        } catch(JSONException e) {
            failure(e);
        }
    }

    private void failure(Exception e) {
        failed=true;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Log.e("WearMath","tickets.json: ticket index "+ticket+", question index "+question,e);
        content.removeAllViews();
        scroll.scrollTo(0,0);
        label("Не удалось открыть материал",15,0xffffa394,true);
        label(e instanceof IOException ? "Файл билетов недоступен. Повторите попытку или переустановите приложение."
              : "Ошибка в tickets.json. Проверьте номера, заголовки и блоки вопросов.",13,WHITE,false);
        button("Повторить",v->{if(tickets==null) recreate(); else render();});
        if (tickets!=null && page!=HOME) button("К билетам",v->navigate(HOME,true));
        else button("Закрыть",v->finish());
    }

    private void menu() throws JSONException {
        label("WearMath",18,BLUE,true);
        label("Выбери билет",12,WHITE,false);
        for (int i=0;i<tickets.length();i+=2) {
            LinearLayout row=new LinearLayout(this);
            content.addView(row,new LinearLayout.LayoutParams(-1,-2));
            for (int j=i;j<Math.min(i+2,tickets.length());j++) {
                final int t=j;
                TextView b=control("Билет "+tickets.getJSONObject(j).getInt("n"),v->{
                    ticket=t; navigate(LIST,true);
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                lp.setMargins(dp(2),dp(3),dp(2),dp(3));
                row.addView(b,lp);
            }
        }
        button("Настройки",v->navigate(SETTINGS,true));
    }

    private void list() throws JSONException {
        label("Билет "+tickets.getJSONObject(ticket).getInt("n"),17,BLUE,true);
        JSONArray qs=questions();
        if(qs.length()==0) throw new JSONException("Пустой билет");
        for(int i=0;i<qs.length();i++) {
            JSONObject q=qs.getJSONObject(i);
            final int index=i;
            TextView b=button(q.getInt("num")+". "+q.getString("title"),v->{
                question=index; navigate(READ,true);
            });
            b.setTextSize(13*SIZES[size]/100f);
        }
    }

    private void read() throws JSONException {
        JSONObject q=questions().getJSONObject(question);
        float scale=SIZES[size]/100f;
        label("Билет "+tickets.getJSONObject(ticket).getInt("n")+" · "+q.getInt("num"),12,BLUE,true);
        label(Fmt.format(q.getString("title")),14*scale,WHITE,true);
        label("Коснись формулы для увеличения",11,BLUE,false);
        JSONArray blocks=q.getJSONArray("blocks");
        if(blocks.length()==0) throw new JSONException("Пустой вопрос");
        for(int i=0;i<blocks.length();i++) {
            JSONArray block=blocks.getJSONArray(i);
            String type=block.getString(0), raw=block.getString(1);
            boolean answer=type.equals("ans");
            if ("f".equals(type) || "m".equals(type) || "s".equals(type) || answer ||
                    Formula.needsLayout(raw)) {
                TextView line=math(type,raw,scale);
                if(answer) line.setBackground(round(0xff16301d,10));
                line.setOnClickListener(v->{
                    formula=raw;kind=type;zoomLevel=1;navigate(ZOOM,true);
                });
                line.setContentDescription(raw+". Нажмите, чтобы увеличить");
            } else {
                boolean title=type.equals("h");
                TextView line=label(Fmt.format(raw),(title?14:13)*scale,WHITE,title||type.equals("b"));
                line.setGravity(Gravity.START);
                if(title) line.setPadding(0,dp(10),0,dp(4));
            }
        }
    }

    private TextView math(String type,String raw,float scale) {
        boolean answer=type.equals("ans");
        int max=width-content.getPaddingLeft()-content.getPaddingRight()-dp(10);
        boolean prose="p".equals(type)||"b".equals(type)||"h".equals(type);
        TextView tv=make((prose?13:14)*scale,answer?GREEN:prose?WHITE:GOLD,false);
        tv.setTypeface(prose?Typeface.DEFAULT:Typeface.SERIF,prose && !"p".equals(type)?Typeface.BOLD:Typeface.NORMAL);
        tv.setPadding(dp(4),dp(5),dp(4),dp(5));
        tv.setGravity(Gravity.START);
        boolean wide=page==ZOOM && !raw.matches("(?s).*?[а-яА-ЯёЁ]{4,}.*");
        tv.setText(Formula.layout(answer?"Ответ:\n"+raw:raw,type,wide ? max*6 : max,tv.getPaint()));
        if (wide) tv.setHorizontallyScrolling(true);
        tv.setContentDescription(raw);
        if(type.equals("m") || page==ZOOM) {
            HorizontalScrollView pan=new HorizontalScrollView(this);
            pan.setHorizontalScrollBarEnabled(true);
            pan.addView(tv,new FrameLayout.LayoutParams(-2,-2));
            content.addView(pan,new LinearLayout.LayoutParams(-1,-2));
            if(!wide && !type.equals("m")) tv.setMaxWidth(max+tv.getPaddingLeft()+tv.getPaddingRight());
        } else content.addView(tv,new LinearLayout.LayoutParams(-1,-2));
        return tv;
    }

    private void zoom() {
        label("Формула",14,BLUE,true);
        float factor=1.25f+.25f*zoomLevel;
        math(kind,formula,factor*SIZES[size]/100f);
        label("Проведи вбок для прокрутки",11,BLUE,false);
        button("Масштаб · "+Math.round(factor*100)+" %",v->{
            zoomLevel=(zoomLevel+1)%4; offsets[ZOOM]=0;render();
        });
    }

    private void settings() {
        label("Настройки",16,BLUE,true);
        button("Текст · "+SIZES[size]+" %",v->{
            size=(size+1)%SIZES.length;render();
        });
        label("Пример",13*SIZES[size]/100f,WHITE,false);
        button(awake?"Экран при чтении: включён":"Экран: системный таймер",v->{
            awake=!awake;render();
        });
        label("В меню всегда действует таймер часов.",12,BLUE,false);
    }

    private int dp(int n) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,n,getResources().getDisplayMetrics()));
    }
    private GradientDrawable round(int color,int radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    private TextView make(float sp,int color,boolean bold) {
        TextView tv=new TextView(this);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);
        tv.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        tv.setLineSpacing(0,1.12f);
        tv.setPadding(0,dp(4),0,dp(4));
        return tv;
    }
    private TextView label(CharSequence value,float sp,int color,boolean bold) {
        TextView tv=make(sp,color,bold);
        tv.setText(value);
        content.addView(tv,new LinearLayout.LayoutParams(-1,-2));
        return tv;
    }
    private TextView control(String value,View.OnClickListener action) {
        TextView b=make(13,WHITE,true);
        b.setText(value);
        b.setMinHeight(dp(44));
        b.setPadding(dp(4),dp(8),dp(4),dp(8));
        b.setBackground(round(CARD,22));
        b.setOnClickListener(action);
        return b;
    }
    private TextView button(String value,View.OnClickListener action) {
        TextView b=control(value,action);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(3),0,dp(3));
        content.addView(b,lp);return b;
    }
}
