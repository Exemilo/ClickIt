package dev.inkremote.mouse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** A self-contained, split-touch-friendly mouse surface. All geometry is in dp. */
final class Touchpad extends View {
    interface Mouse { void move(double x,double y); void wheel(int x,int y); void click(); }
    private final Mouse mouse;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float scale;
    private float x,y,scrollX,scrollY,travel;
    private boolean tap,motionPreview;
    private float dotX,dotY;
    void preview(boolean show,double dx,double dy){
        if(!show || !motionPreview){dotX=dotY=0;}
        motionPreview=show;
        dotX=(float)Math.max(-40,Math.min(40,dotX+dx*.32));
        dotY=(float)Math.max(-15,Math.min(15,dotY+dy*.32));invalidate();
    }
    private long started;
    Touchpad(Context c,Mouse mouse){super(c);this.mouse=mouse;scale=getResources().getDisplayMetrics().density;
        setClickable(true);setContentDescription("Touchpad. Tap to click. Two fingers to scroll.");}
    @Override public boolean performClick(){super.performClick();mouse.click();Feel.pulse(this,20);return true;}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return false;
        int n=e.getPointerCount(),action=e.getActionMasked();
        float cx=e.getX(),cy=e.getY();
        if(n==2){cx=(cx+e.getX(1))/2;cy=(cy+e.getY(1))/2;}
        switch(action){
        case MotionEvent.ACTION_DOWN:
            tap=true;started=e.getEventTime();travel=0;break;
        case MotionEvent.ACTION_POINTER_DOWN:
            tap=false;scrollX=scrollY=0;break;
        case MotionEvent.ACTION_MOVE:
            float dx=(cx-x)/scale,dy=(cy-y)/scale;travel+=Math.hypot(dx,dy);
            if(n==1){mouse.move(dx*1.6,dy*1.6);}
            if(n==2){scrollX+=dx;scrollY-=dy;int sx=(int)(scrollX/18),sy=(int)(scrollY/18);
                if(sx!=0||sy!=0){mouse.wheel(sx,sy);scrollX-=sx*18;scrollY-=sy*18;}}
            break;
        case MotionEvent.ACTION_POINTER_UP:
            // Rebase on surviving fingers so lifting one cannot jump the cursor.
            cx=cy=0;for(int i=0;i<n;i++)if(i!=e.getActionIndex()){cx+=e.getX(i);cy+=e.getY(i);}
            cx/=n-1;cy/=n-1;break;
        case MotionEvent.ACTION_UP:
            if(tap&&travel<6&&e.getEventTime()-started<280)performClick();tap=false;break;
        case MotionEvent.ACTION_CANCEL:tap=false;break;
        default:break;
        }
        x=cx;y=cy;return true;
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);canvas.save();canvas.scale(scale,scale);
        float w=getWidth()/scale,h=getHeight()/scale;
        p.setColor(0xfffaf7eb);p.setStyle(Paint.Style.FILL);canvas.drawRoundRect(2,2,w-2,h-2,20,20,p);
        p.setStyle(Paint.Style.STROKE);p.setColor(0xff303831);p.setStrokeWidth(2.5f);
        canvas.drawRoundRect(2,2,w-2,h-2,20,20,p);
        canvas.save();canvas.translate(w/2-13,h/2-44);
        Path arrow=new Path();arrow.moveTo(0,0);arrow.lineTo(32,23);arrow.lineTo(17,25);
        arrow.lineTo(24,40);arrow.lineTo(17,43);arrow.lineTo(9,28);arrow.lineTo(1,36);arrow.close();
        p.setStyle(Paint.Style.FILL);p.setColor(0xffefbd56);canvas.drawPath(arrow,p);
        p.setStyle(Paint.Style.STROKE);p.setColor(0xff303831);canvas.drawPath(arrow,p);
        p.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(-10,-4,-15,-9,p);canvas.drawLine(-13,5,-21,5,p);
        canvas.drawLine(1,-9,2,-16,p);canvas.restore();
        p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.SERIF);p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(24);canvas.drawText(motionPreview?"Air mouse":"Touchpad",w/2,h/2+32,p);if(motionPreview){p.setColor(0xff25815e);canvas.drawCircle(w/2+dotX,h/2+62+dotY,5,p);}canvas.restore();
    }
}
