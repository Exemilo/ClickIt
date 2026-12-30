"""Windows USB receiver. No Wi-Fi, Bluetooth, cloud service or admin access."""
import ctypes
import os
from pathlib import Path
import secrets
import shutil
import socket
import struct
import subprocess
import time
import sys
import ipaddress
import re

ROOT = Path(__file__).resolve().parent

def exact(sock, n):
    data = bytearray()
    while len(data) < n:
        chunk = sock.recv(n-len(data))
        if not chunk:
            raise EOFError
        data.extend(chunk)
    return bytes(data)

class MouseEvent(ctypes.Structure):
    _fields_=[("x",ctypes.c_long),("y",ctypes.c_long),("data",ctypes.c_uint32),
              ("flags",ctypes.c_uint32),("time",ctypes.c_uint32),("extra",ctypes.c_size_t)]

class KeyEvent(ctypes.Structure):
    _fields_=[("key",ctypes.c_ushort),("scan",ctypes.c_ushort),("flags",ctypes.c_uint32),
              ("time",ctypes.c_uint32),("extra",ctypes.c_size_t)]

class EventData(ctypes.Union):
    _fields_=[("mouse",MouseEvent),("key",KeyEvent)]

class OsEvent(ctypes.Structure):
    _fields_=[("kind",ctypes.c_uint32),("data",EventData)]

class WindowsInput:
    def __init__(self):
        self.api = ctypes.windll.user32
        self.buttons = 0
        self.keys = set()
        self.pad = None
        try:
            import vgamepad as vg
            self.pad = vg.VX360Gamepad()
            self.padbuttons = [getattr(vg.XUSB_BUTTON,"XUSB_GAMEPAD_"+s) for s in
                ("A","B","X","Y","LEFT_SHOULDER","RIGHT_SHOULDER","BACK","START",
                 "DPAD_UP","DPAD_RIGHT","DPAD_DOWN","DPAD_LEFT")]
            print("Controller output: virtual Xbox 360.")
        except (ImportError, OSError, RuntimeError, AssertionError):
            self.pad = None
            print("Controller output: keyboard mapping (WASD, arrows, Space/Shift/E/R).")
    def emit(self,kind,data):
        event=OsEvent(kind,data)
        if self.api.SendInput(1,ctypes.byref(event),ctypes.sizeof(event))!=1:
            raise RuntimeError("Windows blocked input. Run the receiver on your unlocked desktop and test in a normal, non-elevated window.")
    def pointer(self,flags,x,y,value):
        self.emit(0,EventData(mouse=MouseEvent(x,y,value,flags,0,0)))
    def mouse(self, payload):
        buttons,x,y,wheel,pan = struct.unpack("Bbbbb",payload)
        if x or y: self.pointer(1,x,y,0)
        for bit,down,up in ((1,2,4),(2,8,16)):
            if (buttons ^ self.buttons) & bit:
                self.pointer(down if buttons & bit else up,0,0,0)
        self.buttons = buttons
        if wheel:self.pointer(0x800,0,0,wheel*120)
        if pan:self.pointer(0x1000,0,0,pan*120)
    def game(self,payload):
        mask,x,y,u,v,lt,rt = struct.unpack("<HbbbbBB",payload)
        if self.pad:
            self.pad.left_joystick_float(x/127,-y/127)
            self.pad.right_joystick_float(u/127,-v/127)
            self.pad.left_trigger(lt); self.pad.right_trigger(rt)
            for i,b in enumerate(self.padbuttons):
                (self.pad.press_button if mask & (1<<i) else self.pad.release_button)(b)
            self.pad.update()
            return
        desired = {key for flag,key in zip(range(12),(32,16,69,82,81,70,9,13,38,39,40,37)) if mask&(1<<flag)}
        for active,key in ((x<-38,65),(x>38,68),(y<-38,87),(y>38,83),(u<-38,37),
                (u>38,39),(v<-38,38),(v>38,40),(lt>100,17),(rt>100,18)):
            if active:desired.add(key)
        for key in self.keys-desired:
            self.emit(1,EventData(key=KeyEvent(key,0,2,0,0)))
            self.keys.remove(key)
        for key in desired-self.keys:
            self.emit(1,EventData(key=KeyEvent(key,0,0,0,0)))
            self.keys.add(key)
    def neutral(self):
        self.mouse(bytes(5));self.game(bytes(8))

def serve(conn, token, output):
    try:
        hello=exact(conn,49)
    except (EOFError, OSError):
        return False
    if not secrets.compare_digest(hello,token.encode("ascii")+b"\n"):return False
    conn.sendall(b"\x06")
    try:
        while True:
            kind=exact(conn,1)[0]
            if kind==1:output.mouse(exact(conn,5))
            elif kind==2:output.game(exact(conn,8))
            elif kind!=0:raise ValueError("Unexpected USB report")
            conn.sendall(b"\x06")
    except EOFError:
        return True
    finally:
        output.neutral()

def address(text):
    host, sep, port=text.strip().rpartition(":")
    if not sep or not port.isdecimal() or not 1<=int(port)<=65535:
        raise ValueError("Enter the IP and port shown by Android, for example 192.168.1.12:37121.")
    ip=ipaddress.ip_address(host.strip("[]"))
    return f"[{ip}]:{int(port)}" if ip.version==6 else f"{ip}:{int(port)}"

def wireless_target(adb):
    def online():
        rows=subprocess.check_output([adb,"devices"],text=True).splitlines()
        return [r.split()[0] for r in rows if len(r.split())==2 and r.split()[1]=="device"
                and (":" in r.split()[0] or "_adb-tls-connect" in r)]
    def choose(devices):
        for i,s in enumerate(devices,1):print(f"{i}. {s}")
        answer=input("Choose your phone number (Enter for first): ").strip() or "1"
        if not answer.isdecimal() or not 1<=int(answer)<=len(devices):raise ValueError("Invalid phone selection.")
        return devices[int(answer)-1]
    devices=online()
    if devices:return choose(devices)
    print("On your phone: Developer options > Wireless debugging. Use the same Wi-Fi as this PC.")
    pairing=input("First time: tap Pair device with pairing code and enter its IP:port. Already paired? Press Enter: ").strip()
    if pairing:
        subprocess.run([adb,"pair",address(pairing)],check=True)
        for _ in range(5):
            devices=online()
            if devices:return choose(devices)
            time.sleep(.5)
    serial=address(input("Enter IP address & port from the MAIN Wireless debugging screen: "))
    subprocess.run([adb,"connect",serial],check=True)
    if serial not in online():raise RuntimeError("Wi-Fi connection failed. Check the main screen's port and that the network allows devices to reach each other.")
    return serial

def main():
    sdk=Path(os.environ.get("ANDROID_HOME") or (Path.home()/"AppData/Local/Android/Sdk"))
    adb=shutil.which("adb") or str(sdk/"platform-tools/adb.exe")
    if not Path(adb).is_file():raise RuntimeError("Android platform-tools missing. Install Android SDK Platform-Tools first.")
    wireless="--wireless" in sys.argv
    target=["-s",wireless_target(adb)] if wireless else ["-d"]
    def run(*args):
        subprocess.run([adb,*target,*args],check=True)
    if subprocess.run([adb,*target,"get-state"],capture_output=True).returncode:
        raise RuntimeError("Connect one unlocked phone with a USB data cable, enable USB debugging, and approve this computer on the phone.")
    info=subprocess.run([adb,*target,"shell","dumpsys","package","dev.inkremote.mouse"],capture_output=True,text=True)
    if not re.search(r"\bversionCode=9\b",info.stdout):
        run("install","-r",str(ROOT/"ClickIt.apk"))
    output=WindowsInput()
    with socket.socket() as listener:
        listener.bind(("127.0.0.1",0));listener.listen(2)
        port=listener.getsockname()[1];endpoint=f"tcp:{port}"
        run("reverse","--no-rebind",endpoint,endpoint)
        try:
            token=secrets.token_hex(24)
            run("shell","am","start","-n","dev.inkremote.mouse/.MainActivity","--ei","clickit_port",str(port),"--es","clickit_token",token,
                "--es","clickit_transport","wifi" if wireless else "usb")
            print("Keep this window open and Click It visible on the phone.",flush=True)
            end=time.monotonic()+30
            while time.monotonic()<end:
                listener.settimeout(max(.1,end-time.monotonic()))
                conn,_=listener.accept()
                with conn:
                    conn.setsockopt(socket.IPPROTO_TCP,socket.TCP_NODELAY,1);conn.settimeout(4)
                    if serve(conn,token,output):return
        finally:
            subprocess.run([adb,*target,"reverse","--remove",endpoint],capture_output=True)

if __name__=="__main__":
    try:main()
    except (OSError,ValueError,RuntimeError,subprocess.CalledProcessError) as err:
        print("USB session stopped:",err);raise SystemExit(1)
