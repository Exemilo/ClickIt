package dev.inkremote.mouse;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

/** The app connects only to loopback. adb reverse carries this stream over USB. */
final class UsbLink {
    interface Listener {void ready();void ended(String reason);}
    final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(128);
    final Reports reports=new Reports((id,data)->{
        byte[] frame=new byte[data.length+1];frame[0]=(byte)id;
        System.arraycopy(data,0,frame,1,data.length);
        if(!queue.offer(frame))close();
    });
    private volatile Socket socket;
    private volatile boolean closed;
    void start(int port,String token,Listener l){
        start(port,token,null,null,l);
    }
    void start(int port,String token,String code,String host,Listener l){
        new Thread(()->{
            try(Socket s=code==null?new Socket():Lan.open(code,host)){
                socket=s;if(closed)return;
                if(code==null)s.connect(new InetSocketAddress("127.0.0.1",port),4000);
                s.setTcpNoDelay(true);s.setSoTimeout(4000);
                OutputStream out=s.getOutputStream();
                out.write(((code==null?token:Lan.mac(code,"input").substring(0,48))+"\n").getBytes("US-ASCII"));
                if(s.getInputStream().read()!=6)throw new IOException("USB receiver did not confirm");
                l.ready();
                while(!closed){
                    byte[] msg=queue.poll(750,TimeUnit.MILLISECONDS);
                    out.write(msg==null?new byte[]{0}:msg);
                    if(s.getInputStream().read()!=6)throw new IOException("Receiver disconnected");
                }
            }catch(Exception ignored){}finally{l.ended(code==null?"Connection ended. Restart the Windows launcher.":"Check the Wi-Fi code, same network and private firewall access. Try the PC address if discovery fails.");}
        },"click-it-usb").start();
    }
    void close(){closed=true;Socket s=socket;if(s!=null)try{s.close();}catch(IOException ignored){}}
}
