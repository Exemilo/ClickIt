package dev.inkremote.mouse;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.hardware.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MainActivity extends Activity implements SensorEventListener {
    private static final int PERMS=741, ENABLE=742, DISCOVER=743;
    private Host session;
    private UsbLink usb;
    private String method="Bluetooth";
    private Reports input(){return usb!=null?usb.reports:session.reports;}
    private void stopUsb(){UsbLink link=usb;usb=null;if(link!=null)link.close();}
    private boolean systemDialog,connected;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private TextView message;
    private Button pair,left,right;
    private Switch air;
    private Touchpad pad;
    private Gamepad controller;
    private Button layout,mouseTab,gameTab;
    private LinearLayout clickRow;
    private boolean playing;
    private void style(Button b,int color){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(15));shape.setStroke(dp(2),0xff2e3031);
        android.graphics.drawable.GradientDrawable pressed=
            (android.graphics.drawable.GradientDrawable)shape.getConstantState().newDrawable().mutate();
        pressed.setColor(0xffffb521);pressed.setStroke(dp(3),0xff292b32);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},pressed);
        states.addState(new int[]{},shape);states.setExitFadeDuration(90);
        b.setBackground(states);
        b.setTypeface(Typeface.create("casual",Typeface.BOLD));b.setTextColor(0xff242725);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setAllCaps(false);
    }
    private void mode(boolean game){
        if(playing!=game)Feel.pulse(game?gameTab:mouseTab,28);
        controller.clear();if(connected)input().reset();playing=game;
        if(game)air.setChecked(false);
        setRequestedOrientation(game?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        pad.setVisibility(game?View.GONE:View.VISIBLE);clickRow.setVisibility(game?View.GONE:View.VISIBLE);
        air.setVisibility(game||gyro==null?View.GONE:View.VISIBLE);
        controller.setVisibility(game?View.VISIBLE:View.GONE);layout.setVisibility(game?View.VISIBLE:View.GONE);
        style(mouseTab,game?0xfffaf7ef:0xffffcd58);style(gameTab,game?0xffffcd58:0xfffaf7ef);
    }
    private SensorManager sensors;
    private Sensor gyro;
    private boolean tilt,foreground;
    private float neutralX,neutralY,filteredX,filteredY;
    private long previous;
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xfffffcf3);page.setPadding(dp(20),dp(14),dp(20),dp(14));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);page.addView(header);
        TextView title=new TextView(this);title.setText("Click It");title.setTextSize(34);
        title.setRotation(-3);title.setTypeface(Typeface.create("casual",Typeface.BOLD_ITALIC));title.setTextColor(0xff26372e);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        message=new TextView(this);message.setTextSize(16);message.setTextColor(0xff365048);
        message.setPadding(0,dp(8),0,dp(8));page.addView(message);
        pair=new Button(this);pair.setAllCaps(false);pair.setOnClickListener(v->{
            if(usb!=null||session!=null){stopUsb();stopHost();status("Disconnected",false,true);}else if(method.equals("Bluetooth"))startPair();else setupTransport(method);
        });style(pair,0xffb6dfcf);header.addView(pair);
        LinearLayout tabs=new LinearLayout(this);page.addView(tabs);
        mouseTab=new Button(this);gameTab=new Button(this);layout=new Button(this);
        mouseTab.setText("Mouse");gameTab.setText("Controller");
        for(Button b:new Button[]{mouseTab,gameTab,layout})tabs.addView(b,new LinearLayout.LayoutParams(0,dp(43),1));
        style(layout,0xffe6e1f4);mouseTab.setOnClickListener(v->mode(false));gameTab.setOnClickListener(v->mode(true));
        sensors=(SensorManager)getSystemService(SENSOR_SERVICE);gyro=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if(gyro==null){gyro=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);tilt=gyro!=null;}
        air=new Switch(this);air.setText(tilt?"Air mouse · tilt":"Air mouse");air.setTextSize(16);
        air.setOnCheckedChangeListener((b,on)->syncSensor());
        if(gyro!=null)page.addView(air);
        pad=new Touchpad(this,new Touchpad.Mouse(){
            public void move(double x,double y){if(connected)input().move(x,y);}
            public void wheel(int x,int y){if(connected)input().wheel(x,y);}
            public void click(){if(connected){input().button(1,true);input().button(1,false);}}
        });
        LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);area.setMargins(0,dp(10),0,dp(10));
        page.addView(pad,area);
        LinearLayout row=new LinearLayout(this);clickRow=row;row.setMotionEventSplittingEnabled(true);
        left=mouseButton("Left click",1);right=mouseButton("Right click",2);
        for(Button b:new Button[]{left,right})row.addView(b,new LinearLayout.LayoutParams(0,dp(60),1));
        style(left,0xffffda86);style(right,0xffe7e1ef);
        page.addView(row);
        controller=new Gamepad(this,(mask,lx,ly,rx,ry,lt,rt)->{
            if(connected)input().game(mask,lx,ly,rx,ry,lt,rt);
        });
        controller.nintendo=getPreferences(MODE_PRIVATE).getBoolean("nintendo",false);
        layout.setText(controller.nintendo?"Nintendo ▾":"Xbox ▾");
        layout.setOnClickListener(v->pickLayout());
        Feel.intensity=getPreferences(MODE_PRIVATE).getInt("strength",getPreferences(MODE_PRIVATE).getBoolean("haptics",true)?55:0);
        method="Bluetooth"; // Direct pairing is always the home-screen default.
        Button settings=new Button(this);style(settings,0xffeee6fb);settings.setText("\u2699");settings.setTextSize(22);
        settings.setContentDescription("Settings");settings.setOnClickListener(v->settings());
        LinearLayout.LayoutParams gear=new LinearLayout.LayoutParams(dp(48),dp(48));gear.leftMargin=dp(6);header.addView(settings,gear);
        page.addView(controller,new LinearLayout.LayoutParams(-1,0,1));setContentView(page);
        mode(false);status("Pair with your computer to begin.",false,true);startUsb(getIntent());
    }
    private void settings(){
        android.app.Dialog dialog=new android.app.Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=new LinearLayout(this);sheet.setOrientation(1);sheet.setPadding(dp(18),dp(12),dp(18),dp(14));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xfffffcf3);bg.setStroke(dp(2),0xff292b32);bg.setCornerRadius(dp(18));sheet.setBackground(bg);
        TextView title=new TextView(this);title.setText("Settings");title.setTextSize(24);title.setTypeface(Typeface.create("casual",Typeface.BOLD));sheet.addView(title);
        TextView prompt=new TextView(this);prompt.setText("Connection");sheet.addView(prompt);
        LinearLayout choices=new LinearLayout(this);sheet.addView(choices);
        for(String choice:new String[]{"Bluetooth","Wi-Fi","USB"}){
            Button b=new Button(this);style(b,choice.equals(method)?0xffffcd58:0xffe6e1f4);b.setText(choice);
            choices.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
            b.setOnClickListener(v->{dialog.dismiss();
                if(choice.equals(method) && connected)return;
                stopUsb();stopHost();method=choice;getPreferences(MODE_PRIVATE).edit().putString("connection",choice).apply();
                status("Ready",false,true);if(choice.equals("Bluetooth"))startPair();else setupTransport(choice);});
        }
        Button h=new Button(this);style(h,0xffb6dfcf);h.setText("Haptics   "+Feel.intensity+"%");sheet.addView(h);
        h.setOnClickListener(v->{dialog.dismiss();strength();});
        dialog.setContentView(sheet);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(390),getResources().getDisplayMetrics().widthPixels-dp(20)),-2);
    }
    private void setupTransport(String mode){
        if(mode.equals("Wi-Fi")){
            LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(20),dp(8),dp(20),0);
            EditText code=new EditText(this);code.setSingleLine();code.setHint("Code from PC");panel.addView(code);
            EditText address=new EditText(this);address.setSingleLine();address.setHint("PC IP (optional)");panel.addView(address);
            AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Connect over Wi-Fi")
                .setMessage("Open Click It Wireless.cmd on your PC. Enter its code here.").setView(panel)
                .setPositiveButton("Connect",null).setNegativeButton("Cancel",null).create();dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String secret=code.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);
                if(!secret.matches("[A-Z2-7]{13}")){code.setError("Enter the 13-character code from your PC");return;}
                dialog.dismiss();stopUsb();stopHost();status("Finding your computer…",false,false);
                final UsbLink link=new UsbLink();usb=link;
                link.start(0,null,secret,address.getText().toString().trim(),new UsbLink.Listener(){
                    public void ready(){runOnUiThread(()->{if(usb==link)status("Connected · Wi-Fi",true,false);});}
                    public void ended(String why){runOnUiThread(()->{if(usb==link){stopUsb();status(why,false,true);}});}
                });
            });return;
        }
        String help="Enable USB debugging, plug in your data cable, then open Start Click It.cmd on Windows.";
        new AlertDialog.Builder(this).setTitle(mode+" connection").setMessage(help)
            .setPositiveButton("Developer options",(d,i)->{
                try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
                catch(android.content.ActivityNotFoundException e){startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));}
            }).setNegativeButton("Done",null).show();
    }
    private void strength(){
        android.app.Dialog dialog=new android.app.Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(dp(24),dp(16),dp(24),dp(16));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xfffffcf3);bg.setCornerRadius(dp(18));bg.setStroke(dp(2),0xff292b32);panel.setBackground(bg);
        TextView label=new TextView(this);label.setTextSize(22);label.setTypeface(Typeface.create("casual",Typeface.BOLD));
        label.setText("Haptics  ·  "+Feel.intensity+"%");panel.addView(label);
        SeekBar bar=new SeekBar(this);bar.setContentDescription("Vibration strength");bar.setMax(100);bar.setProgress(Feel.intensity);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xff807152));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffdf9a12));panel.addView(bar,-1,dp(54));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            long last;
            public void onProgressChanged(SeekBar s,int value,boolean user){Feel.intensity=value;label.setText(value==0?"Haptics  ·  Off":"Haptics  ·  "+value+"%");
                if(user){getPreferences(MODE_PRIVATE).edit().putInt("strength",value).apply();
                    if(SystemClock.uptimeMillis()-last>100){Feel.pulse(s,28);last=SystemClock.uptimeMillis();}}}
            public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){Feel.pulse(s,28);}
        });
        Button done=new Button(this);style(done,0xffffcd58);done.setText("Done");done.setOnClickListener(v->dialog.dismiss());panel.addView(done);
        dialog.setContentView(panel);dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(380),getResources().getDisplayMetrics().widthPixels-dp(32)),-2);
    }
    private void startUsb(Intent intent){
        String token=intent.getStringExtra("clickit_token");int port=intent.getIntExtra("clickit_port",0);
        if(token==null||!token.matches("[a-f0-9]{48}")||port<1024||port>65535)return;
        intent.removeExtra("clickit_token");stopUsb();stopHost();
        method="wifi".equals(intent.getStringExtra("clickit_transport"))?"Wi-Fi":"USB";
        getPreferences(MODE_PRIVATE).edit().putString("connection",method).apply();
        status("Connecting over "+method+"…",false,false);final UsbLink link=new UsbLink();usb=link;
        link.start(port,token,new UsbLink.Listener(){
            public void ready(){runOnUiThread(()->{if(usb==link)status("Connected · "+method,true,false);});}
            public void ended(String why){runOnUiThread(()->{if(usb==link){stopUsb();status(method+" disconnected. Restart the Windows launcher.",false,true);}});}
        });
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);startUsb(intent);}
    private void pickLayout(){
        android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18),dp(15),dp(18),dp(18));
        android.graphics.drawable.GradientDrawable card=new android.graphics.drawable.GradientDrawable();
        card.setColor(0xfffffcf3);card.setStroke(dp(2),0xff292b32);card.setCornerRadius(dp(20));panel.setBackground(card);
        TextView title=new TextView(this);title.setText("Button layout");title.setTextSize(24);
        title.setTypeface(Typeface.create("casual",Typeface.BOLD_ITALIC));panel.addView(title);
        LinearLayout choices=new LinearLayout(this);panel.addView(choices);
        for(int i=0;i<2;i++){
            boolean n=i==1;Button b=new Button(this);
            b.setText((n?"Nintendo":"Xbox")+(controller.nintendo==n?"  \u2713":"")+"\n"+(n?"B below  /  A right":"A below  /  B right"));
            style(b,controller.nintendo==n?0xffffcd58:0xffe6e1f4);b.setTextSize(15);
            LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,dp(72),1);
            cell.setMargins(dp(2),dp(8),dp(2),0);choices.addView(b,cell);
            b.setOnClickListener(v->{controller.clear();controller.nintendo=n;
                layout.setText(n?"Nintendo \u25be":"Xbox \u25be");Feel.pulse(layout,28);
                getPreferences(MODE_PRIVATE).edit().putBoolean("nintendo",n).apply();controller.invalidate();dialog.dismiss();});
        }
        dialog.setContentView(panel);Window w=dialog.getWindow();
        w.setBackgroundDrawableResource(android.R.color.transparent);dialog.show();
        w.setLayout(Math.min(dp(440),getResources().getDisplayMetrics().widthPixels-dp(24)), -2);
    }
    private Button mouseButton(String label,int bit){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);
        b.setOnClickListener(v->{if(connected){input().button(bit,true);input().button(bit,false);}});
        b.setOnTouchListener((v,e)->{
            if(!connected)return false;
            switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                Feel.pulse(v,bit==2?36:20);v.setPressed(true);
                input().button(bit,true);break;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                v.setPressed(false);input().button(bit,false);break;
            default:break;
            }
            return true;
        });return b;
    }
    private void startPair(){
        if(Build.VERSION.SDK_INT>=31 &&
            (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED ||
             checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)!=PackageManager.PERMISSION_GRANTED)){
            systemDialog=true;
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_ADVERTISE},PERMS);
        }else begin();
    }
    private void status(String label,boolean ready,boolean ended){
        connected=ready;message.setText(label);
        pair.setText(ready?"Disconnect":ended?(method.equals("Bluetooth")?"Pair computer":"Connect "+method):"Cancel");
        pad.setEnabled(ready);left.setEnabled(ready);right.setEnabled(ready);air.setEnabled(gyro!=null);

        // Stick feedback is local. The output callback alone gates Bluetooth traffic.
        controller.clear();
        pair.setKeepScreenOn(ready);syncSensor();
    }
    private void syncSensor(){
        sensors.unregisterListener(this);previous=0;
        pad.preview(air.isChecked(),0,0);
        if(foreground && air.isChecked() && gyro!=null &&
                !sensors.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME)){
            air.setChecked(false);message.setText("Motion sensor unavailable. Use the touchpad.");
        }
    }
    @Override public void onAccuracyChanged(Sensor s,int value){}
    @Override public void onSensorChanged(SensorEvent event){
        if(!foreground || !air.isChecked())return;
        long now=event.timestamp;float x=event.values[0],y=event.values[1];
        if(previous==0){neutralX=filteredX=x;neutralY=filteredY=y;previous=now;return;}
        double dt=Math.min(.04,(now-previous)/1e9);previous=now;
        double dx,dy;
        if(tilt){
            filteredX+=.15f*(x-filteredX);filteredY+=.15f*(y-filteredY);
            dx=filteredX-neutralX;dy=filteredY-neutralY;
            dx=Math.abs(dx)<.32?0:-dx*dt*105;dy=Math.abs(dy)<.32?0:dy*dt*105;
        }else{dx=Math.abs(y)<.012?0:-y*dt*850;dy=Math.abs(x)<.012?0:-x*dt*850;}
        pad.preview(true,dx,dy);
        if(connected)input().move(dx,dy);
    }

    private void stopHost(){Host h=session;session=null;if(h!=null)h.close();}
    private void fail(String why){stopHost();status(why,false,true);}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] grants){
        super.onRequestPermissionsResult(code,p,grants);
        if(code!=PERMS)return;
        systemDialog=false;
        if(grants.length!=2||grants[0]!=0||grants[1]!=0){fail("Allow Nearby devices and tap Pair again");return;}
        begin();
    }
    private void begin(){
        BluetoothManager manager=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);
        BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
        if(adapter==null){fail("This phone has no Bluetooth adapter");return;}
        if(!adapter.isEnabled()){systemDialog=true;startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE);return;}
        session=new Host(adapter);session.open();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==ENABLE){systemDialog=false;if(result==RESULT_OK)begin();else fail("Turn Bluetooth on to pair");}
        if(request==DISCOVER){systemDialog=false;if(session==null)return;
            if(session.peer!=null)return;
            if(result<=0)fail("Visibility cancelled. Tap Pair to retry.");
            else if(session.peer==null){
                session.restoreRegistration();
                status("Select this phone in the computer’s Bluetooth settings",false,false);
            }}
    }
    @Override protected void onStop(){
        super.onStop();foreground=false;syncSensor();
        if(usb!=null){stopUsb();status(method+" paused. Restart the Windows launcher.",false,true);}
        if(!systemDialog && session!=null && session.peer!=null)
            fail("Bluetooth paused. Tap Pair to reconnect.");
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;syncSensor();
        if(session!=null && !systemDialog)session.restoreRegistration();
    }
    @Override protected void onDestroy(){stopUsb();stopHost();super.onDestroy();}

    private class Host implements BluetoothProfile.ServiceListener {
        final BluetoothAdapter adapter;
        BluetoothHidDevice hid;
        BluetoothDevice peer, target;
        boolean listening, registered, newPair, suspended;
        int attempts;
        boolean reconnecting;
        void offerPairing(){
            timer.removeCallbacksAndMessages(null);target=null;attempts=0;reconnecting=false;discover();
        }
        final Reports reports=new Reports((id,data)->{
            if(hid!=null && peer!=null && !hid.sendReport(peer,id,data) && session==this)
                timer.post(()->{if(session==this)fail("Input interrupted. Tap Pair to reconnect.");});
        });
        Host(BluetoothAdapter a){adapter=a;}
        void deadline(int seconds,String why){
            timer.removeCallbacksAndMessages(null);
            timer.postDelayed(()->{if(session==this && peer==null){if(reconnecting)offerPairing();else fail(why);}},seconds*1000L);
        }
        void open(){
            status("Starting Bluetooth mouse…",false,false);
            if(!adapter.getProfileProxy(MainActivity.this,this,BluetoothProfile.HID_DEVICE)){
                fail("Bluetooth HID is unavailable on this phone");return;}
            deadline(12,"Bluetooth HID did not start. Tap Pair to retry.");
        }
        final BroadcastReceiver bonds=new BroadcastReceiver(){
            @Override public void onReceive(Context c,Intent i){
                BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if(session!=Host.this)return;
                if(!newPair||peer!=null||d==null||(target!=null&&!target.equals(d))||
                        i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE,0)!=BluetoothDevice.BOND_BONDED ||
                        d.getBondState()!=BluetoothDevice.BOND_BONDED)return;
                target=d;
                if(registered)connect(d);
            }
        };
        @Override public void onServiceConnected(int profile,BluetoothProfile proxy){
            if(session!=this){adapter.closeProfileProxy(profile,proxy);return;}
            hid=(BluetoothHidDevice)proxy;
            registerProfile();
        }
        void registerProfile(){
            BluetoothHidDeviceAppSdpSettings sdp=new BluetoothHidDeviceAppSdpSettings(
                "Click It","Wireless mouse","Click It",
                BluetoothHidDevice.SUBCLASS1_MOUSE,Reports.DESCRIPTOR);
            if(!hid.registerApp(sdp,null,null,getMainExecutor(),callbacks))fail("Could not register the mouse profile");
        }
        void restoreRegistration(){
            if(suspended && hid!=null && peer==null){
                suspended=false;registerProfile();
            }
        }
        @Override public void onServiceDisconnected(int profile){
            if(session==this)fail("Bluetooth service disconnected");
        }
        final BluetoothHidDevice.Callback callbacks=new BluetoothHidDevice.Callback(){
            @Override public void onAppStatusChanged(BluetoothDevice plugged,boolean ok){
                if(session!=Host.this)return;
                registered=ok;
                if(!ok){
                    if((newPair || target!=null) && peer==null){
                        suspended=true;
                        if(hasWindowFocus() && !systemDialog)restoreRegistration();
                        return;
                    }
                    fail("Mouse profile stopped. Keep Click It open and pair again.");return;
                }
                timer.removeCallbacksAndMessages(null);
                IntentFilter f=new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED);

                if(!listening){
                    if(Build.VERSION.SDK_INT>=33)registerReceiver(bonds,f,Context.RECEIVER_EXPORTED);
                    else registerReceiver(bonds,f);
                    listening=true;
                }
                List<BluetoothDevice> active=hid.getConnectedDevices();
                if(!active.isEmpty() && (target==null || active.contains(target))){
                    callbacks.onConnectionStateChanged(target==null?active.get(0):target,BluetoothProfile.STATE_CONNECTED);return;
                }
                if(target!=null && target.getBondState()==BluetoothDevice.BOND_BONDED)connect(target);
                else if(newPair)deadline(125,"Pairing window ended. Tap Pair to try again.");
                else chooseHost(plugged);
            }
            @Override public void onConnectionStateChanged(BluetoothDevice d,int state){
                if(session!=Host.this)return;
                if(state==BluetoothProfile.STATE_CONNECTED){
                    if((target!=null && !target.equals(d)) || (peer!=null && !peer.equals(d))){
                        hid.disconnect(d);return;
                    }
                    reconnecting=false;peer=target=d;timer.removeCallbacksAndMessages(null);
                    getPreferences(MODE_PRIVATE).edit().putString("last",d.getAddress()).apply();
                    status("Connected · "+deviceName(d),true,false);
                }else if(state==BluetoothProfile.STATE_DISCONNECTED && (d.equals(peer)||d.equals(target))){
                    if(peer==null && registered && attempts<3){
                        timer.postDelayed(()->{if(session==Host.this && peer==null && d.equals(target) && registered)connect(d);},1000);
                    }else if(peer==null && reconnecting){offerPairing();}else fail("Disconnected. Tap Pair computer to retry.");
                }
            }
            @Override public void onGetReport(BluetoothDevice d,byte type,byte id,int size){
                if(session!=Host.this || hid==null)return;
                if(type==BluetoothHidDevice.REPORT_TYPE_INPUT && id>0 && id<reports.state.length){
                    byte[] data=reports.state[id];hid.replyReport(d,type,id,
                        size>0 && size<data.length?Arrays.copyOf(data,size):data);
                }else hid.reportError(d,BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
            }
        };
        String deviceName(BluetoothDevice d){String s=d.getName();return s==null?d.getAddress():s;}
        void chooseHost(BluetoothDevice plugged){
            if(peer!=null)return;
            String last=getPreferences(MODE_PRIVATE).getString("last","");
            BluetoothDevice onlyComputer=null;int computers=0;
            for(BluetoothDevice d:adapter.getBondedDevices()){
                if(d.getAddress().equals(last) || d.equals(plugged)){reconnecting=true;connect(d);return;}
                BluetoothClass kind=d.getBluetoothClass();
                if(kind!=null && kind.getMajorDeviceClass()==BluetoothClass.Device.Major.COMPUTER){
                    onlyComputer=d;computers++;
                }
            }
            if(computers==1){reconnecting=true;connect(onlyComputer);}else discover();
        }
        void discover(){
            newPair=true;systemDialog=true;
            status("On your computer, open Bluetooth → Add device",false,false);
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120),DISCOVER);
            deadline(135,"Pairing window ended. Tap Pair to try again.");
        }
        void connect(BluetoothDevice d){
            target=d;status("Connecting to "+deviceName(d)+"…",false,false);
            int state=hid.getConnectionState(d);
            if(state==BluetoothProfile.STATE_CONNECTED){
                callbacks.onConnectionStateChanged(d,state);return;
            }
            if(state==BluetoothProfile.STATE_DISCONNECTED){

                attempts++;
                if(!hid.connect(d)){
                    if(attempts>=3){if(reconnecting){offerPairing();return;}fail("PC rejected the HID connection. Remove the pairing on both devices and pair again.");return;}
                    deadline(20,"Computer did not accept the connection.");
                    timer.postDelayed(()->{if(session==this && peer==null && registered && d.equals(target))connect(d);},1000);
                    return;
                }
            }
            deadline(20,"Computer did not connect. Remove stale pairing and retry.");
        }
        void close(){

            timer.removeCallbacksAndMessages(null);
            if(listening)unregisterReceiver(bonds);
            if(hid!=null){
                try{if(peer!=null){reports.reset();hid.disconnect(peer);}
                    if(registered)hid.unregisterApp();}
                finally{adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);}
            }
        }
    }
}

