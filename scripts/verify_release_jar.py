"""Check shaded Swing distribution without executing target applications."""
import sys, zipfile
with zipfile.ZipFile(sys.argv[1]) as jar:
    names=set(jar.namelist())
    assert "Main-Class: io.github.sumce.nts.app.Bootstrap" in jar.read("META-INF/MANIFEST.MF").decode()
    for name in ("io/github/sumce/nts/app/LauncherApp.class","com/formdev/flatlaf/FlatDarkLaf.class","com/fasterxml/jackson/databind/ObjectMapper.class","org/objectweb/asm/ClassReader.class"):
        assert name in names,name
    assert not any(n.startswith("platform/javafx-") for n in names)
    print("Executable Swing JAR verified")
