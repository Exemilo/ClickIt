package dev.inkremote.mouse;
import android.content.Context;
import android.os.*;
import android.view.View;

final class Feel {
    static int intensity=55;
    static void pulse(View v,int duration){
        if(intensity<=0)return;
        Vibrator motor=(Vibrator)v.getContext().getSystemService(Context.VIBRATOR_SERVICE);
        if(motor==null||!motor.hasVibrator())return;
        int amplitude=motor.hasAmplitudeControl()?Math.max(1,intensity*255/100):VibrationEffect.DEFAULT_AMPLITUDE;
        motor.vibrate(VibrationEffect.createOneShot(5+duration*intensity/100,amplitude));
    }
}
