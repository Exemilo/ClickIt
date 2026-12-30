package dev.inkremote.mouse;

import android.content.Context;
import android.graphics.*;
import android.util.SparseIntArray;
import android.view.*;

/** Pointer ownership allows independent sticks, triggers and chorded face buttons. */
final class Gamepad extends View {
    interface Output {void frame(int mask,int lx,int ly,int rx,int ry,int lt,int rt);}
    private final Output out;
    private final SparseIntArray owners=new SparseIntArray();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] axes=new int[6];
    private final long[] glowUntil=new long[16];
    private final String[] xbox={"A","B","X","Y","LB","RB","View","Menu","↑","→","↓","←","L","R","LT","RT"};
    private final String[] nin={"B","A","Y","X","L","R","−","+","↑","→","↓","←","L","R","ZL","ZR"};
    // Positions within the landscape play area, with the two sticks below the button clusters.
    private final float[] xs={.82f,.91f,.73f,.82f,.25f,.75f,.45f,.55f,.18f,.255f,.18f,.105f,.36f,.64f,.08f,.92f};
    private final float[] ys={.68f,.47f,.47f,.26f,.09f,.09f,.22f,.22f,.26f,.47f,.68f,.47f,.74f,.74f,.08f,.08f};
    boolean nintendo;
    Gamepad(Context c,Output out){super(c);this.out=out;setContentDescription("Game controller");}
    private float radius(int k){return Math.min(getWidth()*(k==12||k==13?.093f:.043f),
            getHeight()*(k==12||k==13?.24f:.107f));}
    private float cx(int k){return xs[k]*getWidth();}
    private float cy(int k){float r=radius(k)+2;return Math.max(r,Math.min(getHeight()-r,ys[k]*getHeight()));}
    private static final int[] mapping={1,0,3,2};
    private int mask(){int mask=0;for(int i=0;i<owners.size();i++){
        int k=owners.valueAt(i);if(k<12)mask|=1<<(nintendo&&k<4?mapping[k]:k);
    }return mask;}
    private void send(){out.frame(mask(),axes[0],axes[1],axes[2],axes[3],axes[4],axes[5]);invalidate();}
    void clear(){owners.clear();java.util.Arrays.fill(axes,0);java.util.Arrays.fill(glowUntil,0);send();}
    private void position(int k,float x,float y){
        float r=radius(k);if(r==0)return;
        if(k==12||k==13){double dx=(x-cx(k))/r,dy=(y-cy(k))/r;
            double len=Math.max(1,Math.hypot(dx,dy));int a=(k-12)*2;
            axes[a]=(int)Math.round(127*dx/len);axes[a+1]=(int)Math.round(127*dy/len);
        }else if(k>=14){axes[k-10]=Math.round(255*Math.max(0,Math.min(1,1-(y-cy(k))/(2*r))));}
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return false;
        int i=e.getActionIndex(),id=e.getPointerId(i),a=e.getActionMasked();
        if(a==MotionEvent.ACTION_CANCEL){clear();return true;}
        if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_POINTER_DOWN){
            for(int k=0;k<xs.length;k++)if(owners.indexOfValue(k)<0 &&
                Math.hypot(e.getX(i)-cx(k),e.getY(i)-cy(k))<=radius(k)*1.12){
                owners.put(id,k);position(k,e.getX(i),e.getY(i));
                Feel.pulse(this,20);break;}
        }else if(a==MotionEvent.ACTION_MOVE){
            for(i=0;i<e.getPointerCount();i++){int k=owners.get(e.getPointerId(i),-1);
                if(k>=12)position(k,e.getX(i),e.getY(i));}
        }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_POINTER_UP){
            int k=owners.get(id,-1);owners.delete(id);
            if(k>=0){glowUntil[k]=android.os.SystemClock.uptimeMillis()+100;postInvalidateDelayed(105);}
            if(k==12||k==13){axes[(k-12)*2]=axes[(k-12)*2+1]=0;}else if(k>=14)axes[k-10]=0;
        }
        send();return true;
    }
    @Override protected void onDraw(Canvas c){
        int ink=0xff292b32;
        for(int k=0;k<xs.length;k++){float x=cx(k),y=cy(k),r=radius(k);
            boolean down=owners.indexOfValue(k)>=0||android.os.SystemClock.uptimeMillis()<glowUntil[k];
            p.setStyle(Paint.Style.FILL);p.setColor(ink);c.drawCircle(x+2,y+3,r,p);
            p.setColor(down?0xffffc74e:k<4?new int[]{0xffa4dbc3,0xffffb9a6,0xffaed5f3,0xffffda80}[k]:0xfff7f4ed);
            c.drawCircle(x,y,r,p);p.setColor(ink);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);c.drawCircle(x,y,r,p);
            p.setStyle(Paint.Style.FILL);
            if(k==12||k==13){int j=(k-12)*2;x+=axes[j]*r/240;y+=axes[j+1]*r/240;
                p.setColor(0xffded8cb);c.drawCircle(x,y,r*.54f,p);}
            p.setColor(ink);p.setTypeface(Typeface.create("casual",Typeface.BOLD));p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(r*(k==6||k==7?.57f:.92f));c.drawText((nintendo?nin:xbox)[k],x,y-(p.ascent()+p.descent())/2,p);
        }
    }
}
