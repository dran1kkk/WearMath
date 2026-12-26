package dev.dran1kkk.wearmath;

import java.util.*;
import java.util.regex.*;

/** Ticket notation, in em units. The origin of every box is the mathematical axis. */
final class MathLayout {
    interface Surface {
        float width(String text);
        void text(String text,float x,float baseline,float size);
        void line(float x,float y,float end,float bottom,float stroke);
        void curve(float x,float y,float cx,float cy,float end,float bottom,float stroke);
    }
    interface Draw { void on(Surface s,float x,float y,float scale); }
    static final class Box {
        final float w,up,down;
        final Draw draw;
        Box(float width,float up,float down,Draw draw) {
            this.w=width;this.up=up;this.down=down;this.draw=draw;
        }
        Box scaled(float k) {
            return new Box(w*k,up*k,down*k,(s,x,y,z)->draw.on(s,x,y,z*k));
        }
        Box shift(float dy) {
            return new Box(w,up-dy,down+dy,(s,x,y,z)->draw.on(s,x,y+dy*z,z));
        }
    }
    private final Surface font;
    private final float limit;
    MathLayout(Surface font,float limit) {this.font=font;this.limit=limit;}
    private static Box row(List<Box> boxes) {
        float width=0,up=0,down=0;
        for(Box b:boxes){ width+=b.w;up=Math.max(up,b.up);down=Math.max(down,b.down); }
        Box[] items=boxes.toArray(new Box[0]);
        return new Box(width,up,down,(s,x,y,z)->{
            float left=x;
            for(Box b:items){ b.draw.on(s,left,y,z);left+=b.w*z; }
        });
    }
    private static Box join(Box... boxes){return row(Arrays.asList(boxes));}
    private static Box space(float w){return new Box(w,0,0,(s,x,y,z)->{});}
    private Box glyph(String str) {
        return new Box(font.width(str),.62f,.55f,(s,x,y,z)->s.text(str,x,y+.27f*z,z));
    }
    private static Box fraction(Box a,Box b) {
        Box n=a.scaled(.90f),d=b.scaled(.90f);
        float w=Math.max(n.w,d.w)+.36f;
        return new Box(w,n.up+n.down+.06f,d.up+d.down+.06f,(s,x,y,z)->{
            n.draw.on(s,x+(w-n.w)*z/2,y-(n.down+.06f)*z,z);
            d.draw.on(s,x+(w-d.w)*z/2,y+(d.up+.06f)*z,z);
            s.line(x+.09f*z,y,x+(w-.09f)*z,y,.055f*z);
        });
    }
    private static Box parens(Box inner) {
        float h=Math.max(.54f,Math.max(inner.up,inner.down)+.045f);
        float pad=.29f+Math.min(.21f,.10f*h);
        float w=inner.w+pad*2;
        return new Box(w,h,h,(s,x,y,z)->{
            for(int side=0;side<2;side++){
                float sign=side==0?1:-1;
                float edge=x+side*w*z;
                float t=edge+sign*z*(pad-.06f);
                float c=edge+sign*z*(.15f-pad);
                s.curve(t,y-h*z,c,y,t,y+h*z,.061f*z);
            }
            inner.draw.on(s,x+pad*z,y,z);
        });
    }
    private static Box radical(Box body){
        float h=body.up+.10f;
        return new Box(body.w+.79f,h+.04f,body.down,(s,x,y,z)->{
            s.line(x,y+.03f*z,x+.19f*z,y-.04f*z,.05f*z);
            s.line(x+.19f*z,y-.04f*z,x+.37f*z,y+.42f*z,.07f*z);
            s.line(x+.37f*z,y+.42f*z,x+.63f*z,y-h*z,.05f*z);
            s.line(x+.63f*z,y-h*z,x+(.79f+body.w)*z,y-h*z,.05f*z);
            body.draw.on(s,x+.73f*z,y,z);
        });
    }
    private static Box operator(char op){
        boolean arrow=op=='⇒'||op=='⇔';
        float w=arrow?1.26f:.75f;
        return new Box(w,.33f,.33f,(s,x,y,z)->{
            float right=x+w*z, pen=.058f*z;
            if(op=='+'||op=='−'||op=='±'){
                s.line(x,y,right,y,pen);
                if(op!='−')s.line(x+w*z/2,y-.30f*z,x+w*z/2,y+(op=='±'?.20f:.30f)*z,pen);
                if(op=='±')s.line(x,y+.35f*z,right,y+.35f*z,pen);
            } else {
                for(int sign:new int[]{-1,1}){
                    float yy=y+sign*.105f*z;
                    s.line(x+(op=='⇔'?.12f:0)*z,yy,right-(arrow?.12f:0)*z,yy,pen);
                    if(arrow)s.line(right-.33f*z,y+sign*.31f*z,right,y,pen);
                    if(op=='⇔')s.line(x+.33f*z,y+sign*.31f*z,x,y,pen);
                }
                if(op=='≠')s.line(x+.18f*z,y+.32f*z,right-.18f*z,y-.32f*z,pen);
            }
        });
    }

    private static final String SUP="⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿᵐᵏʳˡⁱˣʸ";
    private static final String SUB="₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₙₘₗₖᵢᵣₓ";
    private static final String VULGAR="¼½¾⅐⅑⅒⅓⅔⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞";
    private static final String[] VALUES={"1/4","1/2","3/4","1/7","1/9","1/10","1/3","2/3","1/5","2/5","3/5","4/5","1/6","5/6","1/8","3/8","5/8","7/8"};
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{M}0-9′″∂]+");
    private static final Pattern CYR=Pattern.compile("[А-Яа-яЁё]");
    private static final Pattern INTERVAL=Pattern.compile("\\s*[a-zA-Z0-9]+\\s*,\\s*[a-zA-Z0-9]+\\s*");
    private static final class Token {
        final String raw;
        final Box box;
        final float gap;
        Token(String r, Box b,float g){raw=r;box=b;gap=g;}
        boolean operand(){return !CYR.matcher(raw).find() && !"+−⇒⇔=≠±,;·:/".contains(raw);}
    }
    private static int close(String s,int i) {
        char left=s.charAt(i),right=left=='('?')':']';
        int level=1;
        for(int j=i+1;j<s.length();j++){
            if(s.charAt(j)==left)level++;
            if(s.charAt(j)==right && --level==0)return j;
        }
        return -1;
    }
    private static String plain(String raw,boolean sup){
        String from=sup?SUP:SUB, to=sup?"0123456789+−=()nmkrlixy":"0123456789+−=()nmlkirx";
        StringBuilder out=new StringBuilder();
        for(int i=0;i<raw.length();i++)out.append(to.charAt(from.indexOf(raw.charAt(i))));
        return out.toString();
    }
    private Box packed(String s,int depth) {
        return pack(tokens(s,depth+1),0,Integer.MAX_VALUE);
    }
    private static Box pack(List<Token> list,int start,int end) {
        List<Box> pieces=new ArrayList<>();
        for(int i=start;i<Math.min(end,list.size());i++){
            Token t=list.get(i);
            if(i>start && t.gap>0)pieces.add(space(t.gap));
            pieces.add(t.box);
        }
        return row(pieces);
    }
    private List<Token> tokens(String s,int depth){
        List<Token> items=new ArrayList<>();
        if(depth>16) return Collections.singletonList(new Token(s,glyph(s),0));
        Matcher words=WORD.matcher(s);
        float gap=0;
        for(int i=0;i<s.length();){
            char c=s.charAt(i);
            if(Character.isWhitespace(c)){gap=.24f;i++;continue;}
            int begin=i++,end;
            Box b;
            boolean attach=false;
            int vulgar=VULGAR.indexOf(c);
            if(vulgar>=0){
                String[] pair=VALUES[vulgar].split("/");
                b=fraction(glyph(pair[0]),glyph(pair[1]));
            } else if(c=='^' && i<s.length() && s.charAt(i)=='(' && (end=close(s,i))>i+1){
                b=packed(s.substring(i+1,end),depth);
                b=b.scaled(.72f);b=b.shift(-Math.max(.42f,b.down-.02f));
                i=end+1;attach=true;
            } else if((c=='^'||c=='_') && i<s.length() && Character.isLetterOrDigit(s.charAt(i))){
                int j=i++;
                if(c=='^')while(i<s.length() && (Character.isLetterOrDigit(s.charAt(i)) || SUB.indexOf(s.charAt(i))>=0))i++;
                b=packed(s.substring(j,i),depth).scaled(.72f).shift(c=='^'?-.42f:.23f);
                attach=true;
            } else if(SUP.indexOf(c)>=0 || SUB.indexOf(c)>=0){
                boolean sup=SUP.indexOf(c)>=0;
                String set=sup?SUP:SUB;
                while(i<s.length() && set.indexOf(s.charAt(i))>=0)i++;
                b=glyph(plain(s.substring(begin,i),sup)).scaled(.72f).shift(sup?-.42f:.23f);
                attach=true;
            } else if((c=='(' || c=='[') && (end=close(s,begin))>begin){
                String inside=s.substring(i,end);
                boolean interval=c=='[' && INTERVAL.matcher(inside).matches();
                if(interval){
                    b=glyph(s.substring(begin,end+1));i=end+1;
                } else if(CYR.matcher(inside).find()){
                    b=glyph(String.valueOf(c));
                } else {
                    Box inner=packed(inside,depth);
                    boolean useCurve=inner.up>.82f||inner.down>.72f||c=='[';
                    b=useCurve?parens(inner):join(glyph("("),inner,glyph(")"));
                    i=end+1;
                    attach=gap==0;
                }
            } else if(c=='√' && i<s.length()){
                int j=i;
                if(s.charAt(i)=='(' && (end=close(s,i))>i)i=end+1;
                else { i++;while(i<s.length() && Character.isDigit(s.charAt(i)))i++; }
                b=radical(packed(s.substring(j,i),depth));
            } else if(c=='∫'){
                b=glyph("∫").scaled(1.38f);
            } else if("⇒⇔=≠+−±".indexOf(c)>=0){
                b=operator(c);
                if(!items.isEmpty() && "=⇒⇔≠".indexOf(c)>=0)gap=Math.max(.21f,gap);
            } else if(s.startsWith("ln|",begin) && (end=s.indexOf('|',begin+3))>0){
                b=join(glyph("ln|"),packed(s.substring(begin+3,end),depth),glyph("|"));
                i=end+1;
            } else if(words.region(begin,s.length()).lookingAt()){
                i=words.end();
                for(int k=begin+1;k<i;k++)if(SUP.indexOf(s.charAt(k))>=0 || SUB.indexOf(s.charAt(k))>=0){i=k;break;}
                b=glyph(s.substring(begin,i));
            } else {
                b=glyph(String.valueOf(c));
                attach=c=='!';
            }
            String raw=s.substring(begin,i);
            if(!items.isEmpty()){
                Token prev=items.get(items.size()-1);
                if((prev.raw.equals("∂²") || prev.raw.equals("d²")) && Character.isLetter(c))attach=true;
                if("−".equals(prev.raw) && gap==0)gap=.17f;
                if(attach && prev.operand() && gap==0 && !"∫".equals(prev.raw)){
                    items.remove(items.size()-1);
                    b=join(prev.box,b);raw=prev.raw+raw;gap=prev.gap;
                } else if("=⇒⇔≠".contains(prev.raw))gap=Math.max(.21f,gap);
            }
            items.add(new Token(raw,b,gap));
            gap=0;
        }
        // Resolve division after grouping functions, powers and indices.
        for(int i=1;i+1<items.size();i++){
            if(!items.get(i).raw.equals("/"))continue;
            Token a=items.get(i-1),b=items.get(i+1);
            if(!a.operand()||!b.operand())continue;
            items.set(i-1,new Token(a.raw+"/"+b.raw,fraction(a.box,b.box),a.gap));
            items.remove(i+1);items.remove(i);i--;
        }
        return items;
    }
    private Box system(String[] equations) {
        float pad=Math.min(.8f,limit*.20f);
        float available=limit-pad;
        MathLayout inner=new MathLayout(font,available);
        List<Box> rows=new ArrayList<>();
        float width=0,height=0;
        for(String equation:equations){
            String value=equation.substring(2).trim();
            Box full=packed(value,0);
            // Keep short equations intact. Wrap long ones at normal operator breaks.
            if(full.w<=available*1.35f){
                rows.add(full.w>available?full.scaled(available/full.w):full);
            } else {
                rows.addAll(inner.lines(value));
            }
        }
        for(Box b:rows){
            width=Math.max(width,b.w);
            height+=b.up+b.down+.18f;
        }
        float half=height/2;
        return new Box(width+pad,half,half,(s,x,y,z)->{
            float h=half*z, pen=.06f*z, mid=x+pad*.44f*z;
            float bend=Math.min(.35f*z,h*.45f);
            for(int sign:new int[]{-1,1}){
                float edge=y+sign*h;
                s.curve(x+.05f*z,y,mid,y,mid,y+sign*bend,pen);
                s.line(mid,y+sign*bend,mid,edge-sign*bend,pen);
                s.curve(mid,edge-sign*bend,mid,edge,x+pad*.85f*z,edge,pen);
            }
            float top=y-h+.09f*z;
            for(Box b:rows){
                b.draw.on(s,x+pad*z,top+b.up*z,z);
                top+=(b.up+b.down+.18f)*z;
            }
        });
    }
    List<Box> lines(String source) {
        List<Box> result=new ArrayList<>();
        String normalized=source.replace("''","″").replace("'","′");
        String[] parts=normalized.split("\\n");
        for(int i=0;i<parts.length;i++){
            String part=parts[i];
            if(part.startsWith("{ ")){
                int end=i+1;
                while(end<parts.length && parts[end].startsWith("{ "))end++;
                if(end>i+1){
                    result.add(system(Arrays.copyOfRange(parts,i,end)));
                    i=end-1;
                    continue;
                }
            }
            List<Token> tokens=tokens(part,0);
            int n=tokens.size();
            for(int start=0;start<n;){
                float w=0;
                int end=start,cut=-1;
                while(end<n){
                    Token t=tokens.get(end);
                    float next=w+(end>start?t.gap:0)+t.box.w;
                    if(end>start && next>limit*1.065f)break;
                    if(end>start && w>limit*.40f && "=⇒⇔+−≠".contains(t.raw)
                            && !"=⇒⇔(".contains(tokens.get(end-1).raw))cut=end;
                    w=next;end++;
                }
                if(end<n && end>start+1 && !"=⇒⇔+−≠".contains(tokens.get(end).raw)){
                    if(cut>start && !",.;:)".contains(tokens.get(end).raw))end=cut;
                    else if("=⇒⇔+−≠·∫".contains(tokens.get(end-1).raw))end--;
                }
                Box line=pack(tokens,start,end);
                result.add(line.w>limit?line.scaled(limit/line.w):line);
                start=end;
            }
        }
        return result;
    }
}
