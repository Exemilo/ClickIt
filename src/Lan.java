package dev.inkremote.mouse;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.*;

final class Lan {
    static final int PORT=43927;
    static String hex(byte[] bytes){
        StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    static String mac(String code,String text)throws Exception{
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(code.getBytes("US-ASCII"),"HmacSHA256"));
        return hex(m.doFinal(text.getBytes("US-ASCII")));
    }
    static Socket open(String code,String host)throws Exception{
        Set<InetAddress> destinations=new HashSet<>();
        if(host.isEmpty()){
            destinations.add(InetAddress.getByName("255.255.255.255"));
            for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
                for(InterfaceAddress a:n.getInterfaceAddresses())if(a.getBroadcast()!=null)destinations.add(a.getBroadcast());
        }else destinations.add(InetAddress.getByName(host));
        try(DatagramSocket udp=new DatagramSocket()){
            udp.setBroadcast(true);udp.setSoTimeout(900);byte[] q="CLICKIT1?".getBytes("US-ASCII");
            for(int attempt=0;attempt<5;attempt++){
                for(InetAddress addr:destinations){try{udp.send(new DatagramPacket(q,q.length,addr,PORT));}
                    catch(java.io.IOException e){if(!host.isEmpty())throw e;}}
                DatagramPacket p=new DatagramPacket(new byte[256],256);
                try{udp.receive(p);}catch(SocketTimeoutException e){continue;}
                String[] fields=new String(p.getData(),0,p.getLength(),StandardCharsets.US_ASCII).split(" ");
                if(fields.length!=3||!fields[0].equals("CLICKIT1")||!fields[1].matches("[0-9a-f]{64}")||
                    !mac(code,"CLICKIT1 "+fields[1]).equals(fields[2]))continue;
                final String pin=fields[1];
                X509TrustManager trust=new X509TrustManager(){
                    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
                    public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException();}
                    public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
                        try{if(c.length>0&&pin.equals(hex(MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded()))))return;}
                        catch(GeneralSecurityException ex){throw new CertificateException(ex);}
                        throw new CertificateException("Receiver identity changed");
                    }};
                SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{trust},null);
                SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket();
                try{s.connect(new InetSocketAddress(p.getAddress(),PORT),4000);s.setSoTimeout(4000);s.startHandshake();return s;}
                catch(Exception e){s.close();throw e;}
            }
        }
        throw new SocketTimeoutException("Check code, Wi-Fi and PC firewall");
    }
}
