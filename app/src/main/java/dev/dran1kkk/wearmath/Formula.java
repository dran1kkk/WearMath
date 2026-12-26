package dev.dran1kkk.wearmath;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.*;
import android.text.style.ReplacementSpan;
import java.util.regex.*;

/** Inline math for the notation in tickets.json. Unknown notation stays readable as text. */
final class Formula {
    private static final Pattern MATRIX_ROW=Pattern.compile("^\\|(.+)\\|(.*)$");

    private static final Pattern SPECIAL=Pattern.compile("[=≠±^¼½¾⅐-⅞/⇒⇔√∫\\[]");
    static boolean needsLayout(String text) {
        return SPECIAL.matcher(text).find();
    }

    static CharSequence layout(String input,String kind,int limit,Paint paint) {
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
        AndroidSurface surface=new AndroidSurface(paint);
        MathLayout layout=new MathLayout(surface,Math.max(1f,(limit-3)/paint.getTextSize()));
        SpannableStringBuilder result=new SpannableStringBuilder();
        for(MathLayout.Box row:layout.lines(input)) {
            if(result.length()>0) result.append('\n');
            result.append("\ufffc",new Row(row),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result;
    }

    private static final class AndroidSurface implements MathLayout.Surface {
        final Paint paint;
        final float em;
        Canvas canvas;
        AndroidSurface(Paint source){
            paint=new Paint(source);
            paint.setAntiAlias(true);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setSubpixelText(true);
            em=source.getTextSize();
        }
        public float width(String text){return paint.measureText(text)/em;}
        public void text(String text,float x,float y,float size) {
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(size);
            canvas.drawText(text,x,y,paint);
        }
        public void line(float x,float y,float end,float bottom,float stroke) {
            paint.setStrokeWidth(stroke);
            canvas.drawLine(x,y,end,bottom,paint);
        }
        public void curve(float x,float y,float cx,float cy,float end,float bottom,float stroke){
            android.graphics.Path path=new android.graphics.Path();
            path.moveTo(x,y);path.quadTo(cx,cy,end,bottom);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            canvas.drawPath(path,paint);
        }
    }

    private static final class Row extends ReplacementSpan {
        private final MathLayout.Box row;
        Row(MathLayout.Box row){this.row=row;}
        @Override public int getSize(Paint p,CharSequence s,int start,int end,Paint.FontMetricsInt fm){
            float em=p.getTextSize();
            if(fm!=null){
                fm.top=fm.ascent=-(int)Math.ceil((row.up+.34f)*em);
                fm.bottom=fm.descent=(int)Math.ceil((row.down-.19f)*em);
            }
            return (int)Math.ceil(row.w*em);
        }
        @Override public void draw(Canvas canvas,CharSequence text,int start,int end,float x,
                                  int top,int y,int bottom,Paint paint){
            AndroidSurface surface=new AndroidSurface(paint);
            surface.canvas=canvas;
            row.draw.on(surface,x,y-.27f*surface.em,surface.em);
        }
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
