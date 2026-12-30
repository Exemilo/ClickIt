package dev.inkremote.mouse;

/** Report 1 is the relative mouse. Report 2 is a standard generic gamepad. */
final class Reports {
    interface Sink { void send(int id,byte[] data); }
    static final byte[] DESCRIPTOR=hex("05 01 09 02 A1 01 85 01 09 01 A1 00 05 09 19 01 29 03 "
        +"15 00 25 01 95 03 75 01 81 02 95 01 75 05 81 03 05 01 09 30 09 31 09 38 15 81 "
        +"25 7F 75 08 95 03 81 06 05 0C 0A 38 02 95 01 81 06 C0 C0 "
        +"05 01 09 05 A1 01 85 02 05 09 19 01 29 10 15 00 25 01 75 01 95 10 81 02 "
        +"05 01 09 30 09 31 09 33 09 34 15 81 25 7F 75 08 95 04 81 02 "
        +"09 32 09 35 15 00 26 FF 00 95 02 81 02 C0");
    private static byte[] hex(String src){
        String[] parts=src.split(" ");byte[] result=new byte[parts.length];
        for(int i=0;i<parts.length;i++)result[i]=(byte)Integer.parseInt(parts[i],16);return result;
    }
    final byte[][] state={null,new byte[5],new byte[8]};
    void game(int mask,int lx,int ly,int rx,int ry,int lt,int rt){
        byte[] report={(byte)mask,(byte)(mask>>8),(byte)lx,(byte)ly,(byte)rx,(byte)ry,(byte)lt,(byte)rt};
        if(!java.util.Arrays.equals(report,state[2])){state[2]=report;sink.send(2,report);}
    }
    private final Sink sink;private double fx,fy;
    Reports(Sink sink){this.sink=sink;}
    private static int clamp(int x){return Math.max(-127,Math.min(127,x));}
    void move(double dx,double dy){
        fx+=dx;fy+=dy;int x=(int)fx,y=(int)fy;fx-=x;fy-=y;
        while(x!=0||y!=0){int a=clamp(x),b=clamp(y);report(a,b,0,0);x-=a;y-=b;}
    }
    void button(int bit,boolean down){
        if(down)state[1][0]|=bit;else state[1][0]&=~bit;
        report(0,0,0,0);
    }
    void wheel(int x,int y){report(0,0,clamp(y),clamp(x));}
    private void report(int x,int y,int wheel,int pan){
        sink.send(1,new byte[]{state[1][0],(byte)x,(byte)y,(byte)wheel,(byte)pan});
    }
    void reset(){fx=fy=0;state[1][0]=0;report(0,0,0,0);game(0,0,0,0,0,0,0);}
}
