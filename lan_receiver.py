"""Authenticated Wi-Fi receiver for Click It. Windows-only input injection."""
import base64
import hashlib
import hmac
import os
import secrets
import socket
import ssl
import subprocess
import tempfile
import threading
from pathlib import Path

from usb_receiver import ROOT, WindowsInput, serve

PORT = 43927


def mac(code, text):
    return hmac.new(code.encode("ascii"), text.encode("ascii"), hashlib.sha256).hexdigest()


def certificate(folder):
    env = dict(os.environ, CLICKIT_CERT_PASS=secrets.token_urlsafe(24))
    subprocess.run(
        ["keytool", "-genkeypair", "-noprompt", "-alias", "local",
         "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=Click It",
         "-validity", "2", "-storetype", "PKCS12", "-keystore",
         str(folder / "id.p12"), "-storepass:env", "CLICKIT_CERT_PASS"],
        env=env, check=True,
    )
    subprocess.run(["java", str(ROOT / "LocalCert.java"), str(folder)],
                   env=env, check=True)
    cert = folder / "cert.pem"
    pin = hashlib.sha256(ssl.PEM_cert_to_DER_cert(cert.read_text())).hexdigest()
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(cert, folder / "key.pem")
    return context, pin


def main():
    output = WindowsInput()
    code = base64.b32encode(secrets.token_bytes(8)).decode("ascii").rstrip("=")

    # The temporary directory must outlive every TLS handshake. The previous
    # version deleted the certificate immediately after creating the context.
    with tempfile.TemporaryDirectory(prefix="clickit-tls-") as temp:
        context, pin = certificate(Path(temp))
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as tcp, \
             socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as udp:
            tcp.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            tcp.bind(("", PORT))
            tcp.listen(4)
            udp.bind(("", PORT))
            signed = "CLICKIT1 " + pin
            response = (signed + " " + mac(code, signed)).encode("ascii")

            def discovery():
                while True:
                    try:
                        query, addr = udp.recvfrom(128)
                        if query == b"CLICKIT1?":
                            udp.sendto(response, addr)
                    except OSError:
                        return

            threading.Thread(target=discovery, daemon=True,
                             name="clickit-discovery").start()
            print("Phone: Settings > Connection > Wi-Fi. Enter this code:", code,
                  flush=True)
            print("If discovery fails, enter the PC's Wi-Fi IPv4 address.")
            print("PC addresses:",
                  ", ".join(socket.gethostbyname_ex(socket.gethostname())[2]),
                  flush=True)
            while True:
                sock, _ = tcp.accept()
                with sock:
                    sock.settimeout(4)
                    try:
                        with context.wrap_socket(sock, server_side=True) as conn:
                            conn.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                            serve(conn, mac(code, "input")[:48], output)
                    except (ssl.SSLError, OSError, EOFError, ValueError):
                        continue


if __name__ == "__main__":
    main()
