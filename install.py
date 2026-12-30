"""Build, sign, verify and install Click It using the official Android SDK and a JDK."""
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
API = "android-35"
TOOLS = "35.0.0"
SDK_URL = "https://dl.google.com/android/repository/commandlinetools-win-15859902_latest.zip"

def run(*args, capture=False):
    return subprocess.run([str(x) for x in args], check=True, text=True,
                          stdout=subprocess.PIPE if capture else None)

def jdk():
    compiler = shutil.which("javac")
    if not compiler:
        base = os.environ.get("JAVA_HOME")
        if base:
            compiler = str(Path(base)/"bin/javac.exe")
    if not compiler or not Path(compiler).is_file():
        raise ValueError("Install a JDK 17 or 21 with javac on PATH, then run this launcher again.")
    folder = Path(compiler).resolve().parent
    os.environ["JAVA_HOME"] = str(folder.parent)
    os.environ["PATH"] = str(folder) + os.pathsep + os.environ["PATH"]
    return folder

def sdk():
    location = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    root = Path(location) if location else Path(os.environ["LOCALAPPDATA"])/"Android/Sdk"
    tools = root/"build-tools"/TOOLS
    jar = root/"platforms"/API/"android.jar"
    adb = root/"platform-tools/adb.exe"
    if jar.exists() and adb.exists() and all((tools/f).exists() for f in
            ["d8.bat","aapt2.exe","zipalign.exe","apksigner.bat"]):
        return tools,jar,adb
    cmd = root/"cmdline-tools"
    managers = sorted(cmd.glob("*/bin/sdkmanager.bat"))
    if not managers:
        print("First build needs Google's Android SDK. Review https://developer.android.com/studio/terms")
        if input("Type YES to accept the Android SDK terms and download its tools: ").strip()!="YES":
            raise ValueError("SDK download cancelled.")
        cmd.mkdir(parents=True,exist_ok=True)
        with tempfile.TemporaryDirectory(dir=cmd) as temp:
            bundle = Path(temp)/"sdk.zip"
            print("Downloading Google's command-line tools…",flush=True)
            with urllib.request.urlopen(SDK_URL, timeout=45) as src, bundle.open("wb") as target:
                shutil.copyfileobj(src,target)
            with zipfile.ZipFile(bundle) as z:
                z.extractall(temp)
            (Path(temp)/"cmdline-tools").rename(cmd/"inkmouse")
        managers=[cmd/"inkmouse/bin/sdkmanager.bat"]
    # sdkmanager presents its license text and collects the user's answer.
    run(managers[-1],f"--sdk_root={root}","platform-tools",f"platforms;{API}",f"build-tools;{TOOLS}")
    if not jar.exists() or not adb.exists():
        raise ValueError("SDK installation incomplete. Review the license prompts and rerun.")
    return tools,jar,adb

def build(bin_dir,tools,jar):
    # This development signing key stays on this PC so later installs can update the app.
    cache=Path(os.environ["LOCALAPPDATA"])/"InkMouse"
    cache.mkdir(parents=True,exist_ok=True)
    key=cache/"development.p12"
    if not key.exists():
        run(bin_dir/"keytool.exe","-genkeypair","-noprompt","-keystore",key,"-storetype","PKCS12",
            "-alias","inkmouse","-storepass","android","-keypass","android","-keyalg","RSA",
            "-keysize","2048","-validity","10000","-dname","CN=Click It local development")
    with tempfile.TemporaryDirectory(dir=ROOT) as temp:
        t=Path(temp);classes=t/"classes";classes.mkdir()
        run(bin_dir/"javac.exe","-encoding","UTF-8","--release","8","-classpath",jar,
            "-d",classes,*sorted((ROOT/"src").glob("*.java")))
        compiled=t/"classes.jar"
        with zipfile.ZipFile(compiled,"w") as z:
            for f in classes.rglob("*.class"):z.write(f,f.relative_to(classes).as_posix())
        run(tools/"d8.bat","--min-api","28","--lib",jar,"--output",t,compiled)
        base=t/"base.apk"
        resources=t/"resources.zip"
        run(tools/"aapt2.exe","compile","--dir",ROOT/"res","-o",resources)
        run(tools/"aapt2.exe","link","-I",jar,"--manifest",ROOT/"AndroidManifest.xml","-o",base,resources)
        with zipfile.ZipFile(base,"a",zipfile.ZIP_DEFLATED) as z:z.write(t/"classes.dex","classes.dex")
        aligned=t/"aligned.apk";signed=t/"ClickIt.apk"
        run(tools/"zipalign.exe","-f","4",base,aligned)
        run(tools/"apksigner.bat","sign","--ks",key,"--ks-key-alias","inkmouse","--ks-pass",
            "pass:android","--out",signed,aligned)
        run(tools/"apksigner.bat","verify","--verbose",signed)
        output=ROOT/"ClickIt.apk"
        signed.replace(output)
    print(f"Built and verified {output}",flush=True)
    return output

def install(adb,apk):
    print("Unlock the phone and approve 'Allow USB debugging?' for this computer.",flush=True)
    while True:
        targets=run(adb,"devices","-l",capture=True).stdout
        print(targets.strip())
        state=subprocess.run([str(adb),"-d","get-state"],capture_output=True,text=True)
        if state.returncode==0 and state.stdout.strip()=="device":break
        print("Connect one phone with a USB data cable, enable USB debugging, and accept the prompt.")
        if input("Press Enter to check again or type Q to keep the APK and exit: ").strip().lower()=="q":
            return
    run(adb,"-d","install","-r",apk)
    run(adb,"-d","shell","am","start","-n","dev.inkremote.mouse/.MainActivity")
    print("Installed. Unplug the phone, tap Pair computer, then select it in Windows Bluetooth settings.")
    os.startfile("ms-settings:bluetooth")

def main():
    if os.name!="nt":raise ValueError("Run INSTALL-ON-PHONE.cmd on your Windows computer.")
    java=jdk();tools,jar,adb=sdk()
    apk=build(java,tools,jar)
    if "--apk-only" not in sys.argv:
        install(adb,apk)

if __name__=="__main__":
    try:main()
    except (OSError,ValueError,subprocess.CalledProcessError) as err:
        print(f"Setup stopped: {err}",file=sys.stderr);sys.exit(1)

