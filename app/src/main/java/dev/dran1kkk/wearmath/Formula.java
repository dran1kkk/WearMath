package dev.dran1kkk.wearmath;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.*;
import android.text.style.ReplacementSpan;
import java.util.regex.*;

/** Inline math for the notation in tickets.json. Unknown notation stays readable as text. */
final class Formula {
    private static final String GROUP="(?:\\((?:[^()\\n]|\\([^()\\n]*\\))*\\)|\\[[^\\]\\n]*\\])";
    private static final String WORD="[∂a-zA-Z0-9α-ωΑ-Ω′'⁰¹²³⁴⁵⁶⁷⁸⁹₀-₉ₙᵢ]+";
    private static final String TERM="(?:"+WORD+"(?:"+GROUP+")?|"+GROUP+")[²³⁴ⁿ!]*";
    private static final Pattern PART=Pattern.compile("("+TERM+") */ *("+TERM+")|√([0-9]+|[a-zA-Z])");
    private static final Pattern MATRIX_ROW=Pattern.compile("^\\|(.+)\\|(.*)$");

    static CharSequence layout(String input,String kind,int limit) {
        if ("m".equals(kind)) {
            String[] rows=input.split("\\n");
            String[][] cells=new String[rows.length][];
            String tail="";
            for(int i=0;i<rows.length;i++) {
                Matcher row=MATRIX_ROW.matcher(rows[i]);
                if(!row.matches()) return Fmt.format(input);
                cells[i]=row.group(1).trim().split("\\s+");
                if(cells[i].length!=cells[0].length) return Fmt.format(input);
                tail+=row.group(2);
            }
            SpannableStringBuilder result=new SpannableStringBuilder("\ufffc");
            result.setSpan(new Matrix(cells),0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return result.append(tail);
        }
        return inline(input,limit,0);
    }

    private static CharSequence inline(String s,int limit,int depth) {
        if(depth>=3 || (s.indexOf('/')<0 && s.indexOf('√')<0)) return Fmt.format(s);
        Matcher m=PART.matcher(s);
        int last=0;
        SpannableStringBuilder out=new SpannableStringBuilder();
        while(m.find()) {
            // Keep the full exponent together, including slashes inside ^(...).
            int start=s.lastIndexOf("^(",m.start());
            if(start>=0) {
                int balance=0;
                for(int j=start+1;j<m.start();j++) {
                    if(s.charAt(j)=='(') balance++;
                    if(s.charAt(j)==')') balance--;
                }
                if(balance>0 || start+1==m.start()) continue;
            }
            out.append(Fmt.format(s.substring(last,m.start())));
            boolean root=m.group(3)!=null;
            String top=root?m.group(3):m.group(1);
            String bottom=root?null:m.group(2);
            out.append("\ufffc",new Stack(inline(top,limit,depth+1),
                    root?null:inline(bottom,limit,depth+1),limit),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            last=m.end();
        }
        return out.append(Fmt.format(s.substring(last)));
    }

    private static StaticLayout line(CharSequence value,Paint paint,float scale) {
        TextPaint p=new TextPaint(paint);
        p.setTextSize(paint.getTextSize()*scale);
        int w=(int)Math.ceil(Layout.getDesiredWidth(value,p))+2;
        return StaticLayout.Builder.obtain(value,0,value.length(),p,Math.max(2,w))
                .setIncludePad(false).build();
    }

    private static void place(Canvas c,StaticLayout text,float x,float y,Paint paint) {
        text.getPaint().setColor(paint.getColor());
        c.save();
        c.translate(x-text.getWidth()/2f,y);
        text.draw(c);
        c.restore();
    }

    private abstract static class Box extends ReplacementSpan {
        float w,h,em,ratio=1;
        int limit=Integer.MAX_VALUE;
        abstract void measure(Paint p);
        abstract void paint(Canvas c,Paint p);

        @Override public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt fm) {
            em=p.getTextSize();
            measure(p);
            ratio=Math.min(1,limit/Math.max(1,w));
            if(fm!=null) {
                fm.top=fm.ascent=(int)Math.floor(-h*ratio/2-em*.28f);
                fm.bottom=fm.descent=(int)Math.ceil(h*ratio/2-em*.28f);
            }
            return (int)Math.ceil(w*ratio);
        }

        @Override public void draw(Canvas c,CharSequence s,int start,int end,float x,
                                   int top,int y,int bottom,Paint p) {
            if(em!=p.getTextSize()) getSize(p,s,start,end,null);
            c.save();
            c.translate(x,y-h*ratio/2-em*.28f);
            c.scale(ratio,ratio);
            Paint pen=new Paint(p);
            pen.setStrokeWidth(Math.max(1,em*.052f));
            paint(c,pen);
            c.restore();
        }
    }

    private static final class Stack extends Box {
        final CharSequence numerator,denominator;
        StaticLayout a,b;
        Stack(CharSequence n,CharSequence d,int max) {
            numerator=n;denominator=d;limit=max;
        }
        @Override void measure(Paint p) {
            a=line(numerator,p,denominator==null?1:.88f);
            if(denominator==null) {
                w=a.getWidth()+em*.85f;h=a.getHeight()+em*.18f;
            } else {
                b=line(denominator,p,.88f);
                w=Math.max(a.getWidth(),b.getWidth())+em*.42f;
                h=a.getHeight()+b.getHeight()+em*.38f;
            }
        }
        @Override void paint(Canvas c,Paint p) {
            if(b==null) {
                float bar=.12f*em;
                c.drawLines(new float[]{.04f*em,h*.54f,.22f*em,h*.49f,
                        .22f*em,h*.49f,.4f*em,h*.9f,.4f*em,h*.9f,.66f*em,bar,
                        .66f*em,bar,w-.05f*em,bar},p);
                place(c,a,w/2+.34f*em,.18f*em,p);
            } else {
                place(c,a,w/2,.05f*em,p);
                float bar=a.getHeight()+em*.19f;
                c.drawLine(.09f*em,bar,w-.09f*em,bar,p);
                place(c,b,w/2,bar+em*.14f,p);
            }
        }
    }

    private static final class Matrix extends Box {
        final String[][] cells;
        final StaticLayout[][] layouts;
        final float[] widths;
        float step;
        Matrix(String[][] values) {
            cells=values;
            layouts=new StaticLayout[cells.length][cells[0].length];
            widths=new float[cells[0].length];
        }
        @Override void measure(Paint p) {
            step=0;
            for(int j=0;j<widths.length;j++) {
                widths[j]=0;
                for(int i=0;i<cells.length;i++) {
                    StaticLayout v=line(Fmt.format(cells[i][j]),p,.93f);
                    layouts[i][j]=v;
                    step=Math.max(step,v.getHeight()+em*.22f);
                    widths[j]=Math.max(widths[j],v.getWidth()+em*.5f);
                }
            }
            w=em*.3f;
            for(float value:widths) w+=value;
            h=step*cells.length;
        }
        @Override void paint(Canvas c,Paint p) {
            float x=em*.15f;
            c.drawLine(x,0,x,h,p);
            for(int j=0;j<widths.length;j++) {
                for(int i=0;i<cells.length;i++) {
                    StaticLayout v=layouts[i][j];
                    place(c,v,x+widths[j]/2,(i+.5f)*step-v.getHeight()/2f,p);
                }
                x+=widths[j];
            }
            c.drawLine(x,0,x,h,p);
        }
    }
}
