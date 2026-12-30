import java.nio.file.*;
import java.security.*;
import java.util.Base64;

/** Export the ephemeral keytool identity for Python's standard TLS server. */
class LocalCert {
    public static void main(String[] args) throws Exception {
        Path dir=Paths.get(args[0]); KeyStore ks=KeyStore.getInstance("PKCS12");
        char[] pass=System.getenv("CLICKIT_CERT_PASS").toCharArray();
        try(java.io.InputStream in=Files.newInputStream(dir.resolve("id.p12"))){ks.load(in,pass);}
        write(dir,"cert","CERTIFICATE",ks.getCertificate("local").getEncoded());
        write(dir,"key","PRIVATE KEY",ks.getKey("local",pass).getEncoded());
    }
    static void write(Path dir,String file,String label,byte[] data)throws Exception{
        String text="-----BEGIN "+label+"-----\n"+Base64.getMimeEncoder(64,new byte[]{10}).encodeToString(data)+"\n-----END "+label+"-----\n";
        Files.writeString(dir.resolve(file+".pem"),text);
    }
}
