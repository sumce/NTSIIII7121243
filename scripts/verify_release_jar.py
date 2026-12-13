"""Check the executable JAR and every embedded JavaFX platform without loading native code."""
from io import BytesIO
from pathlib import Path
import sys
import zipfile

path = Path(sys.argv[1])
with zipfile.ZipFile(path) as outer:
    names = set(outer.namelist())
    manifest = outer.read("META-INF/MANIFEST.MF").decode("utf-8")
    assert "Main-Class: io.github.sumce.nts.app.Bootstrap" in manifest
    assert "io/github/sumce/nts/app/LauncherApp.class" in names
    assert "com/fasterxml/jackson/databind/ObjectMapper.class" in names
    for platform, native in {"win":"glass.dll", "linux":"libglass.so",
                             "linux-aarch64":"libglass.so", "mac":"libglass.dylib",
                             "mac-aarch64":"libglass.dylib"}.items():
        for module, klass in {"base":"javafx/beans/Observable.class",
                              "graphics":"javafx/application/Application.class",
                              "controls":"javafx/scene/control/Button.class"}.items():
            name = f"platform/javafx-{module}-{platform}.jar"
            with zipfile.ZipFile(BytesIO(outer.read(name))) as inner:
                assert klass in inner.namelist(), name
                if module == "graphics":
                    assert native in inner.namelist(), name
    print("Verified 15 platform archives and executable manifest:", path)
